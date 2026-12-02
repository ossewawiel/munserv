#!/usr/bin/env python3
"""Tests for .claude/hooks/guard-dispatch.sh: run it against a stub `claude`, a stub bob-doctor and the real node.

The hook refuses an implementer dispatch unless the bob-core install that counts for this checkout has a
bob-doctor and that doctor exits 0. The doctor's own checks (enabled, version floor, manifest, agent map)
are bob-core's and are tested in prject-bob; here a stub doctor prints what it is told to. Each case feeds
the hook a PreToolUse payload and checks the exit code (2 blocks) and, for a refusal, the line it returns.
Needs node on PATH (CI's ubuntu-latest has it; in the container: TEST_APT=nodejs).

Usage: python3 scripts/test-guard-dispatch.py
"""
from __future__ import annotations

import atexit
import json
import os
import re
import shutil
import stat
import subprocess
import tempfile
import time
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
HOOK = ROOT / ".claude" / "hooks" / "guard-dispatch.sh"
TICK = ROOT / "scripts" / "factory-tick.sh"
# The hook runs the lookup and doctor from CLAUDE_PROJECT_DIR, so it must exist.
PROJECT = str(Path(tempfile.mkdtemp(prefix="munserv-checkout-")).resolve())
atexit.register(shutil.rmtree, PROJECT, True)

STUB_CLAUDE = """#!/usr/bin/env bash
echo "$*" >> "$STUB_DIR/calls"
[ -f "$STUB_DIR/fail" ] && exit 1
[ -f "$STUB_DIR/hang" ] && sleep 5
cat "$STUB_DIR/plugins.json"
"""

# bob-core's bob-doctor, faked. The real one reads the plugin list itself, so it logs its PATH: it must
# find the claude the hook found.
STUB_DOCTOR = """
const fs = require('fs');
const dir = process.env.STUB_DIR;
fs.appendFileSync(dir + '/doctor', JSON.stringify({ argv: process.argv.slice(2), cwd: process.cwd(), path: process.env.PATH }) + '\\n');
if (fs.existsSync(dir + '/doctor-hang')) { setTimeout(() => {}, 5000); return; }
const rc = Number(process.env.STUB_DOCTOR_RC || 0);
const out = process.env.STUB_DOCTOR_OUT ?? 'bob-doctor: ok — bob-core 0.6.0 (user), floor 0.6.0, node v24.0.0, 3 mapped agents';
if (out) (rc === 0 ? console.log : console.error)(out);
process.exit(rc);
"""


def bob(install: str | None = None, scope: str = "user", project: str | None = None, version: str = "0.6.0",
        plugin_id: str = "bob-core@prject-bob") -> dict:
    """A plugin list entry; install None means the run's fake install with a bob-doctor."""
    entry = {"id": plugin_id, "version": version, "scope": scope, "enabled": True, "installPath": install or "@INSTALL@"}
    if project is not None:
        entry["projectPath"] = project
    return entry


def payload(agent: str | None, prompt: str = "Implement the story in specs/features/x/1-a-backend.md.",
            compact: bool = False) -> str:
    tool_input: dict = {"description": "story", "prompt": prompt}
    if agent is not None:
        tool_input["subagent_type"] = agent
    body = {"hook_event_name": "PreToolUse", "tool_name": "Agent", "tool_input": tool_input}
    return json.dumps(body, separators=(",", ":")) if compact else json.dumps(body)


def path_without(path: str, tool: str, shim: Path) -> str:
    """PATH with `tool` gone: each folder holding it is swapped for a shim folder linking the rest."""
    shim.mkdir(exist_ok=True)
    dirs: list[str] = []
    for d in path.split(os.pathsep):
        folder = Path(d)
        if not (folder / tool).exists():
            dirs.append(d)
            continue
        for f in folder.iterdir():
            if f.name != tool and not (shim / f.name).exists():
                try:
                    (shim / f.name).symlink_to(f)
                except OSError:
                    pass
        if str(shim) not in dirs:
            dirs.append(str(shim))
    return os.pathsep.join(dirs)


class Run:
    code: int
    out: str
    calls: list[str]
    doctor: list[dict]
    home: str


def run_hook(stdin: str, plugins: str | list | tuple = (), *, fail: bool = False, hang: bool = False, doctor_hang: bool = False,
             claude: str = "path", node: bool = True, env: dict | None = None) -> Run:
    """claude: "path" (stub on PATH), "home" (stub only in $HOME/.local/bin) or "none"."""
    with tempfile.TemporaryDirectory() as tmp:
        d = Path(tmp)
        install = d / "bob-core"
        (install / "bin").mkdir(parents=True)
        (install / "bin" / "bob-doctor").write_text(STUB_DOCTOR)
        text = plugins if isinstance(plugins, str) else json.dumps(list(plugins))
        (d / "plugins.json").write_text(text.replace("@INSTALL@", str(install)))
        (d / "calls").write_text("")
        (d / "doctor").write_text("")
        for flag, on in (("fail", fail), ("hang", hang), ("doctor-hang", doctor_hang)):
            if on:
                (d / flag).write_text("")
        stub = d / "bin"
        stub.mkdir()
        home_bin = d / "home" / ".local" / "bin"
        home_bin.mkdir(parents=True)
        if claude != "none":
            c = (stub if claude == "path" else home_bin) / "claude"
            c.write_text(STUB_CLAUDE)
            c.chmod(c.stat().st_mode | stat.S_IEXEC)
        path = path_without(os.environ["PATH"], "claude", d / "shim-claude")
        if not node:
            path = path_without(path, "node", d / "shim-node")
        full_env = {**os.environ, "PATH": f"{stub}{os.pathsep}{path}", "STUB_DIR": str(d), "HOME": str(d / "home"),
                    "CLAUDE_PROJECT_DIR": PROJECT, **(env or {})}
        for k in ("GUARD_LOOKUP_TIMEOUT", "GUARD_DOCTOR_TIMEOUT", "STUB_DOCTOR_OUT", "STUB_DOCTOR_RC"):
            if env is None or k not in env:
                full_env.pop(k, None)
        r = subprocess.run(["bash", str(HOOK)], input=stdin, capture_output=True, text=True, env=full_env, cwd=d)
        run = Run()
        run.code, run.out = r.returncode, r.stdout + r.stderr
        run.calls = [c for c in (d / "calls").read_text().splitlines() if c]
        run.doctor = [json.loads(ln) for ln in (d / "doctor").read_text().splitlines() if ln]
        run.home = str(d / "home")
        return run


class Dispatch(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        # Fail, not skip: a skipped class would pass CI with the hook untested.
        if not shutil.which("node"):
            raise RuntimeError("node is not on PATH; these tests run the hook with the real node (container: TEST_APT=nodejs)")

    def assertRefused(self, r: Run, *needles: str) -> None:
        self.assertEqual(r.code, 2, r.out)
        self.assertIn("Dispatch no implementer in this session, even after the fix", r.out)
        for needle in needles:
            self.assertIn(needle, r.out)

    def test_other_agents_pass_without_reading_the_plugin_list(self):
        for agent in ("reviewer", "general-purpose", "feature-planner", "Explore", None):
            with self.subTest(agent):
                r = run_hook(payload(agent), fail=True)
                self.assertEqual(r.code, 0, r.out)
                self.assertEqual(r.calls, [])
                self.assertEqual(r.doctor, [])

    def test_an_implementer_passes_when_bob_doctor_is_ok(self):
        for agent in ("backend-implementer", "web-implementer", "mobile-implementer", "bob-kotlin:implementer"):
            with self.subTest(agent):
                r = run_hook(payload(agent), [bob()])
                self.assertEqual(r.code, 0, r.out)
                self.assertEqual(len(r.doctor), 1)

    def test_bob_doctor_runs_once_on_this_checkout(self):
        r = run_hook(payload("backend-implementer"), [bob()])
        self.assertEqual(r.code, 0, r.out)
        self.assertEqual(len(r.doctor), 1, r.doctor)
        self.assertEqual(str(Path(r.doctor[0]["cwd"]).resolve()), PROJECT)
        self.assertEqual(r.doctor[0]["argv"], [PROJECT])

    def test_every_agent_bob_core_gates_is_checked_here(self):
        # The hook gates by name; .bob/factory.json is what bob-core gates. A new agent there that
        # this hook missed would dispatch ungated.
        agents = json.loads((ROOT / ".bob" / "factory.json").read_text())["agents"]
        self.assertTrue(agents)
        for agent in agents:
            with self.subTest(agent):
                self.assertEqual(run_hook(payload(agent), []).code, 2)

    def test_a_problem_bob_doctor_reports_is_refused_with_its_lines(self):
        lines = ("bob-doctor: bob-core@prject-bob is disabled for this checkout. Fix: claude plugin enable bob-core@prject-bob\n"
                 "bob-doctor: bob-core 0.5.0 is below this repo's floor 0.6.0. Fix: claude plugin update bob-core@prject-bob")
        r = run_hook(payload("web-implementer"), [bob()], env={"STUB_DOCTOR_OUT": lines, "STUB_DOCTOR_RC": "1"})
        self.assertRefused(r, "claude plugin enable bob-core@prject-bob", "below this repo's floor 0.6.0")
        self.assertNotIn("\n", r.out.strip(), "the refusal is one line")

    def test_a_doctor_that_stops_with_no_output_is_refused(self):
        for rc in ("1", "2", "3"):
            with self.subTest(rc):
                r = run_hook(payload("web-implementer"), [bob()], env={"STUB_DOCTOR_OUT": "", "STUB_DOCTOR_RC": rc})
                self.assertRefused(r, f"exit {rc} and no output")

    def test_no_bob_core_is_refused_with_the_install_command(self):
        r = run_hook(payload("backend-implementer"), [bob(plugin_id="bob-kotlin@prject-bob")])
        self.assertRefused(r, "claude plugin install bob-core@prject-bob")
        self.assertEqual(r.doctor, [])

    def test_another_projects_install_does_not_count(self):
        # claude plugin list reports other projects' project-scope installs as enabled too.
        r = run_hook(payload("web-implementer"), [bob(scope="project", project="/work/other")])
        self.assertRefused(r, "not in claude plugin list --json for this checkout")
        self.assertEqual(r.doctor, [])

    def test_this_projects_install_counts_with_a_trailing_slash(self):
        for scope in ("project", "local"):
            with self.subTest(scope):
                r = run_hook(payload("web-implementer"), [bob(scope=scope, project=PROJECT + "/")])
                self.assertEqual(r.code, 0, r.out)

    def test_the_most_specific_install_runs_its_doctor(self):
        # A user copy with a doctor must not vouch for a local copy in this checkout that has none.
        r = run_hook(payload("web-implementer"), [bob(), bob("/nowhere/bob-core", scope="local", project=PROJECT, version="0.4.0")])
        self.assertRefused(r, "bob-core 0.4.0 has no bob-doctor", "claude plugin update bob-core@prject-bob")
        self.assertEqual(r.doctor, [])

    def test_a_bob_core_older_than_bob_doctor_is_refused(self):
        r = run_hook(payload("web-implementer"), [bob("/nowhere/bob-core", version="0.4.0")])
        self.assertRefused(r, "bob-core 0.4.0 has no bob-doctor")

    def test_a_hanging_plugin_list_is_refused_before_the_hook_timeout(self):
        # PR 316 review B1: Claude Code runs the tool when a hook outlives its timeout.
        started = time.monotonic()
        r = run_hook(payload("backend-implementer"), [bob()], hang=True, env={"GUARD_LOOKUP_TIMEOUT": "1"})
        self.assertRefused(r, "ran past 1s")
        self.assertLess(time.monotonic() - started, 4)
        self.assertEqual(r.doctor, [])

    def test_a_hanging_doctor_is_refused_before_the_hook_timeout(self):
        started = time.monotonic()
        r = run_hook(payload("backend-implementer"), [bob()], doctor_hang=True, env={"GUARD_DOCTOR_TIMEOUT": "1"})
        self.assertRefused(r, "bob-doctor ran past 1s")
        self.assertLess(time.monotonic() - started, 4)

    def test_both_timeouts_fit_under_the_hook_timeout(self):
        text = HOOK.read_text()
        lookup = re.search(r'GUARD_LOOKUP_TIMEOUT:-(\d+)', text)
        doctor = re.search(r'GUARD_DOCTOR_TIMEOUT:-(\d+)', text)
        assert lookup and doctor
        self.assertLess(int(lookup.group(1)) + int(doctor.group(1)), hook_entry()["timeout"] - 2)

    def test_a_failing_plugin_list_fails_closed(self):
        r = run_hook(payload("backend-implementer"), [bob()], fail=True)
        self.assertRefused(r, "claude plugin list --json failed")
        self.assertEqual(r.doctor, [])

    def test_an_unparseable_plugin_list_fails_closed(self):
        for text in ("not json", "{}", ""):
            with self.subTest(text):
                r = run_hook(payload("backend-implementer"), text)
                self.assertRefused(r)
                self.assertEqual(r.doctor, [])

    def test_no_claude_cli_fails_closed(self):
        r = run_hook(payload("backend-implementer"), [bob()], claude="none")
        self.assertRefused(r, "claude CLI is not on PATH")

    def test_doctor_finds_the_claude_the_hook_found_in_home(self):
        # Hooks may run without ~/.local/bin on PATH; doctor reads the plugin list itself.
        r = run_hook(payload("backend-implementer"), [bob()], claude="home")
        self.assertEqual(r.code, 0, r.out)
        self.assertEqual(len(r.doctor), 1, r.doctor)
        home_bin = Path(r.home) / ".local" / "bin"
        self.assertIn(str(home_bin), r.doctor[0]["path"].split(os.pathsep))

    def test_no_node_is_refused_before_anything_else(self):
        r = run_hook(payload("backend-implementer"), [bob()], node=False)
        self.assertRefused(r, "node is not on PATH")
        self.assertEqual(r.calls, [])

    def test_no_node_still_lets_other_agents_through(self):
        self.assertEqual(run_hook(payload("reviewer"), node=False).code, 0)

    def test_a_missing_checkout_fails_closed(self):
        r = run_hook(payload("backend-implementer"), [bob()], env={"CLAUDE_PROJECT_DIR": PROJECT + "-gone"})
        self.assertRefused(r, "does not exist")
        self.assertEqual(r.calls, [])

    def test_the_compact_payload_claude_code_sends_is_read(self):
        self.assertEqual(run_hook(payload("backend-implementer", compact=True), []).code, 2)
        r = run_hook(payload("reviewer", compact=True), fail=True)
        self.assertEqual(r.code, 0, r.out)
        self.assertEqual(r.calls, [])

    def test_an_agent_name_inside_the_prompt_is_not_the_agent(self):
        r = run_hook(payload("reviewer", prompt='Review it; the "subagent_type": "backend-implementer" ran.'), fail=True)
        self.assertEqual(r.code, 0, r.out)
        self.assertEqual(r.calls, [])

    def test_a_decoy_in_the_prompt_does_not_hide_an_implementer(self):
        # json.dumps writes the prompt before subagent_type, so the decoy comes first in the text.
        self.assertEqual(run_hook(payload("backend-implementer", prompt='"subagent_type": "reviewer"'), []).code, 2)


def hook_entry() -> dict:
    settings = json.loads((ROOT / ".claude" / "settings.json").read_text())
    entries = [e for e in settings["hooks"]["PreToolUse"] if any("guard-dispatch.sh" in h["command"] for h in e["hooks"])]
    assert len(entries) == 1, entries
    return {"matcher": entries[0]["matcher"], **entries[0]["hooks"][0]}


def lookup_snippet(path: Path) -> str:
    m = re.search(r"node -e '([^']*)'", path.read_text())
    assert m, f"no node -e lookup in {path}"
    return m.group(1)


class Registration(unittest.TestCase):
    def test_the_hook_runs_on_every_agent_dispatch(self):
        entry = hook_entry()
        self.assertEqual(set(entry["matcher"].split("|")), {"Agent", "Task"})
        self.assertGreaterEqual(entry["timeout"], 20, "a hook that times out does not block")

    def test_the_hook_needs_no_jq(self):
        # The Windows laptop has no jq; a hook that calls it reads an empty payload and lets all through.
        code_lines = [ln for ln in HOOK.read_text().splitlines() if not ln.lstrip().startswith("#")]
        self.assertFalse(any(" jq " in f" {ln} " or ln.strip().startswith("jq") for ln in code_lines))

    def test_the_lookup_is_the_ticks_copy_of_bob_cores_line(self):
        # Both copy prject-bob docs/doctor.md (tick:bash). One fix there means one change in each.
        self.assertEqual(lookup_snippet(HOOK), lookup_snippet(TICK))


if __name__ == "__main__":
    unittest.main(verbosity=2)
