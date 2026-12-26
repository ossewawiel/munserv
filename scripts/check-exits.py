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
changes. A run that was killed can leave a fault behind; --lint then fails, because the text the fault
replaces is gone.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections.abc import Iterator
from contextlib import contextmanager
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parent.parent
EXITS = ROOT / "specs/requirements/exits.yaml"
V1 = ROOT / "specs/requirements/v1.md"

ROW_KEYS = {"id", "text", "tests", "faults", "waits_on", "missing", "by_hand"}
SUITES = ("backend", "web", "mobile")
FUNDED = "Funded part:"
RUN_TIMEOUT_SECONDS = 1200
BACKEND_TESTS = "backend/src/test/kotlin/"
PRODUCT_CODE = re.compile(r"(backend/src/main|web/src(?!/test/)|mobile/lib)/(?!.*\.(test|stories)\.tsx?$)")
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
        count = len(re.findall(rf"[`'\"]{re.escape(test['name'])}[`'\"]", path.read_text(encoding="utf-8")))
        if count != 1:
            problems.append(f"{test['file']} has {count} tests named '{test['name']}', not one")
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
    top = above = start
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


def proof_changes(before: list[dict], after: list[dict], old_file, new_file) -> list[str]:
    """What a branch changes in the proof of the exits: a row, or the text of a test that a row names.

    `old_file` and `new_file` give a file's text on each side. A branch that builds may still do what
    proves less: put `missing` back on a row, add an open bug to it, or move the text of a fault. The
    tests of a row that still has `missing` are free, because that row proves nothing yet.
    """
    old, new = ({row["id"]: row for row in rows} for rows in (before, after))
    changes = []
    for exit_id in sorted(old.keys() | new.keys()):
        a, b = old.get(exit_id, {}), new.get(exit_id, {})
        reopened = bool(a and b.get("missing") and not a.get("missing"))
        keys = ("text",) if reopened else ("text", "tests", "missing", "by_hand")
        if any(a.get(key) != b.get(key) for key in keys) or set(a.get("waits_on") or []) - set(b.get("waits_on") or []):
            changes.append(exit_id)
        elif not b.get("missing"):
            changes += [f"{exit_id}: '{t['name']}'" for t in a.get("tests") or []
                        if test_text(t["name"], old_file(t["file"])) != test_text(t["name"], new_file(t["file"]))]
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


def outcome(name: str, results: Results) -> str:
    """The worst end of all runs of the test. An error outranks a failed assertion."""
    runs = results.get(name, [])
    return next((end for end in (ERROR, SKIPPED, FAILED, PASSED) if end in runs), ABSENT)


def _run(command: list[str], cwd: Path) -> None:
    program = shutil.which(command[0]) or command[0]
    try:
        subprocess.run([program, *command[1:]], cwd=cwd, timeout=RUN_TIMEOUT_SECONDS, check=False)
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
    parser.add_argument("--out", type=Path, default=Path("exits-result.json"))
    args = parser.parse_args()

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
