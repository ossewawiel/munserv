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

    def test_should_see_the_cases_and_the_body_around_a_name(self):
        table = "describe('x', () => {\n  it.each([\n    [1, 2],\n  ])('a b', (n) => {\n    expect(n)\n  })\n})\n"
        self.assertEqual(exits.test_text("a b", table), "\n".join(table.splitlines()[1:6]))
        shown = "class A {\n    @Test\n    @DisplayName(\"a b\")\n    fun ab() {\n        check(1)\n    }\n}\n"
        self.assertEqual(exits.test_text("a b", shown), "\n".join(shown.splitlines()[1:6]))
        for head in ("    @Test fun `a b`() {", '    @Test @DisplayName("a b") fun ab() {',
                     '    @DisplayName("a b")\n    @CsvSource(\n        "1, 2",\n    )\n    fun ab() {',
                     '    @DisplayName("a b")\n    // why\n    fun ab() {'):
            with self.subTest(head=head):
                self.assertIn("check(2)", exits.test_text(
                    "a b", "class A {\n" + head + "\n        check(1)\n        check(2)\n    }\n}\n"))

    def test_should_see_a_switch_around_a_test(self):
        row = {"id": "M1-1", "tests": [TEST]}
        for name, on, off in (
                ("class", "class A {\n    fun `adds up`() {\n    }\n}\n", "@Disabled\nclass A {\n    fun `adds up`() {\n    }\n}\n"),
                ("group", "describe('x', () => {\n  it('adds up', () => {\n  })\n})\n",
                 "describe.skip('x', () => {\n  it('adds up', () => {\n  })\n})\n"),
                ("dart group", "group('x', () {\n  test('adds up', () {\n  });\n});\n",
                 "group('x', () {\n  test('adds up', () {\n  });\n}, skip: true);\n")):
            with self.subTest(name=name):
                self.assertEqual(exits.proof_changes([row], [row], lambda _: on, lambda _: on), [])
                self.assertEqual(exits.proof_changes([row], [row], lambda _: on, lambda _: off), ["M1-1: 'adds up'"])

    def test_should_not_take_a_test_or_a_way_round_for_the_app(self):
        for file in ("web/src/a/b.ts", "mobile/lib/a.dart", "backend/src/main/kotlin/A.kt"):
            self.assertTrue(exits.PRODUCT_CODE.match(file), file)
        for file in ("web/src/a/b.spec.ts", "web/src/a/__tests__/b.ts", "mobile/lib/../test/x.dart"):
            self.assertFalse(exits.PRODUCT_CODE.match(file), file)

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


SCRIPT = "scripts/console/showcase_reset.py"
SCRIPT_TESTS = "scripts/test-showcase-data.py"
SCRIPT_CODE = "def add(a, b):\n    return a + b\n"
SCRIPT_TEST_CODE = """import unittest
from console.showcase_reset import add


class SumTest(unittest.TestCase):
    def setUp(self):
        self.two = 2

    def test_adds_up(self):
        self.assertEqual(add(self.two, 2), 4)

    def test_adds_up_in_parts(self):
        for a, b, c in ((1, 2, 3), (2, 1, 3)):
            with self.subTest(a=a):
                self.assertEqual(add(a, b), c)

    def test_breaks(self):
        add(None, 1)

    @unittest.skip("later")
    def test_later(self):
        pass

    @unittest.expectedFailure
    def test_may_fail(self):
        self.assertEqual(add(1, 1), 3)
"""


class ScriptSuiteTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        for file, text in ((SCRIPT, SCRIPT_CODE), (SCRIPT_TESTS, SCRIPT_TEST_CODE), ("scripts/console/__init__.py", "")):
            (self.root / file).parent.mkdir(parents=True, exist_ok=True)
            (self.root / file).write_bytes(text.encode())
        for command in (["init", "-q"], ["add", "."],
                        ["-c", "user.name=t", "-c", "user.email=t@t.invalid", "commit", "-qm", "x"]):
            subprocess.run(["git", *command], cwd=self.root, check=True)

    def judge(self, name, replace="a - b"):
        row = {"id": "M1-1", "tests": [{"suite": "scripts", "file": SCRIPT_TESTS, "name": name}],
               "faults": [{"file": SCRIPT, "find": "a + b", "replace": replace}]}
        return exits.judge(row, set(), lambda suite, files: exits.run_suite(suite, files, self.root), self.root)

    def test_should_prove_an_exit_with_a_python_test(self):
        for name in ("test_adds_up", "test_adds_up_in_parts"):
            with self.subTest(name=name):
                self.assertEqual(self.judge(name)[0], exits.PROVEN)

    def test_should_tell_how_each_python_test_ended(self):
        ends = exits.run_suite("scripts", [SCRIPT_TESTS], self.root)[SCRIPT_TESTS]
        self.assertEqual(ends, {"test_adds_up": [exits.PASSED], "test_adds_up_in_parts": [exits.PASSED],
                                "test_breaks": [exits.ERROR], "test_later": [exits.SKIPPED], "test_may_fail": [exits.SKIPPED]})

    def test_should_not_prove_an_exit_with_a_python_test_that_cannot_run(self):
        for name in ("test_breaks", "test_later", "test_may_fail", "test_gone"):
            with self.subTest(name=name):
                self.assertEqual(self.judge(name)[0], exits.FAILING)

    def test_should_not_count_a_fault_that_stops_the_script(self):
        for replace in ("a +", "a + b + c"):
            with self.subTest(replace=replace):
                self.assertEqual(self.judge("test_adds_up", replace)[0], exits.WEAK)

    def test_should_accept_only_the_showcase_scripts_as_the_product(self):
        for file in (SCRIPT, "scripts/showcase-reset.py", "scripts/console/showcase.py"):
            self.assertTrue(exits.PRODUCT_CODE.match(file), file)
        for file in ("scripts/check-exits.py", "scripts/test-showcase-data.py", "scripts/console/services.py",
                     "scripts/console/showcase_reset.py.md", "scripts/tui/showcase.py"):
            self.assertFalse(exits.PRODUCT_CODE.match(file), file)

    def test_should_lint_the_name_and_the_place_of_a_python_test(self):
        def problems(**change):
            row = {"tests": [{"suite": "scripts", "file": SCRIPT_TESTS, "name": "test_adds_up", **change}],
                   "faults": [{"file": SCRIPT, "find": "a + b", "replace": "a - b"}]}
            return " ".join(exits.lint_row(row, self.root))
        self.assertEqual(problems(), "")
        self.assertIn("has 0 tests named", problems(name="test_adds"))
        self.assertIn("is not a scripts/test-showcase*.py file", problems(file=SCRIPT))

    def ends_of(self, code):
        (self.root / SCRIPT_TESTS).write_text(code, encoding="utf-8")
        return exits.run_suite("scripts", [SCRIPT_TESTS], self.root).get(SCRIPT_TESTS)

    def test_should_leave_no_bytecode_that_outlives_a_fault(self):
        ends = self.ends_of("import subprocess, sys, unittest\nfrom pathlib import Path\n\n\nclass A(unittest.TestCase):\n"
                            "    def test_x(self):\n        subprocess.run([sys.executable, '-c', 'import console.showcase_reset'],\n"
                            "                       cwd=Path(__file__).parent, check=True)\n")
        self.assertEqual(ends, {"test_x": [exits.PASSED]})
        self.assertEqual(list(self.root.rglob("*.pyc")), [])

    def test_should_trust_no_test_when_its_class_breaks(self):
        ends = self.ends_of("import unittest\n\n\nclass A(unittest.TestCase):\n    def test_x(self):\n        pass\n\n"
                            "    @classmethod\n    def tearDownClass(cls):\n        raise OSError('gone')\n")
        self.assertEqual(exits.outcome("test_x", ends), exits.ERROR)

    def test_should_read_a_failure_that_the_terminal_cannot_print(self):
        ends = self.ends_of("import unittest\n\n\nclass A(unittest.TestCase):\n    def test_x(self):\n"
                            "        self.assertEqual('\u2192', 'x')\n")
        self.assertEqual(ends, {"test_x": [exits.FAILED]})

    def test_should_refuse_a_test_that_cannot_be_compared(self):
        for code in ("def test_x(self):\n    pass\n\n\nclass A(unittest.TestCase):\n    pass\n\n\nA.test_x = test_x\n",
                     "class A(unittest.TestCase):\n    if True:\n        def test_x(self):\n            pass\n"):
            (self.root / SCRIPT_TESTS).write_text("import unittest\n\n\n" + code, encoding="utf-8")
            with self.subTest(code=code):
                row = {"missing": "x", "tests": [{"suite": "scripts", "file": SCRIPT_TESTS, "name": "test_x"}]}
                self.assertIn("does not stand directly in a class", " ".join(exits.lint_row(row, self.root)))

    def test_should_see_what_a_python_test_leans_on(self):
        code = ("import unittest\nCASES = [1, 2]\n\n\nclass Base(unittest.TestCase):\n    def setUp(self):\n        self.a = 1\n\n\n"
                "class A(Base):\n    b = 2\n\n    def test_x(self):\n        self.assertIn(self.a, CASES)\n\n"
                "    def tearDown(self):\n        self.assertEqual(self.b, 2)\n")
        whole = exits.script_test_text("test_x", code)
        for old, new in (("[1, 2]", "[1]"), ("self.a = 1", "self.a = 2"), ("b = 2", "b = 3"),
                         ("        self.assertEqual(self.b, 2)", "        pass")):
            with self.subTest(new=new):
                self.assertNotEqual(whole, exits.script_test_text("test_x", code.replace(old, new)))
        more = code + "\n    def test_y(self):\n        pass  # new\n\n\nclass B(Base):\n    def test_z(self):\n        pass\n"
        self.assertEqual(whole, exits.script_test_text("test_x", more))

    def test_should_see_what_changes_a_python_test(self):
        def text(code, name="test_adds_up"):
            return exits.script_test_text(name, code)
        whole = text(SCRIPT_TEST_CODE)
        self.assertIn("self.two = 2", whole)
        self.assertNotIn("test_breaks", whole)
        self.assertEqual(whole, text(SCRIPT_TEST_CODE.replace("add(None, 1)", "add(None, 2)")))
        for old, new in (("self.two = 2", "self.two = 3"), ("self.two, 2), 4", "self.two, 2), 5"),
                         ("    def test_adds_up(self)", "    @unittest.skip('x')\n    def test_adds_up(self)"),
                         ("class SumTest", "@unittest.skip('x')\nclass SumTest")):
            with self.subTest(new=new):
                self.assertNotEqual(whole, text(SCRIPT_TEST_CODE.replace(old, new)))
        self.assertIn("unittest.skip", text(SCRIPT_TEST_CODE, "test_later"))
        self.assertEqual(text(SCRIPT_TEST_CODE, "test_gone"), "")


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
