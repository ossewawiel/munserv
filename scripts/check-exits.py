#!/usr/bin/env python3
"""The north star check: which exits of specs/requirements/v1.md are proven.

specs/requirements/exits.yaml ties each exit to its tests and to at least one planted fault. An
exit is proven when its tests pass, fail an assertion with the fault in place, and pass again once it
is gone. The file holds no result: the North star workflow works the results out on master, so nobody
can write one by hand.

Usage:
  python3 scripts/check-exits.py --lint            check the file against v1.md and the code
  python3 scripts/check-exits.py --separate REF    refuse a branch that builds the app and changes its proof
  python3 scripts/check-exits.py --prove [ID ...]  run the tests, plant the faults, write the results
      --out FILE   where the results go (default: exits-result.json)

--prove changes source files while it runs and puts them back. It refuses a file with uncommitted
changes. The suite `scripts` runs Python unittest files, for the scripts that a person uses as part of
the product, such as the showcase reset; a fault may be planted in those too. A run that was killed can leave a fault behind; --lint then fails, because the text the fault
replaces is gone.
"""
from __future__ import annotations

import argparse
import ast
import importlib.util
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from collections.abc import Iterator
from contextlib import contextmanager
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parent.parent
EXITS = ROOT / "specs/requirements/exits.yaml"
V1 = ROOT / "specs/requirements/v1.md"

ROW_KEYS = {"id", "text", "tests", "faults", "waits_on", "missing", "by_hand"}
SUITES = ("backend", "web", "mobile", "scripts")
FUNDED = "Funded part:"
RUN_TIMEOUT_SECONDS = 1200
BACKEND_TESTS = "backend/src/test/kotlin/"
PRODUCT_CODE = re.compile(r"(backend/src/main|web/src(?!/test/)|mobile/lib)/"
                          r"(?!.*(\.\./|__tests__/|\.(test|spec|stories)\.tsx?$))"
                          r"|scripts/(console/)?showcase[a-z_-]*\.py$")
# infra-review-guard.yml holds a change to these files until it has a review.
SCRIPT_TEST = re.compile(r"scripts/test-showcase[a-z-]*\.py")
# What switches a test off from outside its own text: on its class, its group or the whole file.
SWITCH = re.compile(r"@(Disabled|Ignore|Skip|EnabledIf|DisabledIf|EnabledOn|DisabledOn)|\bskip:|\.(skip|skipIf|runIf|only|todo)\b"
                    r"|\bx(describe|it|test)\b")
# A test that notices a fault fails an assertion. Any other error, such as a database that is down or a
# Spring context that does not start, says nothing about what the test checks.
ASSERTION = re.compile(r"Assert|ComparisonFailure|MultipleFailuresError|TestingLibraryElementError")
# jest-dom matchers throw a plain Error: "expect(element).toHaveTextContent()", with colour codes in it.
JEST_DOM = re.compile(r"(\x1b?\[\d+m)*expect\(")
# A widget test catches a failed expect itself: Flutter ends it as an error and prints this line.
WIDGET_ASSERTION = "The following TestFailure was thrown"

PROVEN, FAILING, WEAK = "proven", "failing", "weak"
WAITING, UNTESTED, BY_HAND = "waiting", "untested", "by_hand"
BROKEN_STATES = {FAILING, WEAK}

# What one run of a test can end in. A test with parameters has several runs under one name.
PASSED, FAILED, ERROR, SKIPPED, ABSENT = "passed", "fails", "stops with an error", "is skipped", "did not run"
Results = dict[str, list[str]]


def exits_in(v1: str) -> dict[str, str]:
    """Id and text of every unfunded exit, numbered in the order v1.md lists them."""
    section = v1[v1.index("## Milestones and exit criteria"):v1.index("## Gate checks")]
    found: dict[str, str] = {}
    milestone, number = "", 0
    for line in section.splitlines():
        heading = re.match(r"### (M\d+) ", line)
        if heading:
            milestone, number = heading.group(1), 0
        elif milestone and line.startswith("- ") and not line.startswith(f"- {FUNDED}"):
            number += 1
            found[f"{milestone}-{number}"] = line[2:].strip()
    return found


def load_rows(path: Path = EXITS) -> list[dict]:
    return yaml.safe_load(path.read_text(encoding="utf-8"))["exits"]


def lint_row(row: dict, root: Path) -> list[str]:
    problems = [f"unknown key '{key}'; the workflow works out the result, so the file holds none"
                for key in sorted(set(row) - ROW_KEYS)]
    tests, faults = row.get("tests") or [], row.get("faults") or []
    for test in tests:
        if test.get("suite") not in SUITES:
            problems.append(f"suite '{test.get('suite')}' is not one of {', '.join(SUITES)}")
        path = root / test["file"]
        if not path.is_file():
            problems.append(f"no test file {test['file']}")
            continue
        if test.get("suite") == "scripts":
            if not SCRIPT_TEST.fullmatch(test["file"]):
                problems.append(f"{test['file']} is not a scripts/test-showcase*.py file")
            named = rf"^\s*def {re.escape(test['name'])}\("
        else:
            named = rf"[`'\"]{re.escape(test['name'])}[`'\"]"
        count = len(re.findall(named, path.read_text(encoding="utf-8"), re.MULTILINE))
        if count != 1:
            problems.append(f"{test['file']} has {count} tests named '{test['name']}', not one")
        elif test.get("suite") == "scripts" and not script_test_text(test["name"], path.read_text(encoding="utf-8")):
            problems.append(f"'{test['name']}' does not stand directly in a class of {test['file']}")
    for fault in faults:
        if not PRODUCT_CODE.match(fault["file"]):
            problems.append(f"the fault in {fault['file']} is not in the app's own code")
        path = root / fault["file"]
        count = path.read_text(encoding="utf-8").count(fault["find"]) if path.is_file() else 0
        if count != 1:
            problems.append(f"the fault's text is in {fault['file']} {count} times, not once; "
                            "when the code moved on, write the fault again for the new code")
        if fault["find"] == fault["replace"]:
            problems.append(f"the fault in {fault['file']} changes nothing")
    if tests and not faults and not row.get("missing") and not row.get("waits_on"):
        problems.append("has tests but no fault, so nothing shows that the tests can fail")
    if not tests and not row.get("missing") and not row.get("by_hand"):
        problems.append("has no tests, so say under 'missing' what a test must show")
    return problems


def lint(rows: list[dict], v1: str, root: Path = ROOT) -> list[str]:
    expected = exits_in(v1)
    ids = [row.get("id") for row in rows]
    problems = [f"{i}: listed {ids.count(i)} times" for i in sorted(set(ids)) if ids.count(i) > 1]
    problems += [f"{i}: in v1.md but not in exits.yaml" for i in expected if i not in ids]
    for row in rows:
        if row["id"] not in expected:
            problems.append(f"{row['id']}: not an exit in v1.md")
        elif row.get("text") != expected[row["id"]]:
            problems.append(f"{row['id']}: the text differs from v1.md: {expected[row['id']]}")
        problems += [f"{row['id']}: {p}" for p in lint_row(row, root)]
    return problems


def script_test_text(name: str, code: str) -> str:
    """The Python file with this test and without the others, so that what the test leans on counts too.
    Empty when no class holds the test itself: a test made at run time cannot be compared."""
    try:
        tree = ast.parse(code)
    except SyntaxError:
        return ""
    found = False
    for group in [node for node in ast.walk(tree) if isinstance(node, ast.ClassDef)]:
        tests = [node for node in group.body if isinstance(node, ast.FunctionDef) and node.name.startswith("test_")]
        found = found or any(node.name == name for node in tests)
        group.body = [node for node in group.body if node not in tests or node.name == name]
    tree.body = [node for node in tree.body if not isinstance(node, ast.ClassDef) or node.body]
    return ast.unparse(tree) if found else ""


def test_text(name: str, code: str) -> str:
    """The test with this name, from its annotations to the bracket that closes it; empty when it is gone."""
    lines = code.splitlines()
    quoted = re.compile(rf"[`'\"]{re.escape(name)}[`'\"]")
    start = next((i for i, line in enumerate(lines) if quoted.search(line)), None)
    if start is None:
        return ""

    def indent(line: str) -> int:
        return len(line) - len(line.lstrip())
    if lines[start].lstrip()[0] in "'\"":  # `test(` stands on an earlier line, and the name on its own
        start = next((i for i in range(start - 1, -1, -1)
                      if lines[i].strip() and indent(lines[i]) < indent(lines[start])), start)
    if lines[start].lstrip().startswith("@"):  # the name may stand in @DisplayName, above the test
        start = next((i for i in range(start, len(lines)) if re.search(r"\bfun \S", lines[i])), start)
    top = above = start
    if lines[start].lstrip().startswith("]"):  # `])('name'` ends the table of cases of an `it.each([`
        top = above = next((i for i in range(start - 1, -1, -1)
                            if lines[i].strip() and indent(lines[i]) <= indent(lines[start])), start)
    while above and lines[above - 1].strip() and indent(lines[above - 1]) >= indent(lines[start]) \
            and lines[above - 1].strip() != "}":
        above -= 1
        if lines[above].lstrip().startswith("@"):
            top = above
    for end in range(start + 1, len(lines)):
        line = lines[end]
        if line.strip() and indent(line) <= indent(lines[start]):
            closes = line.lstrip()[0] in "})"
            if closes and line.rstrip().endswith("{"):
                continue  # `) {` ends a list of parameters, not the test
            return "\n".join(lines[top:end + closes])
    return "\n".join(lines[top:])


def switches(code: str) -> list[str]:
    return [line.strip() for line in code.splitlines() if SWITCH.search(line)]


def proof_changes(before: list[dict], after: list[dict], old_file, new_file) -> list[str]:
    """What a branch changes in the proof of the exits: a row, or the text of a test that a row names.

    `old_file` and `new_file` give a file's text on each side. A branch that builds may still do what
    proves less: put `missing` back on a row, add an open bug to it, or move the text of a fault. The
    tests of a row that still has `missing` are free, because that row proves nothing yet.
    """
    def differs(test: dict) -> bool:
        old_code, new_code = old_file(test["file"]), new_file(test["file"])
        if test["suite"] == "scripts":
            return script_test_text(test["name"], old_code) != script_test_text(test["name"], new_code)
        return (test_text(test["name"], old_code) != test_text(test["name"], new_code)
                or switches(old_code) != switches(new_code))
    old, new = ({row["id"]: row for row in rows} for rows in (before, after))
    changes = []
    for exit_id in sorted(old.keys() | new.keys()):
        a, b = old.get(exit_id, {}), new.get(exit_id, {})
        reopened = bool(a and b.get("missing") and not a.get("missing"))
        keys = ("text",) if reopened else ("text", "tests", "missing", "by_hand")
        if any(a.get(key) != b.get(key) for key in keys) or set(a.get("waits_on") or []) - set(b.get("waits_on") or []):
            changes.append(exit_id)
        elif not b.get("missing"):
            changes += [f"{exit_id}: '{t['name']}'" for t in a.get("tests") or [] if differs(t)]
    return changes


def separate(ref: str, root: Path = ROOT) -> list[str]:
    """The agent that builds a thing does not write the test that proves it, so one branch never does both."""
    def git(*args: str) -> subprocess.CompletedProcess[str]:
        return subprocess.run(["git", *args], cwd=root, capture_output=True, text=True, encoding="utf-8")

    def at(commit: str, file: str) -> str:
        shown = git("show", f"{commit}:{file}")
        return shown.stdout if shown.returncode == 0 else ""
    base = git("merge-base", ref, "HEAD")
    commit = base.stdout.strip()
    diff = git("diff", "--name-only", "--no-renames", commit, "HEAD")
    if base.returncode or diff.returncode:
        sys.exit(f"cannot compare with {ref}: {base.stderr}{diff.stderr}")
    path = EXITS.relative_to(ROOT).as_posix()
    before, after = ((yaml.safe_load(at(c, path)) or {}).get("exits", []) for c in (commit, "HEAD"))
    proof = proof_changes(before, after, lambda file: at(commit, file), lambda file: at("HEAD", file))
    built = [f for f in diff.stdout.splitlines() if PRODUCT_CODE.match(f)]
    if not proof or not built:
        return []
    return [f"This branch changes the app ({built[0]}) and the proof of an exit ({', '.join(proof)}).",
            "Move the proof to a branch of its own, written by the prover agent after the code has merged.",
            "When the new code makes a named test wrong, put `missing` back on its row and say what to show."]


def parse_junit(text: str, suite: str) -> Results:
    """Results by the test's own name. Gradle writes `name(String)[1]`, Vitest `group > name`."""
    results: Results = {}
    for case in ET.fromstring(text).iter("testcase"):
        full = case.get("name", "")
        name = re.sub(r"\([^()]*\)(\[\d+\])?$", "", full) if suite == "backend" else full.split(" > ")[-1]
        problem = case.find("failure") if case.find("failure") is not None else case.find("error")
        if problem is not None:
            asserted = ASSERTION.search(problem.get("type", "")) or JEST_DOM.match(problem.get("message", ""))
            end = FAILED if asserted else ERROR
        else:
            end = PASSED if case.find("skipped") is None else SKIPPED
        results.setdefault(name, []).append(end)
    return results


def parse_flutter(text: str) -> Results:
    """Results by the test's own name. Flutter writes the names of its groups in front."""
    groups: dict[int, str] = {}
    names: dict[int, str] = {}
    asserted: set[int] = set()
    results: Results = {}
    for line in text.splitlines():
        event = json.loads(line) if line.startswith("{") else {}
        if event.get("type") == "group":
            groups[event["group"]["id"]] = event["group"]["name"]
        elif event.get("type") == "testStart":
            test = event["test"]
            prefix = max((groups.get(g, "") for g in test.get("groupIDs", [])), key=len, default="")
            names[test["id"]] = test["name"].removeprefix(prefix).strip()
        elif event.get("type") == "print" and WIDGET_ASSERTION in event["message"]:
            asserted.add(event["testID"])
        elif event.get("type") == "testDone" and not event.get("hidden"):
            failed = FAILED if event["testID"] in asserted else ERROR
            end = SKIPPED if event.get("skipped") else {"success": PASSED, "failure": FAILED}.get(event["result"], failed)
            results.setdefault(names[event["testID"]], []).append(end)
    return results


class ScriptResult(unittest.TestResult):
    """The ends of each test method. A test with subtests ends as the worst of them."""

    def __init__(self) -> None:
        super().__init__()
        self.ends: Results = {}
        self.class_broke = False

    def _end(self, test: unittest.TestCase, end: str) -> None:
        self.ends.setdefault(test.id().split(".")[-1], []).append(end)

    def addSuccess(self, test) -> None:
        self._end(test, PASSED)

    def addFailure(self, test, err) -> None:
        super().addFailure(test, err)
        self._end(test, FAILED)

    def addError(self, test, err) -> None:
        super().addError(test, err)
        if isinstance(test, unittest.TestCase):
            self._end(test, ERROR)
        else:
            self.class_broke = True  # setUpClass, tearDownClass or the module's own: no test here can be trusted

    def addSubTest(self, test, subtest, err) -> None:
        super().addSubTest(test, subtest, err)
        if err:
            self._end(test, FAILED if issubclass(err[0], test.failureException) else ERROR)

    def addSkip(self, test, reason) -> None:
        self._end(getattr(test, "test_case", test), SKIPPED)  # a subtest that is skipped skips its test

    def addExpectedFailure(self, test, err) -> None:
        self._end(test, SKIPPED)  # a test that is allowed to fail proves nothing

    def addUnexpectedSuccess(self, test) -> None:
        self._end(test, FAILED)


def run_script_tests(file: Path, out: Path) -> int:
    """Runs one unittest file in this process and writes how each test ended."""
    spec = importlib.util.spec_from_file_location("script_tests", file)
    if spec is None or spec.loader is None:
        return 1
    module = importlib.util.module_from_spec(spec)
    sys.modules["script_tests"] = module
    sys.path.insert(0, str(file.parent))
    spec.loader.exec_module(module)
    result = ScriptResult()
    unittest.defaultTestLoader.loadTestsFromModule(module).run(result)
    ends = {name: [*runs, ERROR] if result.class_broke else runs for name, runs in result.ends.items()}
    out.write_text(json.dumps(ends), encoding="utf-8")
    for _, trace in [*result.failures, *result.errors]:
        print(trace)
    return 0


def _script_results(files: list[str], root: Path) -> dict[str, Results]:
    """Each file in a process of its own: a module that was imported before a fault would not show it.
    No process below it may write bytecode either: that can outlive a fault of the same size and second."""
    results: dict[str, Results] = {}
    env = {**os.environ, "PYTHONDONTWRITEBYTECODE": "1", "PYTHONUTF8": "1"}
    for file in files:
        with tempfile.TemporaryDirectory() as folder:
            report = Path(folder) / "ends.json"
            _run([sys.executable, str(Path(__file__).resolve()), "--script-tests", str(root / file), "--out", str(report)],
                 root, env)
            if report.is_file():
                results[file] = json.loads(report.read_text(encoding="utf-8"))
    return results


def outcome(name: str, results: Results) -> str:
    """The worst end of all runs of the test. An error outranks a failed assertion."""
    runs = results.get(name, [])
    return next((end for end in (ERROR, SKIPPED, FAILED, PASSED) if end in runs), ABSENT)


def _run(command: list[str], cwd: Path, env: dict[str, str] | None = None) -> None:
    program = shutil.which(command[0]) or command[0]
    try:
        subprocess.run([program, *command[1:]], cwd=cwd, env=env, timeout=RUN_TIMEOUT_SECONDS, check=False)
    except subprocess.TimeoutExpired:
        print(f"stopped after {RUN_TIMEOUT_SECONDS} s: {' '.join(command)}", flush=True)


def _backend_results(reports: Path, name: str) -> Results:
    """The results of one test class. Each @Nested class has a report of its own."""
    results: Results = {}
    for report in sorted(reports.glob("TEST-*.xml")):
        if re.fullmatch(rf"TEST-{re.escape(name)}(\$.*)?\.xml", report.name):
            for test, ends in parse_junit(report.read_text(encoding="utf-8"), "backend").items():
                results.setdefault(test, []).extend(ends)
    return results


def run_suite(suite: str, files: list[str], root: Path = ROOT) -> dict[str, Results]:
    """Run test files and return the results per file. A file that did not compile has no results."""
    if suite == "backend":
        reports = root / "backend/build/test-results/test"
        shutil.rmtree(reports, ignore_errors=True)
        classes = {f: f.removeprefix(BACKEND_TESTS).removesuffix(".kt").replace("/", ".") for f in files}
        gradle = "gradlew.bat" if os.name == "nt" else "gradlew"
        filters = [arg for name in classes.values() for arg in ("--tests", f"{name}*")]
        _run([str(root / "backend" / gradle), "test", "--continue", *filters], root / "backend")
        return {f: _backend_results(reports, name) for f, name in classes.items()}
    if suite == "scripts":
        return _script_results(files, root)
    results: dict[str, Results] = {}
    for file in files:
        report = root / suite / "build" / "exits-report"
        report.parent.mkdir(exist_ok=True)
        report.unlink(missing_ok=True)
        path = file.removeprefix(f"{suite}/")
        if suite == "web":
            _run(["npx", "vitest", "run", path, "--reporter=junit", f"--outputFile={report}"], root / "web")
        else:
            _run(["flutter", "test", path, "--file-reporter", f"json:{report}"], root / "mobile")
        text = report.read_text(encoding="utf-8") if report.is_file() else ""
        if text:
            results[file] = parse_junit(text, suite) if suite == "web" else parse_flutter(text)
        report.unlink(missing_ok=True)
    return results


def run_tests(tests: list[dict], runner=run_suite) -> list[str]:
    """The outcome of each test, in order. Runs each suite once."""
    results: dict[str, Results] = {}
    for suite in SUITES:
        files = sorted({t["file"] for t in tests if t["suite"] == suite})
        if files:
            results.update(runner(suite, files))
    return [outcome(t["name"], results.get(t["file"], {})) for t in tests]


@contextmanager
def planted(fault: dict, root: Path = ROOT) -> Iterator[None]:
    path = root / fault["file"]
    dirty = subprocess.run(["git", "status", "--porcelain", "--", fault["file"]], cwd=root,
                           capture_output=True, text=True, check=True).stdout
    if dirty:
        sys.exit(f"{fault['file']} has uncommitted changes; commit them before you plant a fault in it")
    original = path.read_bytes()
    text = original.decode("utf-8").replace("\r\n", "\n")
    try:
        path.write_text(text.replace(fault["find"], fault["replace"]), encoding="utf-8", newline="\n")
        yield
    finally:
        path.write_bytes(original)


def judge(row: dict, open_issues: set[int], runner=run_suite, root: Path = ROOT) -> tuple[str, str]:
    """State of one exit, with the reason in plain words."""
    blockers = [n for n in row.get("waits_on") or [] if n in open_issues]
    if blockers:
        return WAITING, "waits on " + ", ".join(f"#{n}" for n in blockers)
    if row.get("missing"):
        return UNTESTED, row["missing"]
    if row.get("by_hand"):
        return BY_HAND, row["by_hand"]
    tests, faults = row.get("tests") or [], row.get("faults") or []
    if not tests or not faults:
        return WEAK, "has no test" if not tests else "no fault shows that its tests can fail"

    def first_not_passing() -> str | None:
        return next((f"'{t['name']}' {end}" for t, end in zip(tests, run_tests(tests, runner)) if end != PASSED), None)

    broken = first_not_passing()
    if broken:
        return FAILING, broken
    caught: set[int] = set()
    for fault in faults:
        with planted(fault, root):
            ends = run_tests(tests, runner)
        failed = {i for i, end in enumerate(ends) if end == FAILED}
        if not failed:
            other = next((end for end in ends if end != PASSED), None)
            return WEAK, f"the fault in {fault['file']} " + (f"fails no assertion: a test {other}" if other else "goes unnoticed")
        caught |= failed
    unproven = [t["name"] for i, t in enumerate(tests) if i not in caught]
    if unproven:
        return WEAK, f"no fault makes '{unproven[0]}' fail"
    broken = first_not_passing()
    if broken:
        return WEAK, f"with every fault gone again, {broken}"
    return PROVEN, f"tests that pass: {len(tests)}; planted faults they caught: {len(faults)}"


def open_issues() -> set[int]:
    out = subprocess.run(["gh", "issue", "list", "--state", "open", "--limit", "2000", "--json", "number"],
                         cwd=ROOT, capture_output=True, text=True, check=True).stdout
    return {item["number"] for item in json.loads(out)}


def summary(results: list[dict]) -> str:
    done = sum(r["state"] == PROVEN for r in results)
    lines = [f"## North star: {done} of {len(results)} exits proven", "", "| Exit | State | Why |", "|---|---|---|"]
    return "\n".join(lines + [f"| {r['id']} | {r['state']} | {r['detail']} |" for r in results]) + "\n"


def prove(rows: list[dict], out: Path) -> int:
    issues = open_issues()
    results = []
    for row in rows:
        state, detail = judge(row, issues)
        print(f"{row['id']}: {state}: {detail}", flush=True)
        results.append({"id": row["id"], "state": state, "detail": detail})
    commit = subprocess.run(["git", "rev-parse", "HEAD"], cwd=ROOT, capture_output=True, text=True, check=True)
    out.write_text(json.dumps({"commit": commit.stdout.strip(), "exits": results}, indent=2) + "\n", encoding="utf-8")
    page = os.environ.get("GITHUB_STEP_SUMMARY")
    if page:
        with open(page, "a", encoding="utf-8") as f:
            f.write(summary(results))
    return 1 if any(r["state"] in BROKEN_STATES for r in results) else 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--lint", action="store_true")
    mode.add_argument("--separate", metavar="REF")
    mode.add_argument("--prove", nargs="*", metavar="ID")
    mode.add_argument("--script-tests", type=Path, help=argparse.SUPPRESS)  # --prove calls it for itself
    parser.add_argument("--out", type=Path, default=Path("exits-result.json"))
    args = parser.parse_args()
    if args.script_tests:
        return run_script_tests(args.script_tests, args.out)

    if args.separate:
        problems = separate(args.separate)
        print("\n".join(problems) or "This branch does not build and prove at once")
        return 1 if problems else 0
    rows = load_rows()
    problems = lint(rows, V1.read_text(encoding="utf-8"))
    if problems:
        print("\n".join(problems))
        return 1
    if args.lint:
        print(f"{len(rows)} exits, {sum(bool(r.get('tests')) for r in rows)} with tests")
        return 0
    unknown = set(args.prove) - {row["id"] for row in rows}
    if unknown:
        parser.error(f"no such exit: {', '.join(sorted(unknown))}")
    # A cancelled CI job sends SIGTERM. An exit runs `finally`, which takes the fault out again.
    signal.signal(signal.SIGTERM, lambda *_: sys.exit("stopped"))
    return prove([r for r in rows if not args.prove or r["id"] in args.prove], args.out)


if __name__ == "__main__":
    sys.exit(main())
