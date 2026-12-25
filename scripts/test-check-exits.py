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
CODE = "fun add(a, b) = a + b\n"
PRODUCT = "backend/src/main/Sum.kt"
TESTS = "backend/src/test/SumTest.kt"
TEST = {"suite": "backend", "file": TESTS, "name": "adds up"}
OTHER = {"suite": "backend", "file": TESTS, "name": "says hello"}
FAULT = {"file": PRODUCT, "find": "a + b", "replace": "a - b"}


class Repo(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        for file, text in ((PRODUCT, CODE), (TESTS, "fun `adds up`()\nfun `never adds up`()\nfun `says hello`()\n")):
            (self.root / file).parent.mkdir(parents=True)
            (self.root / file).write_bytes(text.encode())
        self.runs = 0
        for command in (["init", "-q"], ["add", "."],
                        ["-c", "user.name=t", "-c", "user.email=t@t.invalid", "commit", "-qm", "x"]):
            subprocess.run(["git", *command], cwd=self.root, check=True)

    def runner(self, _suite, files):
        """'adds up' notices a change to the sum. 'says hello' passes whatever the code does."""
        self.runs += 1
        code = (self.root / PRODUCT).read_text(encoding="utf-8")
        if "syntax error" in code:
            return {}
        adds = exits.PASSED if "a + b" in code else exits.ERROR if "no database" in code else exits.FAILED
        return {f: {"adds up": [adds], "says hello": [exits.PASSED]} for f in files}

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
        self.assertEqual((self.root / PRODUCT).read_bytes(), CODE.encode())

    def test_should_not_prove_an_exit_when_nothing_notices_the_fault(self):
        self.assertEqual(self.judge(tests=[OTHER])[0], exits.WEAK)

    def test_should_not_prove_an_exit_when_one_of_its_tests_never_fails(self):
        state, why = self.judge(tests=[TEST, OTHER])
        self.assertEqual(state, exits.WEAK)
        self.assertIn("says hello", why)

    def test_should_not_count_a_fault_that_stops_the_code_from_compiling(self):
        state, why = self.judge(faults=[{**FAULT, "replace": "syntax error"}])
        self.assertEqual(state, exits.WEAK)
        self.assertIn("fails no assertion", why)

    def test_should_not_count_a_test_that_fails_for_another_reason(self):
        state, why = self.judge(faults=[{**FAULT, "replace": "no database"}])
        self.assertEqual(state, exits.WEAK)
        self.assertIn("stops with an error", why)

    def test_should_not_prove_an_exit_when_its_test_stays_broken_after_the_fault(self):
        steady = self.runner

        def outage(suite, files):
            results = steady(suite, files)
            return {f: {"adds up": [exits.FAILED]} for f in files} if self.runs > 1 else results
        state, why = exits.judge(self.row(), set(), outage, self.root)
        self.assertEqual(state, exits.WEAK)
        self.assertIn("with every fault gone", why)

    def test_should_not_crash_on_a_row_without_a_fault(self):
        self.assertEqual(self.judge(faults=None, waits_on=[7])[0], exits.WEAK)

    def test_should_fail_an_exit_when_its_test_fails_on_the_real_code(self):
        (self.root / PRODUCT).write_text("a * b", encoding="utf-8")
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
        (self.root / PRODUCT).write_text(CODE + "// mine\n", encoding="utf-8")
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
        self.assertIn("0 tests named", self.lint(tests=[{**TEST, "name": "gone"}])[0])

    def test_should_refuse_a_test_name_used_twice(self):
        with (self.root / TESTS).open("a", encoding="utf-8") as f:
            f.write("fun `adds up`()\n")
        self.assertIn("2 tests named", self.lint()[0])

    def test_should_refuse_a_fault_outside_the_app(self):
        for file in (TESTS, "web/src/test/setup.ts", "web/src/App.test.tsx", "scripts/x.py"):
            with self.subTest(file):
                self.assertIn("not in the app's own code", self.lint(faults=[{**FAULT, "file": file}])[0])

    def test_should_refuse_a_fault_the_code_moved_away_from(self):
        self.assertIn("0 times", self.lint(faults=[{**FAULT, "find": "a % b"}])[0])

    def test_should_refuse_tests_without_a_fault(self):
        self.assertIn("no fault", self.lint(faults=[])[0])

    def test_should_refuse_an_empty_row(self):
        self.assertIn("under 'missing'", self.lint(tests=[], faults=[])[0])


class SeparateTest(Repo):
    """The agent that builds a thing does not write the test that proves it."""

    ROWS = "exits:\n  - {id: M1-1, missing: a test}\n"
    PROOF = f"exits:\n  - {{id: M1-1, tests: [{{suite: backend, file: {TESTS}, name: adds up}}]}}\n"

    def git(self, *args):
        subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@t.invalid", *args], cwd=self.root, check=True)

    def branch(self, start: str, **files: str) -> list[str]:
        """The verdict on a branch that starts with these rows and then writes these files."""
        paths = {"rows": "specs/requirements/exits.yaml", "app": PRODUCT, "test": TESTS}
        (self.root / paths["rows"]).parent.mkdir(parents=True, exist_ok=True)
        (self.root / paths["rows"]).write_text(start, encoding="utf-8")
        self.git("add", ".")
        self.git("commit", "-qm", "rows")
        self.git("tag", "base")
        for name, text in files.items():
            (self.root / paths[name]).write_text(text, encoding="utf-8")
        self.git("commit", "-qam", "work")
        return exits.separate("base", self.root)

    def test_should_refuse_code_and_its_proof_on_one_branch(self):
        self.assertIn("M1-1", self.branch(self.ROWS, app="fun add() = 1\n", rows=self.PROOF)[0])

    def test_should_refuse_code_with_a_change_to_a_test_that_proves_an_exit(self):
        self.assertIn("adds up", self.branch(self.PROOF, app="fun add() = 1\n", test="fun `adds up`() = Unit\n")[0])

    def test_should_accept_code_with_other_changes_in_the_same_test_file(self):
        test = "val added = 1\nfun `adds up`()\nfun `adds more`() = Unit\nfun `says hello`()\n"
        self.assertEqual(self.branch(self.PROOF, app="fun add() = 1\n", test=test), [])

    def test_should_accept_code_that_makes_an_exit_unproven_again(self):
        open_again = self.PROOF.replace("tests:", "missing: the new rule, tests:")
        self.assertEqual(self.branch(self.PROOF, app="fun add() = 1\n", rows=open_again, test="\n"), [])

    def test_should_refuse_code_that_makes_an_exit_easier(self):
        rows = self.ROWS.replace("missing: a test", "missing: a test, text: long, waits_on: [7]")
        for easier in (rows.replace("text: long", "text: short"), rows.replace("[7]", "[]"),
                       rows.replace("missing: a test", "missing: less")):
            with self.subTest(easier):
                a, b = (exits.yaml.safe_load(t)["exits"] for t in (rows, easier))
                self.assertEqual(exits.proof_changes(a, b, str, str), ["M1-1"])

    def test_should_find_the_whole_test_and_no_more(self):
        kotlin = "    @Test\n    fun `a b`(\n        x: Int,\n    ) {\n        if (x) {\n        }\n    }\n\n    fun other() {\n    }\n"
        self.assertEqual(exits.test_text("a b", kotlin), "\n".join(kotlin.splitlines()[:7]))
        web = "  it('a b', () => {\n    go();\n  });\n  it('c', () => {\n  });\n"
        self.assertEqual(exits.test_text("a b", web), "\n".join(web.splitlines()[:3]))
        self.assertEqual(exits.test_text("gone", web), "")

    def test_should_find_the_body_of_a_test_whose_name_stands_on_its_own_line(self):
        dart = "  group('g', () {\n    test(\n      'a b',\n      () async {\n        go();\n      },\n    );\n    test('c', () {\n    });\n"
        self.assertEqual(exits.test_text("a b", dart), "\n".join(dart.splitlines()[1:7]))

    def test_should_see_an_annotation_that_switches_a_test_off(self):
        kotlin = "    fun setUp() {\n    }\n    @Test\n    fun `a b`() {\n    }\n"
        self.assertEqual(exits.test_text("a b", kotlin), "\n".join(kotlin.splitlines()[2:]))
        cases = "    @ParameterizedTest\n    @CsvSource(\n        \"1\",\n    )\n    fun `a b`() {\n    }\n"
        self.assertEqual(exits.test_text("a b", cases), cases.rstrip("\n"))
        off = kotlin.replace("@Test", "@Disabled\n    @Test")
        self.assertNotEqual(exits.test_text("a b", kotlin), exits.test_text("a b", off))

    def test_should_leave_the_tests_of_an_unproven_exit_free(self):
        rows = exits.yaml.safe_load(self.PROOF.replace("tests:", "missing: the new rule, tests:"))["exits"]
        self.assertEqual(exits.proof_changes(rows, rows, lambda _: "fun `adds up`()\n", lambda _: "\n"), [])

    def test_should_accept_the_proof_on_its_own(self):
        self.assertEqual(self.branch(self.ROWS, rows=self.PROOF, test="fun `adds up`() {}\n"), [])

    def test_should_accept_code_with_its_own_unit_tests(self):
        self.assertEqual(self.branch(self.ROWS, app="fun add() = 1\n", test="fun `adds up`() {}\n"), [])

    def test_should_accept_code_that_moves_the_text_of_a_fault(self):
        moved = self.PROOF.replace("}]}", "}], faults: [{file: a, find: b, replace: c}]}")
        self.assertEqual(self.branch(self.PROOF, app="fun add() = 1\n", rows=moved), [])


class ReportTest(unittest.TestCase):
    def test_should_read_gradles_report(self):
        xml = """<testsuite><testcase name="adds()"/><testcase name="adds two(String)[1]"/>
            <testcase name="adds two(String)[2]"><failure type="java.lang.AssertionError"/></testcase>
            <testcase name="loads()"><failure type="java.lang.IllegalStateException"/></testcase>
            <testcase name="later()"><skipped/></testcase></testsuite>"""
        self.assertEqual(exits.parse_junit(xml, "backend"), {
            "adds": [exits.PASSED], "adds two": [exits.PASSED, exits.FAILED], "loads": [exits.ERROR],
            "later": [exits.SKIPPED]})

    def test_should_read_vitests_report(self):
        xml = """<testsuites><testsuite><testcase name="Sum &gt; adds"/>
            <testcase name="Sum &gt; shows"><failure type="TestingLibraryElementError"/></testcase>
            <testcase name="Sum &gt; reads"><failure type="Error" message="[2mexpect([22m[31melement[39m[2m).toHaveTextContent()[22m"/></testcase>
            <testcase name="Sum &gt; loads"><failure type="Error" message="network"/></testcase>
            <testcase name="Sum &gt; draws"><failure type="TypeError"/></testcase></testsuite></testsuites>"""
        self.assertEqual(exits.parse_junit(xml, "web"),
                         {"adds": [exits.PASSED], "shows": [exits.FAILED], "reads": [exits.FAILED], "loads": [exits.ERROR],
                          "draws": [exits.ERROR]})

    def test_should_read_flutters_report(self):
        text = "\n".join([
            '{"type":"group","group":{"id":1,"name":""}}', '{"type":"group","group":{"id":2,"name":"Queue"}}',
            '{"type":"testStart","test":{"id":3,"name":"loading /x_test.dart","groupIDs":[]}}',
            '{"type":"testDone","testID":3,"result":"success","hidden":true,"skipped":false}',
            '{"type":"testStart","test":{"id":4,"name":"Queue keeps a photo","groupIDs":[1,2]}}',
            '{"type":"testDone","testID":4,"result":"failure","hidden":false,"skipped":false}',
            '{"type":"testStart","test":{"id":5,"name":"Queue opens","groupIDs":[1,2]}}',
            '{"type":"testDone","testID":5,"result":"error","hidden":false,"skipped":false}',
            '{"type":"testStart","test":{"id":6,"name":"Queue shows","groupIDs":[1,2]}}',
            '{"type":"print","testID":6,"message":"The following TestFailure was thrown running a test:\\nExpected: x"}',
            '{"type":"testDone","testID":6,"result":"error","hidden":false,"skipped":false}'])
        self.assertEqual(exits.parse_flutter(text), {"keeps a photo": [exits.FAILED], "opens": [exits.ERROR], "shows": [exits.FAILED]})

    def test_should_add_up_nested_classes_that_share_a_test_name(self):
        with tempfile.TemporaryDirectory() as folder:
            for file, body in (("TEST-a.SumTest$One.xml", '<failure type="AssertionError"/>'), ("TEST-a.SumTest$Two.xml", ""),
                               ("TEST-a.SumTestOther.xml", "<skipped/>")):
                (Path(folder) / file).write_text(f'<testsuite><testcase name="adds()">{body}</testcase></testsuite>')
            results = exits._backend_results(Path(folder), "a.SumTest")
        self.assertEqual(results, {"adds": [exits.FAILED, exits.PASSED]})
        self.assertEqual(exits.outcome("adds", results), exits.FAILED)

    def test_should_not_take_a_longer_name_for_the_test(self):
        self.assertEqual(exits.outcome("adds up", {"never adds up": [exits.PASSED]}), exits.ABSENT)


if __name__ == "__main__":
    unittest.main()
