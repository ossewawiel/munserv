#!/usr/bin/env python3
"""Check scripts/check-exits.py: an exit is proven only when its tests pass and a planted fault makes
each of them fail, and the exits file can neither hold a result nor drift from v1.md."""
from __future__ import annotations

import importlib.util
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def _load_module():
    spec = importlib.util.spec_from_file_location("check_exits", ROOT / "scripts" / "check-exits.py")
    if spec is None or spec.loader is None:
        sys.exit("cannot load scripts/check-exits.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


exits = _load_module()

V1 = """## Milestones and exit criteria

### M1 · Sums (S1)

- Two and two make four.
- Funded part: a sponsor pays.
- Nothing else is said.

## Gate checks
"""
CODE = "def add(a, b):\n    return a + b\n"
TEST = {"suite": "backend", "file": "sum_test.txt", "name": "adds up"}
OTHER = {"suite": "backend", "file": "sum_test.txt", "name": "says hello"}
FAULT = {"file": "sum.txt", "find": "a + b", "replace": "a - b"}


class Repo(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        (self.root / "sum.txt").write_bytes(CODE.encode())
        (self.root / "sum_test.txt").write_text("adds up\nsays hello\n", encoding="utf-8")
        for command in (["init", "-q"], ["add", "."],
                        ["-c", "user.name=t", "-c", "user.email=t@t.invalid", "commit", "-qm", "x"]):
            subprocess.run(["git", *command], cwd=self.root, check=True)

    def runner(self, _suite, files):
        """'adds up' notices a change to the sum. 'says hello' passes whatever the code does."""
        code = (self.root / "sum.txt").read_text(encoding="utf-8")
        results = {} if "syntax error" in code else {"adds up()": "a + b" in code, "says hello()": True}
        return {f: results for f in files}

    def judge(self, open_issues=frozenset(), **row):
        base = {"id": "M1-1", "tests": [TEST], "faults": [FAULT]}
        return exits.judge({**base, **row}, set(open_issues), self.runner, self.root)

    def row(self, **changes):
        return {"id": "M1-1", "text": "Two and two make four.", "tests": [TEST], "faults": [FAULT], **changes}

    def lint(self, **changes):
        second = {"id": "M1-2", "text": "Nothing else is said.", "missing": "a test"}
        return exits.lint([self.row(**changes), second], V1, self.root)


class JudgeTest(Repo):
    def test_should_prove_an_exit_when_the_fault_makes_its_test_fail(self):
        self.assertEqual(self.judge()[0], exits.PROVEN)

    def test_should_put_the_code_back_after_a_fault(self):
        self.judge()
        self.assertEqual((self.root / "sum.txt").read_bytes(), CODE.encode())

    def test_should_not_prove_an_exit_when_nothing_notices_the_fault(self):
        self.assertEqual(self.judge(tests=[OTHER])[0], exits.WEAK)

    def test_should_not_prove_an_exit_when_one_of_its_tests_never_fails(self):
        state, why = self.judge(tests=[TEST, OTHER])
        self.assertEqual(state, exits.WEAK)
        self.assertIn("says hello", why)

    def test_should_not_count_a_fault_that_stops_the_code_from_compiling(self):
        state, why = self.judge(faults=[{**FAULT, "replace": "syntax error"}])
        self.assertEqual(state, exits.WEAK)
        self.assertIn("stops the tests from running", why)

    def test_should_fail_an_exit_when_its_test_fails_on_the_real_code(self):
        (self.root / "sum.txt").write_text("return a * b", encoding="utf-8")
        self.assertEqual(self.judge()[0], exits.FAILING)

    def test_should_fail_an_exit_when_its_test_did_not_run(self):
        state, why = self.judge(tests=[{**TEST, "name": "gone"}])
        self.assertEqual(state, exits.FAILING)
        self.assertIn("did not run", why)

    def test_should_wait_while_a_bug_against_the_exit_is_open(self):
        self.assertEqual(self.judge(open_issues={7}, waits_on=[7])[0], exits.WAITING)
        self.assertEqual(self.judge(open_issues={8}, waits_on=[7])[0], exits.PROVEN)

    def test_should_not_prove_an_exit_that_still_misses_a_test(self):
        self.assertEqual(self.judge(missing="the rest")[0], exits.UNTESTED)

    def test_should_leave_an_exit_that_needs_a_person_to_the_owner(self):
        self.assertEqual(self.judge(by_hand="look at your phone")[0], exits.BY_HAND)

    def test_should_refuse_to_plant_a_fault_over_uncommitted_work(self):
        (self.root / "sum.txt").write_text(CODE + "# mine\n", encoding="utf-8")
        with self.assertRaises(SystemExit):
            self.judge()


class LintTest(Repo):
    def test_should_accept_a_file_that_matches(self):
        self.assertEqual(self.lint(), [])

    def test_should_refuse_a_result_written_by_hand(self):
        self.assertIn("unknown key 'state'", self.lint(state="proven")[0])

    def test_should_refuse_a_text_that_differs_from_v1(self):
        self.assertIn("differs from v1.md", self.lint(text="Two and two make five.")[0])

    def test_should_refuse_a_missing_and_an_unknown_exit(self):
        problems = exits.lint([self.row(id="M9-9")], V1, self.root)
        self.assertEqual([p.split(":")[0] for p in problems], ["M1-1", "M1-2", "M9-9"])

    def test_should_refuse_a_test_that_is_not_there(self):
        self.assertIn("no test named", self.lint(tests=[{**TEST, "name": "gone"}])[0])

    def test_should_refuse_a_fault_the_code_moved_away_from(self):
        self.assertIn("0 times", self.lint(faults=[{**FAULT, "find": "a % b"}])[0])

    def test_should_refuse_tests_without_a_fault(self):
        self.assertIn("no fault", self.lint(faults=[])[0])

    def test_should_refuse_an_empty_row(self):
        self.assertIn("under 'missing'", self.lint(tests=[], faults=[])[0])


class ReportTest(unittest.TestCase):
    def test_should_read_junit(self):
        xml = ('<testsuites><testsuite><testcase name="a()"/><testcase name="b()"><failure/></testcase>'
               '<testcase name="c()"><skipped/></testcase></testsuite></testsuites>')
        self.assertEqual(exits.parse_junit(xml), {"a()": True, "b()": False, "c()": False})

    def test_should_read_the_flutter_report(self):
        text = "\n".join([
            '{"type":"testStart","test":{"id":1,"name":"loading /x_test.dart"}}',
            '{"type":"testDone","testID":1,"result":"success","hidden":true,"skipped":false}',
            '{"type":"testStart","test":{"id":2,"name":"Queue keeps a photo"}}',
            '{"type":"testDone","testID":2,"result":"failure","hidden":false,"skipped":false}'])
        self.assertEqual(exits.parse_flutter(text), {"Queue keeps a photo": False})

    def test_should_match_a_test_by_its_own_name_only(self):
        self.assertTrue(exits.outcome("adds", {"adds()": True}))
        self.assertTrue(exits.outcome("adds", {"Sum > adds": True}))
        self.assertIsNone(exits.outcome("adds", {"adds two()": True}))
        self.assertFalse(exits.outcome("adds", {"adds(String)[1]": True, "adds(String)[2]": False}))


if __name__ == "__main__":
    unittest.main()
