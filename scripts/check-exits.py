#!/usr/bin/env python3
"""The north star check: which exits of specs/requirements/v1.md are proven.

specs/requirements/exits.yaml ties each exit to its tests and to at least one planted fault. An
exit is proven when its tests pass, and then fail with the fault in place. The file holds no
result: the North star workflow works the results out on master, so nobody can write one by hand.

Usage:
  python3 scripts/check-exits.py --lint            check the file against v1.md and the code
  python3 scripts/check-exits.py --prove [ID ...]  run the tests, plant the faults, write the results
      --out FILE   where the results go (default: exits-result.json)

--prove changes source files while it runs and puts them back. It refuses a file with uncommitted
changes.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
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

PROVEN, FAILING, WEAK = "proven", "failing", "weak"
WAITING, UNTESTED, BY_HAND = "waiting", "untested", "by_hand"
BROKEN_STATES = {FAILING, WEAK}

Results = dict[str, bool]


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
        elif test["name"] not in path.read_text(encoding="utf-8"):
            problems.append(f"{test['file']} has no test named '{test['name']}'")
    for fault in faults:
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


def parse_junit(text: str) -> Results:
    """Test name to passed. A skipped test counts as not passed."""
    return {case.get("name", ""): not any(case.find(tag) is not None for tag in ("failure", "error", "skipped"))
            for case in ET.fromstring(text).iter("testcase")}


def parse_flutter(text: str) -> Results:
    names: dict[int, str] = {}
    results: Results = {}
    for line in text.splitlines():
        event = json.loads(line) if line.startswith("{") else {}
        if event.get("type") == "testStart":
            names[event["test"]["id"]] = event["test"]["name"]
        elif event.get("type") == "testDone" and not event.get("hidden"):
            results[names[event["testID"]]] = event["result"] == "success" and not event.get("skipped")
    return results


def outcome(name: str, results: Results) -> bool | None:
    """True when every run of the test passed, None when it did not run.

    Backend names carry a suffix, `name()` or `name(String)[1]`. Web and mobile names carry the
    names of their groups in front.
    """
    runs = [ok for full, ok in results.items() if re.search(rf"(^|[ >]){re.escape(name)}(\(.*)?$", full)]
    return all(runs) if runs else None


def _run(command: list[str], cwd: Path) -> None:
    program = shutil.which(command[0]) or command[0]
    try:
        subprocess.run([program, *command[1:]], cwd=cwd, timeout=RUN_TIMEOUT_SECONDS, check=False)
    except subprocess.TimeoutExpired:
        print(f"stopped after {RUN_TIMEOUT_SECONDS} s: {' '.join(command)}", flush=True)


def run_suite(suite: str, files: list[str], root: Path = ROOT) -> dict[str, Results]:
    """Run test files and return the results per file. A file that did not compile has no results."""
    if suite == "backend":
        reports = root / "backend/build/test-results/test"
        shutil.rmtree(reports, ignore_errors=True)
        classes = {f: f.removeprefix(BACKEND_TESTS).removesuffix(".kt").replace("/", ".") for f in files}
        gradle = "gradlew.bat" if os.name == "nt" else "gradlew"
        filters = [arg for name in classes.values() for arg in ("--tests", f"{name}*")]
        _run([str(root / "backend" / gradle), "test", "--continue", *filters], root / "backend")
        return {f: {k: v for report in reports.glob(f"TEST-{name}*.xml")
                    if re.fullmatch(rf"TEST-{re.escape(name)}(\$.*)?\.xml", report.name)
                    for k, v in parse_junit(report.read_text(encoding="utf-8")).items()}
                for f, name in classes.items()}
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
        parse = parse_junit if suite == "web" else parse_flutter
        results[file] = parse(report.read_text(encoding="utf-8")) if report.is_file() else {}
        report.unlink(missing_ok=True)
    return results


def run_tests(tests: list[dict], runner=run_suite) -> list[bool | None]:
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
    path.write_text(text.replace(fault["find"], fault["replace"]), encoding="utf-8", newline="\n")
    try:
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
    tests = row["tests"]
    for test, ok in zip(tests, run_tests(tests, runner)):
        if not ok:
            return FAILING, f"'{test['name']}' {'did not run' if ok is None else 'fails'}"
    caught: set[int] = set()
    for fault in row["faults"]:
        with planted(fault, root):
            outcomes = run_tests(tests, runner)
        failed = {i for i, ok in enumerate(outcomes) if ok is False}
        if not failed:
            reason = "stops the tests from running" if None in outcomes else "goes unnoticed"
            return WEAK, f"the fault in {fault['file']} {reason}"
        caught |= failed
    unproven = [t["name"] for i, t in enumerate(tests) if i not in caught]
    if unproven:
        return WEAK, f"no fault makes '{unproven[0]}' fail"
    return PROVEN, f"tests that pass: {len(tests)}; planted faults they caught: {len(row['faults'])}"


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
    mode.add_argument("--prove", nargs="*", metavar="ID")
    parser.add_argument("--out", type=Path, default=Path("exits-result.json"))
    args = parser.parse_args()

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
    return prove([r for r in rows if not args.prove or r["id"] in args.prove], args.out)


if __name__ == "__main__":
    sys.exit(main())
