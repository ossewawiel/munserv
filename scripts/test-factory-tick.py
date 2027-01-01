#!/usr/bin/env python3
"""Run scripts/factory-tick.sh against stub `claude`, `gh` and `notify-send` and a throwaway git repo.

Each case builds a fresh config dir, state dir and a clone of a local bare origin, puts the stubs first
on PATH and checks the exit code, the ledger and the arguments the stubs saw.
Exit 1 if any case fails.
"""
from __future__ import annotations

import datetime
import json
import os
import shutil
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import usage_gate as gate

ROOT = Path(__file__).resolve().parent.parent
TICK = ROOT / "scripts" / "factory-tick.sh"
WORKERS = 4
# The tick reads these from tick.env or the environment. A box that runs the tick exports some of them
# (BOB_GATE_LOG, for one), so the sandbox drops them all and each case sets only what it means to.
TICK_KNOBS = {line.lstrip("# ").split("=", 1)[0]
              for line in (ROOT / "infrastructure" / "systemd" / "tick.env.example").read_text().splitlines()
              if "=" in line and line.lstrip("# ").split("=", 1)[0].isidentifier()
              and line.lstrip("# ").split("=", 1)[0].isupper()}

CLAUDE_STUB = r"""#!/usr/bin/env python3
import json, os, sys
log = os.environ["STUB_LOG"]
# `claude plugin ...` is the tick's bob-core step, not a run: it is logged apart so run counts hold.
if sys.argv[1:2] == ["plugin"]:
    with open(log, "a") as f:
        f.write(json.dumps({"tool": "claude-plugin", "argv": sys.argv[1:]}) + "\n")
    if sys.argv[2:4] == ["list", "--json"]:
        print(os.environ["STUB_PLUGINS"])
        sys.exit(int(os.environ.get("STUB_PLUGINS_EXIT", "0")))
    sys.exit(0)
# The question of scripts/usage_gate.py: STUB_USAGE lists its answers in order, and the last one stays. An answer is
# [5 hours used, share of it passed, week used, share of it passed] or a string to print as it is.
if "stream-json" in sys.argv:
    import time
    asked = sum('"claude-usage"' in line for line in open(log)) if os.path.exists(log) else 0
    with open(log, "a") as f:
        f.write(json.dumps({"tool": "claude-usage", "watchdog": os.environ.get("CLAUDE_CODE_RETRY_WATCHDOG", "")}) + "\n")
    answers = json.loads(os.environ.get("STUB_USAGE", "[[4, 0.1, 21, 0.5]]"))
    answer = answers[min(asked, len(answers) - 1)]
    if isinstance(answer, str):
        print(answer)
        sys.exit(0)
    h, h_passed, w, w_passed = answer
    window = lambda used, passed, length: {"utilization": used / 100, "resetsAt": time.time() + length * (1 - passed), "status": "allowed"}
    print(json.dumps({"type": "system", "subtype": "init"}))
    print(json.dumps({"type": "rate_limit_event", "rate_limit_info": {"status": "allowed", "rateLimitType": "five_hour", "unifiedWindows": {
        "five_hour": window(h, h_passed, 5 * 3600), "seven_day": window(w, w_passed, 7 * 86400)}}}))
    sys.exit(0)
with open(log, "a") as f:
    f.write(json.dumps({"tool": "claude", "watchdog": os.environ.get("CLAUDE_CODE_RETRY_WATCHDOG", ""),
                        "watchdog_ms": [os.environ.get("CLAUDE_CODE_RETRY_WATCHDOG_" + k, "") for k in
                                        ("MAX_WAIT_MS", "MAX_USAGE_LIMIT_WAIT_MS", "USAGE_LIMIT_RECHECK_MS")], "argv": sys.argv[1:], "otel": os.environ.get("OTEL_RESOURCE_ATTRIBUTES", ""),
                        "bob_gate_log": os.environ.get("BOB_GATE_LOG", "")}) + "\n")
if "--json-schema" in sys.argv:
    print(json.dumps({"type": "result", "subtype": "success", "is_error": False, "total_cost_usd": 0.04,
                      "structured_output": {"stories": json.loads(os.environ.get("STUB_PICKS", "[]")), "reason": "stub pick"}}))
else:
    print(json.dumps({"type": "result", "subtype": "success", "is_error": False, "total_cost_usd": float(os.environ.get("STUB_STORY_COST", "1.5")),
                      "num_turns": 12, "duration_ms": 1000, "session_id": "s1",
                      "permission_denials": [{"tool_name": "Bash", "tool_use_id": "t1", "tool_input": {"command": "gh label list"}}],
                      "result": os.environ.get("STUB_RESULT", "Story done\n```bash\ngh issue create\n```\nCI: green, merged\nPlan: no step\n```")}))
"""

GH_STUB = r"""#!/usr/bin/env python3
import json, os, sys
with open(os.environ["STUB_LOG"], "a") as f:
    f.write(json.dumps({"tool": "gh", "argv": sys.argv[1:]}) + "\n")
if sys.argv[1:3] == ["issue", "list"]:
    if "priority:critical" in sys.argv and os.environ.get("STUB_MARKED_FAILS"):
        sys.exit("stub gh: HTTP 502")
    print(os.environ.get("STUB_MARKED", "") if "priority:critical" in sys.argv else "")
elif sys.argv[1:3] == ["issue", "create"]:
    print("https://github.com/o/r/issues/999")
elif sys.argv[1:3] == ["pr", "list"]:
    print(os.environ.get("STUB_OPEN_SYNC_PRS", "0"))
"""


# bob-core's own bob-doctor (prject-bob docs/doctor.md), faked: the tick runs it with node from the install
# path in the plugin list. STUB_DOCTOR_EXIT and STUB_DOCTOR_OUT pick its verdict; it records its cwd.
DOCTOR_STUB = r"""const fs = require('fs');
fs.appendFileSync(process.env.STUB_LOG, JSON.stringify({ tool: 'bob-doctor', argv: process.argv.slice(2), cwd: process.cwd() }) + '\n');
const code = Number(process.env.STUB_DOCTOR_EXIT || 0);
const out = process.env.STUB_DOCTOR_OUT || 'bob-doctor: ok — bob-core 0.6.0 (user), floor 0.6.0, node v24.0.0, 3 mapped agents';
(code === 0 ? process.stdout : process.stderr).write(out + '\n');
process.exit(code);
"""


def write_exe(path: Path, text: str) -> None:
    path.write_text(text)
    path.chmod(0o755)


def git(*args: str, cwd: Path) -> None:
    subprocess.run(["git", *args], cwd=cwd, check=True, capture_output=True)


class Sandbox:
    def __init__(self, tmp: Path, ledger: list[dict | str], branch: str):
        self.tmp = tmp
        self.config = tmp / "config"
        self.state = tmp / "state"
        self.repo = tmp / "repo"
        self.log = tmp / "stub.log"
        bin_dir = tmp / "bin"
        for d in (self.config, self.state, bin_dir):
            d.mkdir()
        write_exe(bin_dir / "claude", CLAUDE_STUB)
        write_exe(bin_dir / "gh", GH_STUB)
        write_exe(bin_dir / "notify-send", "#!/bin/sh\nexit 0\n")
        # The tick runs real node (the bob-core lookup and bob-doctor); path_without() takes it away.
        # A fake bob-core install: bin/bob-doctor is DOCTOR_STUB.
        self.bob_install = tmp / "bob-core-install"
        (self.bob_install / "bin").mkdir(parents=True)
        (self.bob_install / "bin" / "bob-doctor").write_text(DOCTOR_STUB)
        origin = tmp / "origin.git"
        git("init", "-q", "--bare", "-b", "master", str(origin), cwd=tmp)
        git("clone", "-q", str(origin), str(self.repo), cwd=tmp)
        (self.repo / ".claude" / "agents").mkdir(parents=True)
        (self.repo / ".claude" / "agents" / "clerk.md").write_text((ROOT / ".claude" / "agents" / "clerk.md").read_text())
        git("add", ".", cwd=self.repo)
        git("-c", "user.email=t@t", "-c", "user.name=t", "commit", "-q", "-m", "init", cwd=self.repo)
        git("push", "-q", "origin", "master", cwd=self.repo)
        if branch != "master":
            git("switch", "-q", "-c", branch, cwd=self.repo)
        # RETRO_WEEKDAY is empty so a Monday CI run never starts the retro; the retro cases set it.
        base = ["TICK_FIRST_HOUR=0", "TICK_LAST_HOUR=23", f"REPO_DIR={self.repo}", "DAILY_BUDGET_USD=10", "RUN_BUDGET_USD=5",
                "STORIES_PER_TICK=2", "RETRO_WEEKDAY="]
        (self.config / "tick.env").write_text("\n".join(base) + "\n")
        if ledger:
            (self.state / "ticks.jsonl").write_text("".join((r if isinstance(r, str) else json.dumps(r)) + "\n" for r in ledger))
        inherited = {k: v for k, v in os.environ.items() if k not in TICK_KNOBS}
        self.env = {**inherited, "PATH": f"{bin_dir}:{os.environ['PATH']}", "STUB_LOG": str(self.log),
                    "STUB_PLUGINS": json.dumps([{"id": "bob-core@prject-bob", "version": "0.6.0", "scope": "user",
                                                 "enabled": True, "installPath": str(self.bob_install)}]),
                    "MUNSERV_FACTORY_CONFIG": str(self.config), "MUNSERV_FACTORY_STATE": str(self.state),
                    "CLAUDE_CONFIG_DIR": str(tmp / "claude")}

    def set_env(self, line: str) -> None:
        """Append a tick.env line; it wins over the base lines and over the process environment."""
        with (self.config / "tick.env").open("a") as f:
            f.write(line + "\n")

    def run(self, *args: str, **env: str) -> subprocess.CompletedProcess:
        return subprocess.run([str(TICK), *args], env={**self.env, **env}, capture_output=True, text=True, timeout=60)

    def calls(self, tool: str) -> list[dict]:
        if not self.log.exists():
            return []
        return [c for c in map(json.loads, self.log.read_text().splitlines()) if c["tool"] == tool]

    def ledger(self) -> list[dict]:
        """The lines this tick wrote (seeded lines carry no tick id)."""
        path = self.state / "ticks.jsonl"
        if not path.exists():
            return []
        rows = []
        for line in path.read_text().splitlines():
            try:
                row = json.loads(line)
            except json.JSONDecodeError:
                continue
            if isinstance(row, dict) and "tick" in row:
                rows.append(row)
        return rows


def arg_after(argv: list[str], flag: str) -> str:
    return argv[argv.index(flag) + 1]


TODAY = datetime.date.today().isoformat()


def case_pause(sb: Sandbox) -> list[str]:
    (sb.config / "pause").touch()
    r = sb.run(STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}",
        sb.calls("claude") and "claude was called while paused",
        sb.ledger() and "ledger written while paused",
    ] if isinstance(e, str)]


def case_budget_reached(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]")
    last = sb.ledger()[-1]
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}",
        sb.calls("claude") and "claude was called with the budget spent",
        last.get("reason") != "daily budget reached" and f"last ledger line {last}",
    ] if isinstance(e, str)]


def case_dispatch(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12, 14]", STUB_STORY_COST="3.21")
    calls = sb.calls("claude")
    errors = [f"exit {r.returncode}: {r.stderr}"] if r.returncode else []
    if len(calls) != 2:
        return errors + [f"{len(calls)} claude calls, want 2 (select + the first story; the budget is then spent)"]
    select, story = calls[0]["argv"], calls[1]["argv"]
    errors += [e for e in [
        arg_after(select, "--model") != "haiku" and "select not on haiku",
        "You do the factory's bookkeeping" not in arg_after(select, "--append-system-prompt") and "select without the clerk prompt",
        story[:2] != ["-p", "/factory story 12"] and f"story argv {story[:2]}",
        arg_after(story, "--model") != "sonnet" and "story not on sonnet",
        arg_after(story, "--max-turns") != "150" and "max turns not 150",
        arg_after(story, "--output-format") != "json" and "output not json",
        arg_after(story, "--max-budget-usd") != "3.21" and f"run budget {arg_after(story, '--max-budget-usd')}, want 3.21 (10 - 6.75 - 0.04)",
        calls[1]["otel"] != "story.id=12" and f"otel {calls[1]['otel']}",
        any("bypassPermissions" in a or "dangerously" in a for c in calls for a in c["argv"]) and "bypass flag used",
    ] if isinstance(e, str)]
    kinds = [(x["kind"], x.get("story")) for x in sb.ledger()]
    if kinds != [("bob", None), ("select", None), ("story", 12), ("skip", 14)]:
        errors.append(f"ledger {kinds}: the second story should be skipped once 6.75 + 0.04 + 3.21 reaches 10")
    story_row = next((x for x in sb.ledger() if x["kind"] == "story"), {})
    if story_row.get("summary") != "CI: green, merged / Plan: no step":
        errors.append(f"summary {story_row.get('summary')!r}, want the CI and Plan lines")
    if story_row.get("permission_denials") != ["Bash: gh label list"]:
        errors.append(f"permission_denials {story_row.get('permission_denials')}")
    if not (sb.state / "runs" / f"{story_row.get('tick')}-12.json").exists():
        errors.append("raw result not kept under runs/")
    comments = [c["argv"] for c in sb.calls("gh") if c["argv"][:2] == ["issue", "comment"]]
    if not comments:
        errors.append("no Factory log comment")
    elif "gh issue create" not in arg_after(comments[0], "--body") or "gh label list" not in arg_after(comments[0], "--body"):
        errors.append("Factory log comment lacks the run's report or its denials")
    return errors


def case_nothing_ready(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}",
        len(sb.calls("claude")) != 1 and "story run without a pick",
        [x["kind"] for x in sb.ledger()] != ["bob", "select"] and f"ledger {sb.ledger()}",
    ] if isinstance(e, str)]


def case_marked_piece_is_named(sb: Sandbox) -> list[str]:
    """An issue older than the 30 newest is not in a plain `gh issue list`, so the tick names it to the clerk."""
    r = sb.run("--dry-run", STUB_PICKS="[480]", STUB_MARKED="#480")
    prompt = arg_after(sb.calls("claude")[0]["argv"], "-p")
    asked = [c["argv"] for c in sb.calls("gh") if "priority:critical" in c["argv"]]
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}",
        "priority:critical and status:ready now: #480." not in prompt and "the marked piece is not named to the clerk",
        "--limit 300" not in prompt and "the clerk is not told to list past the 30 newest",
        (len(asked) != 1 or arg_after(asked[0], "--limit") != "300" or "status:ready" not in asked[0]) and f"asked {asked}",
    ] if isinstance(e, str)]


def case_no_marked_piece(sb: Sandbox) -> list[str]:
    sb.run("--dry-run", STUB_PICKS="[]")
    prompt = arg_after(sb.calls("claude")[0]["argv"], "-p")
    return [] if "priority:critical and status:ready now: none." in prompt else ["an empty list is not said as none"]


def case_marked_piece_unreadable(sb: Sandbox) -> list[str]:
    """A lookup that fails is not an empty list: said as none, the tick would build another piece in silence."""
    r = sb.run(STUB_PICKS="[577]", STUB_MARKED_FAILS="1")
    last = (sb.ledger() or [{}])[-1]
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        (last.get("kind") != "stop" or "priority:critical" not in last.get("reason", "")) and f"last ledger line {last}, want a stop",
        len(sb.calls("claude")) != 0 and "the clerk was asked without the list",
    ] if isinstance(e, str)]


def case_dry_run(sb: Sandbox) -> list[str]:
    r = sb.run("--dry-run", STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}",
        len(sb.calls("claude")) != 1 and "dry run dispatched a story",
    ] if isinstance(e, str)]


def case_fetch_fails(sb: Sandbox) -> list[str]:
    git("remote", "set-url", "origin", str(sb.tmp / "missing.git"), cwd=sb.repo)
    r = sb.run(STUB_PICKS="[12]", FETCH_WAIT_SECONDS="0", FETCH_ATTEMPTS="3")
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "claude was called without a fetch",
        last.get("reason") != "git fetch failed after 3 attempts" and f"last ledger line {last}",
    ] if isinstance(e, str)]


def case_not_on_master(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "claude was called off master",
        sb.ledger()[-1]["kind"] != "stop" and "no stop line",
    ] if isinstance(e, str)]


def install_inbox_stub(sb: Sandbox, exit_code: int = 0) -> Path:
    """A `scripts.console` package whose `inbox --publish` records its argv; the real one needs GitHub."""
    package = sb.repo / "scripts" / "console"
    package.mkdir(parents=True)
    (sb.repo / "scripts" / "__init__.py").write_text("")
    (package / "__init__.py").write_text("")
    (package / "inbox.py").write_text("")
    marker = sb.tmp / "inbox.argv"
    (package / "__main__.py").write_text(
        f"import sys\nopen({str(marker)!r}, 'a').write(' '.join(sys.argv[1:]) + '\\n')\nprint('stub inbox')\nsys.exit({exit_code})\n")
    return marker


def case_inbox_on_skip(sb: Sandbox) -> list[str]:
    marker = install_inbox_stub(sb)
    r = sb.run(STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}",
        not marker.exists() and "inbox was not published on a skipped tick",
        marker.exists() and "inbox --publish" not in marker.read_text() and f"inbox argv {marker.read_text()!r}",
    ] if isinstance(e, str)]


def case_inbox_on_stop(sb: Sandbox) -> list[str]:
    marker = install_inbox_stub(sb)
    r = sb.run(STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        not marker.exists() and "inbox was not published on a stopped tick",
    ] if isinstance(e, str)]


def case_inbox_failure_keeps_exit_code(sb: Sandbox) -> list[str]:
    install_inbox_stub(sb, exit_code=1)
    r = sb.run(STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}, want 0",
        "inbox update failed" not in r.stderr and "failure not reported on stderr",
    ] if isinstance(e, str)]


def case_inbox_off(sb: Sandbox) -> list[str]:
    marker = install_inbox_stub(sb)
    sb.run(STUB_PICKS="[12]", INBOX_UPDATE="0")
    return [e for e in [marker.exists() and "inbox published although INBOX_UPDATE=0"] if isinstance(e, str)]


WEEKDAY = str(datetime.date.today().isoweekday())
OTHER_WEEKDAY = str(datetime.date.today().isoweekday() % 7 + 1)


def case_retro_runs_once_on_its_day(sb: Sandbox) -> list[str]:
    sb.set_env(f"RETRO_WEEKDAY={WEEKDAY}")
    first = sb.run(STUB_PICKS="[]", STUB_STORY_COST="1.25")
    second = sb.run(STUB_PICKS="[]")
    calls = [c["argv"] for c in sb.calls("claude")]
    retros = [a for a in calls if a[:2] == ["-p", "/factory-retro"]]
    errors = [f"exit {r.returncode}: {r.stderr}" for r in (first, second) if r.returncode]
    if len(retros) != 1:
        return errors + [f"{len(retros)} retro runs over two ticks, want 1"]
    retro = retros[0]
    errors += [e for e in [
        calls[0][:2] != ["-p", "/factory-retro"] and "retro did not run before the clerk",
        arg_after(retro, "--model") != "opus" and "retro not on opus",
        arg_after(retro, "--max-budget-usd") != "5" and f"retro budget {arg_after(retro, '--max-budget-usd')}, want 5",
        arg_after(retro, "--permission-mode") != "acceptEdits" and "retro not in acceptEdits",
        sb.calls("claude")[0]["otel"] != "story.id=retro" and "retro not tagged for the cost meter",
        sb.calls("claude")[0]["watchdog"] != "1" and "the retro does not wait at a limit",
    ] if isinstance(e, str)]
    kinds = [x["kind"] for x in sb.ledger()]
    if kinds != ["bob", "retro", "select", "bob", "select"]:
        errors.append(f"ledger kinds {kinds}, want bob and retro, then bob and one select per tick")
    retro_row = next((x for x in sb.ledger() if x["kind"] == "retro"), {})
    if retro_row.get("total_cost_usd") != 1.25 or retro_row.get("summary") != "CI: green, merged":
        errors.append(f"retro ledger row {retro_row}")
    return errors


def case_retro_skips_other_days(sb: Sandbox) -> list[str]:
    sb.set_env(f"RETRO_WEEKDAY={OTHER_WEEKDAY}")
    sb.run(STUB_PICKS="[]")
    return ["retro ran on the wrong day"] if any("/factory-retro" in c["argv"] for c in sb.calls("claude")) else []


def case_retro_skips_after_a_manual_run(sb: Sandbox) -> list[str]:
    sb.set_env(f"RETRO_WEEKDAY={WEEKDAY}")
    (sb.repo / "specs" / "metrics").mkdir(parents=True)
    (sb.repo / "specs" / "metrics" / "last-retro").write_text(TODAY + "\n")
    sb.run(STUB_PICKS="[]")
    return ["retro ran although last-retro is today"] if any("/factory-retro" in c["argv"] for c in sb.calls("claude")) else []


def case_retro_not_in_dry_run(sb: Sandbox) -> list[str]:
    sb.set_env(f"RETRO_WEEKDAY={WEEKDAY}")
    r = sb.run("--dry-run", STUB_PICKS="[]")
    return [e for e in [
        any("/factory-retro" in c["argv"] for c in sb.calls("claude")) and "dry run ran the retro",
        "retro is due" not in r.stdout and "dry run does not say the retro is due",
    ] if isinstance(e, str)]


def comments(sb: Sandbox) -> list[str]:
    return [arg_after(c["argv"], "--body") for c in sb.calls("gh") if c["argv"][:2] == ["issue", "comment"]]


def case_usage_has_room(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]")
    runs = sb.calls("claude")
    story_row = next((x for x in sb.ledger() if x["kind"] == "story"), {})
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        len(runs) != 2 and f"{len(runs)} runs, want the clerk and one story",
        len(sb.calls("claude-usage")) != 2 and f"usage asked {len(sb.calls('claude-usage'))} times, want before the clerk and before the story",
        any(c["watchdog"] for c in sb.calls("claude-usage")) and "the usage question waits at the limit",
        [c["watchdog"] for c in runs] != ["", "1"] and f"watchdog {[c['watchdog'] for c in runs]}, want it on the story only",
        runs[-1]["watchdog_ms"] != ["10800000", "10800000", "600000"]
        and f"a run waits {runs[-1]['watchdog_ms']} ms at the limit, want 3 hours, 3 hours and a look every 10 minutes",
        story_row.get("usage_before") != {"five_hour": 4, "seven_day": 21} and f"usage in the ledger {story_row.get('usage_before')}",
    ] if isinstance(e, str)]


def case_usage_week_too_fast(sb: Sandbox) -> list[str]:
    first = sb.run(STUB_PICKS="[12]", STUB_USAGE="[[4, 0.1, 70, 0.5]]")
    second = sb.run(STUB_PICKS="[12]", STUB_USAGE="[[4, 0.1, 70, 0.5]]")
    rows = [x for x in sb.ledger() if x["kind"] != "bob"]
    return [e for e in [
        (first.returncode, second.returncode) != (0, 0) and f"exits {first.returncode} {second.returncode}: {first.stderr}",
        sb.calls("claude") and "a run started with the week ahead of its line",
        [x["kind"] for x in rows] != ["throttle", "throttle"] and f"ledger {rows}",
        "week 70% used, 55% is on pace, room again" not in first.stdout and f"the reason is not printed: {first.stdout}",
        len(comments(sb)) != 1 and f"{len(comments(sb))} comments over two ticks, want one a day",
    ] if isinstance(e, str)]


def case_usage_dry_run(sb: Sandbox) -> list[str]:
    r = sb.run("--dry-run", STUB_PICKS="[12]", STUB_USAGE="[[90, 0.5, 21, 0.5]]", USAGE_MAX_WAIT_MINUTES="600")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}",
        "no room in the plan" not in r.stdout and "the dry run does not say it",
        (comments(sb) or any(x["kind"] == "throttle" for x in sb.ledger())) and "the dry run left a trace",
    ] if isinstance(e, str)]


def stub_sleep(sb: Sandbox, then: str = "") -> None:
    """The waits of these cases are half an hour; the stub notes them and returns."""
    write_exe(sb.tmp / "bin" / "sleep", f'#!/bin/sh\necho "$1" >>"$STUB_LOG.sleep"\n{then}\n')


def sleeps(sb: Sandbox) -> list[int]:
    log = Path(str(sb.log) + ".sleep")
    return [int(x) for x in log.read_text().split()] if log.exists() else []


def case_usage_waits_then_goes_on(sb: Sandbox) -> list[str]:
    stub_sleep(sb)
    r = sb.run(STUB_PICKS="[12]", STUB_USAGE="[[68, 0.5, 21, 0.5], [68, 0.61, 21, 0.5]]")
    slept = sleeps(sb)
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        (len(slept) != 1 or not 1800 < slept[0] < 1920) and f"slept {slept}, want once, for 31 minutes",
        len(sb.calls("claude")) != 2 and "the tick did not go on after the wait",
    ] if isinstance(e, str)]


def case_usage_full_before_the_second_story(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12, 14]", STUB_USAGE="[[4, 0.1, 21, 0.5], [4, 0.1, 21, 0.5], [95, 0.1, 21, 0.5]]")
    kinds = [(x["kind"], x.get("story")) for x in sb.ledger()]
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        kinds != [("bob", None), ("select", None), ("story", 12), ("throttle", 14)] and f"ledger {kinds}",
        not any("#14 not dispatched, no room in the Claude plan" in c for c in comments(sb)) and "the log does not name the story left out",
    ] if isinstance(e, str)]


def case_usage_waits_add_up(sb: Sandbox) -> list[str]:
    stub_sleep(sb)
    r = sb.run(STUB_PICKS="[12]", STUB_USAGE="[[68, 0.5, 21, 0.5]]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        len(sleeps(sb)) != 1 and f"slept {sleeps(sb)}: a second wait of 31 minutes passes the 45 of one tick",
        sb.calls("claude") and "a run started without room",
    ] if isinstance(e, str)]


def case_usage_pause_during_the_wait(sb: Sandbox) -> list[str]:
    stub_sleep(sb, f'touch "{sb.config / "pause"}"')
    r = sb.run(STUB_PICKS="[12]", STUB_USAGE="[[68, 0.5, 21, 0.5], [68, 0.61, 21, 0.5]]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        sb.calls("claude") and "a run started although the owner paused",
        "paused" not in str(sb.ledger()[-1].get("reason")) and f"last ledger line {sb.ledger()[-1]}",
    ] if isinstance(e, str)]


def case_usage_full_after_the_retro(sb: Sandbox) -> list[str]:
    sb.set_env(f"RETRO_WEEKDAY={WEEKDAY}")
    sb.run(STUB_PICKS="[12]", STUB_USAGE="[[4, 0.1, 21, 0.5], [95, 0.1, 21, 0.5]]")
    kinds = [x["kind"] for x in sb.ledger()]
    return [] if kinds == ["bob", "retro", "throttle"] else [f"ledger {kinds}, want no clerk after a retro that filled the plan"]


def usage_event(windows: dict) -> str:
    return json.dumps({"type": "rate_limit_event", "rate_limit_info": {"status": "allowed", "unifiedWindows": windows}})


def case_usage_needs_both_windows(sb: Sandbox) -> list[str]:
    soon = datetime.datetime.now().timestamp() + 3600
    good, full = {"utilization": 0.04, "resetsAt": soon, "status": "allowed"}, {"utilization": 0.99, "resetsAt": soon, "status": "allowed"}
    broken = {
        "no week": {"five_hour": good},
        "no 5 hours": {"seven_day": good},
        "a week without a number": {"five_hour": good, "seven_day": {"resetsAt": soon}},
        "an empty week": {"five_hour": good, "seven_day": None},
        "a reset that is text": {"five_hour": good, "seven_day": {**good, "resetsAt": "soon"}},
    }
    errors = []
    for name, windows in broken.items():
        r = sb.run(STUB_PICKS="[12]", STUB_USAGE=json.dumps([usage_event(windows)]), USAGE_RETRY_SECONDS="0")
        if r.returncode != 1 or "did not report the plan's usage for the" not in r.stderr:
            errors.append(f"{name}: exit {r.returncode}, {r.stderr!r}")
    alone = sb.run(STUB_PICKS="[12]", STUB_USAGE=json.dumps([usage_event({"five_hour": full})]))
    if alone.returncode != 0 or sb.ledger()[-1]["kind"] != "throttle":
        errors.append(f"5 hours without room and no week: exit {alone.returncode}, {sb.ledger()[-1]}")
    return errors + (["a run started without both windows"] if sb.calls("claude") else [])


def case_usage_says_why(sb: Sandbox) -> list[str]:
    said = json.dumps({"type": "result", "subtype": "success", "is_error": True, "result": "OAuth session expired"})
    r = sb.run(STUB_PICKS="[12]", STUB_USAGE=json.dumps([said]), USAGE_RETRY_SECONDS="0")
    return [] if r.returncode == 1 and "Claude said: OAuth session expired" in r.stderr else [f"exit {r.returncode}: {r.stderr}"]


def case_usage_question_never_waits(sb: Sandbox) -> list[str]:
    sb.run("--dry-run", STUB_PICKS="[]", CLAUDE_CODE_RETRY_WATCHDOG="1")
    asked = [c["watchdog"] for c in sb.calls("claude-usage")]
    return [] if asked == [""] else [f"the usage question ran with the watchdog {asked}"]


def case_usage_wrong_minutes(sb: Sandbox) -> list[str]:
    stub_sleep(sb)
    errors = []
    for name, value in [("USAGE_MAX_WAIT_MINUTES", "45m"), ("USAGE_MAX_WAIT_MINUTES", "1.5"), ("USAGE_MAX_WAIT_MINUTES", "08"),
                        ("USAGE_RUN_WAIT_MINUTES", "3h"), ("USAGE_RUN_WAIT_MINUTES", "0")]:
        r = sb.run(STUB_PICKS="[12]", STUB_USAGE="[[68, 0.5, 21, 0.5]]", **{name: value})
        if r.returncode != 1 or f"{name}={value} in tick.env is not a whole number" not in r.stderr:
            errors.append(f"{name}={value}: exit {r.returncode}, {r.stderr!r}")
    return errors + (["slept or ran with a wrong setting"] if sleeps(sb) or sb.calls("claude") else [])


def case_usage_unreadable(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]", STUB_USAGE='["no usage here"]', USAGE_RETRY_SECONDS="0")
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "a run started without knowing the usage",
        len(sb.calls("claude-usage")) != 2 and "the question was not asked again",
        "did not report the plan's usage" not in str(sb.ledger()[-1].get("reason")) and f"last ledger line {sb.ledger()[-1]}",
    ] if isinstance(e, str)]


def case_usage_off(sb: Sandbox) -> list[str]:
    sb.set_env("USAGE_CHECK=0")
    r = sb.run(STUB_PICKS="[12]", STUB_USAGE='["no usage here"]')
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        sb.calls("claude-usage") and "usage asked although USAGE_CHECK=0",
        len(sb.calls("claude")) != 2 and "the story did not run",
    ] if isinstance(e, str)]


def case_usage_judge(_: Sandbox) -> list[str]:
    lines = {"five_hour": gate.Line("5 hours", 5 * 3600, 50, 80), "seven_day": gate.Line("week", 7 * 86400, 20, 90)}
    now = 1_800_000_000.0

    def room(key: str, used: float, passed: float) -> tuple[bool, int]:
        length = next(line.seconds for prefix, line in lines.items() if key.startswith(prefix))
        answer = gate.judge({key: gate.Window(used, now + length * (1 - passed))}, lines, now)
        return answer["room"], answer["wait_seconds"]

    rejected = json.dumps({"type": "rate_limit_event", "rate_limit_info": {
        "status": "rejected", "rateLimitType": "seven_day_sonnet", "resetsAt": now + 3600}})
    unified = usage_event({"five_hour": {"utilization": 0.4, "resetsAt": now + 60, "status": "rejected"}})
    wants = [
        ("a window that is refused counts as full", gate.windows_from(unified), {"five_hour": gate.Window(100, now + 60)}),
        ("on the line of the 5 hours", room("five_hour", 65, 0.5), (True, 0)),
        ("above it: room when the line catches up", room("five_hour", 68, 0.5), (False, 30 * 60 + 60)),
        ("above the last line: room at the reset", room("five_hour", 85, 0.8), (False, 3600 + 60)),
        ("the first day of the week", room("seven_day", 19, 0), (True, 0)),
        ("above the week's line by 1%: a tenth of a day", room("seven_day", 56, 0.5), (False, 8640 + 60)),
        ("a window that was reset", room("five_hour", 99, 1), (True, 0)),
        ("a limit of one model that is hit", gate.windows_from(rejected), {"seven_day_sonnet": gate.Window(100, now + 3600)}),
        ("a limit of one model counts", room("seven_day_sonnet", 100, 0.5)[0], False),
        ("no event", gate.windows_from('{"type": "result"}\nnot json\n[]'), {}),
    ]
    return [f"{name}: {got}, want {want}" for name, got, want in wants if got != want]


def case_usage_wrong_setting(sb: Sandbox) -> list[str]:
    errors = []
    for name, value, reason in [("USAGE_5H_START", "90", "must start below where they stop"), ("USAGE_WEEK_STOP", "900", "is not between 0 and 100"),
                                ("USAGE_WEEK_START", "-1", "is not between 0 and 100"), ("USAGE_5H_STOP", "80%", "is not a number")]:
        r = sb.run(STUB_PICKS="[12]", USAGE_RETRY_SECONDS="0", **{name: value})
        if r.returncode != 1 or reason not in r.stderr:
            errors.append(f"{name}={value}: exit {r.returncode}, {r.stderr!r}")
    return errors + (["a run started with a wrong setting"] if sb.calls("claude") else [])


RENDER_STUB = r"""#!/usr/bin/env python3
import os, pathlib, sys
if "--check" in sys.argv:
    sys.exit(int(os.environ.get("STUB_DRIFT", "0")))
row = pathlib.Path("specs/requirements/web.md")
row.parent.mkdir(parents=True, exist_ok=True)
row.write_text("rendered\\n")
"""
GIT_IDENTITY = {"GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@t", "GIT_COMMITTER_NAME": "t", "GIT_COMMITTER_EMAIL": "t@t"}


def install_render_stub(sb: Sandbox) -> None:
    """Commit a stub render-requirements.py to origin/master; the sync's worktree runs that copy."""
    (sb.repo / "scripts").mkdir(exist_ok=True)
    write_exe(sb.repo / "scripts" / "render-requirements.py", RENDER_STUB)
    git("add", ".", cwd=sb.repo)
    git("-c", "user.email=t@t", "-c", "user.name=t", "commit", "-q", "-m", "render stub", cwd=sb.repo)
    git("push", "-q", "origin", "master", cwd=sb.repo)


def sync_branches(sb: Sandbox) -> list[str]:
    out = subprocess.run(["git", "ls-remote", "--heads", "origin", "chore/sync-requirements-*"], cwd=sb.repo,
                         capture_output=True, text=True, check=True).stdout
    return out.split()[1::2]


def case_sync_pushes_a_branch_on_drift(sb: Sandbox) -> list[str]:
    install_render_stub(sb)
    r = sb.run(STUB_PICKS="[]", STUB_DRIFT="1", **GIT_IDENTITY)
    local = subprocess.run(["git", "branch", "--list", "chore/sync-requirements-*"], cwd=sb.repo, capture_output=True, text=True).stdout
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        len(sync_branches(sb)) != 1 and f"branches on origin {sync_branches(sb)}, want 1",
        bool(local.strip()) and f"local branch left behind: {local}",
        any("requirements-" in p.name for p in (sb.repo / ".claude" / "worktrees").glob("*")) and "worktree left behind",
        [x["kind"] for x in sb.ledger()] != ["bob", "requirements_sync", "select"] and f"ledger {[x['kind'] for x in sb.ledger()]}",
    ] if isinstance(e, str)]


def case_sync_quiet_without_drift(sb: Sandbox) -> list[str]:
    install_render_stub(sb)
    sb.run(STUB_PICKS="[]", STUB_DRIFT="0", **GIT_IDENTITY)
    return [f"pushed {sync_branches(sb)} with no drift"] if sync_branches(sb) else []


def case_sync_waits_for_an_open_pr(sb: Sandbox) -> list[str]:
    install_render_stub(sb)
    sb.run(STUB_PICKS="[]", STUB_DRIFT="1", STUB_OPEN_SYNC_PRS="1", **GIT_IDENTITY)
    return [f"pushed {sync_branches(sb)} while a sync PR is open"] if sync_branches(sb) else []


def case_sync_failure_keeps_the_tick_going(sb: Sandbox) -> list[str]:
    install_render_stub(sb)
    git("remote", "set-url", "--push", "origin", str(sb.tmp / "missing.git"), cwd=sb.repo)
    r = sb.run(STUB_PICKS="[]", STUB_DRIFT="1", **GIT_IDENTITY)
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        "requirements sync failed" not in r.stderr and "failure not reported",
        [x["kind"] for x in sb.ledger()] != ["bob", "select"] and f"ledger {[x['kind'] for x in sb.ledger()]}",
    ] if isinstance(e, str)]


def case_sync_skipped_in_dry_run(sb: Sandbox) -> list[str]:
    install_render_stub(sb)
    sb.run("--dry-run", STUB_PICKS="[]", STUB_DRIFT="1", **GIT_IDENTITY)
    return [f"dry run pushed {sync_branches(sb)}"] if sync_branches(sb) else []


def denied_row(tool_use_id: str) -> dict:
    return {"toolDenialKind": "permission-rule", "message": {"content": [
        {"type": "tool_result", "tool_use_id": tool_use_id, "is_error": True, "content": "Permission to use it has been denied."}]}}


def write_transcript(sb: Sandbox, name: str, rows: list[dict | str]) -> None:
    folder = sb.tmp / "claude" / "projects" / "-any-project" / "s1" / "subagents"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / name).write_text("".join((r if isinstance(r, str) else json.dumps(r)) + "\n" for r in rows))


def case_subagent_denials(sb: Sandbox) -> list[str]:
    uses = [("t1", "Bash", {"command": "gh label list"}), ("t2", "Bash", {"command": "python3 -c 1"}),
            ("t3", "Bash", {"command": "false"})]
    write_transcript(sb, "agent-a.jsonl", [
        "not json",
        {"message": {"content": "a plain prompt"}},
        {"message": {"content": [{"type": "tool_use", "id": i, "name": n, "input": v} for i, n, v in uses]}},
        denied_row("t1"),  # a foreground denial is in the top-level list as well
        denied_row("t2"),
        {"message": {"content": [{"type": "tool_result", "tool_use_id": "t3", "is_error": True, "content": "Exit code 1"}]}},
        {"hash": "x", "message": {"content": [{"type": "tool_result", "tool_use_id": "t3", "is_error": True, "content": "replay"}]}},
    ])
    write_transcript(sb, "agent-b.jsonl", [
        {"message": {"content": [{"type": "tool_use", "id": "t4", "name": "Bash", "input": {"command": "git rm a"}}]}},
        denied_row("t4"),
    ])
    r = sb.run(STUB_PICKS="[12]")
    errors = [f"exit {r.returncode}: {r.stderr}"] if r.returncode else []
    row = next((x for x in sb.ledger() if x["kind"] == "story"), {})
    want = ["Bash: gh label list", "Bash: python3 -c 1", "Bash: git rm a"]
    if sorted(row.get("permission_denials") or []) != sorted(want):
        errors.append(f"permission_denials {row.get('permission_denials')}, want {want}")
    comments = [c["argv"] for c in sb.calls("gh") if c["argv"][:2] == ["issue", "comment"]]
    if not comments or "git rm a" not in arg_after(comments[0], "--body"):
        errors.append("Factory log comment lacks the subagent's denial")
    return errors


BOB_UPDATE_CALLS = [["plugin", "marketplace", "update", "prject-bob"], ["plugin", "update", "bob-core@prject-bob", "--scope", "user"]]


def case_bob_core_updated_and_recorded(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]")
    plugin = [c["argv"] for c in sb.calls("claude-plugin")]
    kinds = [x["kind"] for x in sb.ledger()]
    bob = next((x for x in sb.ledger() if x["kind"] == "bob"), {})
    story = next((c for c in sb.calls("claude") if c["argv"][:2] == ["-p", "/factory story 12"]), None)
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        plugin[:2] != BOB_UPDATE_CALLS and f"plugin calls {plugin}, want the update first",
        not sb.calls("bob-doctor") and "bob-doctor did not run",
        (bob.get("plugin"), bob.get("version")) != ("bob-core@prject-bob", "0.6.0") and f"bob ledger line {bob}",
        "bob" in kinds and "select" in kinds and kinds.index("bob") > kinds.index("select") and f"bob recorded after the clerk: {kinds}",
        story is None and "no story run",
        story is not None and story["bob_gate_log"] != str(sb.state / "bob-gate.jsonl") and f"BOB_GATE_LOG {story and story['bob_gate_log']!r}",
    ] if isinstance(e, str)]


def case_bob_doctor_runs_in_the_checkout(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[]")
    doctor = sb.calls("bob-doctor")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        len(doctor) != 1 and f"bob-doctor ran {len(doctor)} times, want once",
        doctor and Path(doctor[0]["cwd"]).resolve() != sb.repo.resolve() and f"bob-doctor ran in {doctor[0]['cwd']}",
    ] if isinstance(e, str)]


def case_bob_doctor_problem_stops_the_tick(sb: Sandbox) -> list[str]:
    line = ("bob-doctor: bob-core 0.5.0 is below this repo's floor 0.6.0 (requires.bob-core in .bob/factory.json). "
            "Fix: claude plugin update bob-core@prject-bob, then start a new session")
    r = sb.run(STUB_PICKS="[12]", STUB_DOCTOR_EXIT="1", STUB_DOCTOR_OUT=line)
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "a run started although bob-doctor found a problem",
        line not in last.get("reason", "") and f"last ledger line {last}, want doctor's line as the reason",
    ] if isinstance(e, str)]


def case_bob_core_missing_stops_the_tick(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]", STUB_PLUGINS="[]")
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "a run started without bob-core installed",
        sb.calls("bob-doctor") and "bob-doctor ran although bob-core is not listed",
        "bob-core@prject-bob is not in claude plugin list --json" not in last.get("reason", "") and f"last ledger line {last}",
    ] if isinstance(e, str)]


def case_bob_core_without_doctor_stops_the_tick(sb: Sandbox) -> list[str]:
    old = sb.tmp / "bob-core-0.4.0"
    old.mkdir()
    plugins = json.dumps([{"id": "bob-core@prject-bob", "version": "0.4.0", "scope": "user", "enabled": True, "installPath": str(old)}])
    r = sb.run(STUB_PICKS="[12]", STUB_PLUGINS=plugins)
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "a run started on a bob-core with no bob-doctor",
        "bob-core 0.4.0 has no bob-doctor" not in last.get("reason", "") and f"last ledger line {last}",
    ] if isinstance(e, str)]


def case_another_projects_install_listed_first(sb: Sandbox) -> list[str]:
    # Another project's old copy comes first in the list; it does not count for this checkout, so the
    # tick takes the user-scope copy and runs its doctor instead of stopping on "has no bob-doctor".
    other = sb.tmp / "other-project-bob-core-0.4.0"
    other.mkdir()
    plugins = json.dumps([
        {"id": "bob-core@prject-bob", "version": "0.4.0", "scope": "project", "projectPath": str(sb.tmp / "other-project"),
         "enabled": True, "installPath": str(other)},
        {"id": "bob-core@prject-bob", "version": "0.6.0", "scope": "user", "enabled": True, "installPath": str(sb.bob_install)},
    ])
    r = sb.run(STUB_PICKS="[]", STUB_PLUGINS=plugins)
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        len(sb.calls("bob-doctor")) != 1 and f"bob-doctor ran {len(sb.calls('bob-doctor'))} times, want once (the user-scope copy)",
        not any(x["kind"] == "select" for x in sb.ledger()) and f"the clerk did not run: {sb.ledger()}",
    ] if isinstance(e, str)]


def case_ledger_records_this_checkouts_version(sb: Sandbox) -> list[str]:
    # Another project's 0.4.0 comes first in the list. The ledger takes the version from doctor's ok line,
    # so it records the user-scope 0.6.1 that doctor checked for this checkout.
    other = sb.tmp / "other-project-bob-core-0.4.0"
    other.mkdir()
    plugins = json.dumps([
        {"id": "bob-core@prject-bob", "version": "0.4.0", "scope": "project", "projectPath": str(sb.tmp / "other-project"),
         "enabled": True, "installPath": str(other)},
        {"id": "bob-core@prject-bob", "version": "0.6.1", "scope": "user", "enabled": True, "installPath": str(sb.bob_install)},
    ])
    ok = "bob-doctor: ok — bob-core 0.6.1 (user), floor 0.6.0, node v24.0.0, 3 mapped agents"
    r = sb.run(STUB_PICKS="[]", STUB_PLUGINS=plugins, STUB_DOCTOR_OUT=ok)
    bob = next((x for x in sb.ledger() if x["kind"] == "bob"), {})
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        bob.get("version") != "0.6.1" and f"bob ledger line {bob}, want version 0.6.1",
    ] if isinstance(e, str)]


def case_plugin_list_fails_stops_the_tick(sb: Sandbox) -> list[str]:
    # The list prints a usable entry and then exits 1: pipefail fails the lookup, so doctor never runs.
    r = sb.run(STUB_PICKS="[12]", STUB_PLUGINS_EXIT="1")
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "a run started although claude plugin list failed",
        sb.calls("bob-doctor") and "bob-doctor ran although claude plugin list failed",
        last.get("kind") != "stop" and f"last ledger line {last}, want a stop",
    ] if isinstance(e, str)]


def case_plugin_list_not_json_stops_the_tick(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]", STUB_PLUGINS="Error: not logged in")
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "a run started although claude plugin list printed no JSON",
        sb.calls("bob-doctor") and "bob-doctor ran although claude plugin list printed no JSON",
        "bob-core@prject-bob is not in claude plugin list --json" not in last.get("reason", "") and f"last ledger line {last}",
    ] if isinstance(e, str)]


def path_without(sb: Sandbox, tool: str) -> str:
    """sb's PATH with `tool` gone: every PATH folder that holds it is swapped for a shim folder that links
    everything else in it, so bash, jq and git still resolve."""
    shim = sb.tmp / "shim"
    shim.mkdir(exist_ok=True)
    dirs: list[str] = []
    for d in sb.env["PATH"].split(":"):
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
    return ":".join(dirs)


def case_no_node_stops_the_tick(sb: Sandbox) -> list[str]:
    r = sb.run(STUB_PICKS="[12]", PATH=path_without(sb, "node"))
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1: {r.stderr}",
        sb.calls("claude") and "a run started with no node for bob-core's hook",
        "node" not in last.get("reason", "") and f"last ledger line {last}, want node named",
    ] if isinstance(e, str)]


def case_bob_update_off_pins_bob_core(sb: Sandbox) -> list[str]:
    sb.set_env("BOB_UPDATE=0")
    r = sb.run(STUB_PICKS="[]")
    plugin = [c["argv"] for c in sb.calls("claude-plugin")]
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        any(c[:2] in (["plugin", "update"], ["plugin", "marketplace"]) for c in plugin) and f"plugin calls {plugin}, want no update",
        not sb.calls("bob-doctor") and "bob-doctor did not run",
        not any(x["kind"] == "bob" for x in sb.ledger()) and "bob version not recorded",
    ] if isinstance(e, str)]


SWITCHBOARD = ROOT / "scripts" / "switchboard.py"

# A GitHub with issues in a JSON file, so the real switchboard runs against real label changes.
SWITCH_GH_STUB = r"""#!/usr/bin/env python3
import json, os, sys
argv, path = sys.argv[1:], os.environ["STUB_ISSUES"]
with open(os.environ["STUB_LOG"], "a") as f:
    f.write(json.dumps({"tool": "gh", "argv": argv}) + "\n")
def after(flag): return argv[argv.index(flag) + 1]
if os.environ.get("STUB_GH_DOWN"):
    sys.exit("could not reach github.com")
issues = json.load(open(path))
if argv[:2] == ["repo", "view"]:
    print(json.dumps({"owner": {"login": "boss"}}))
elif argv[:2] == ["issue", "list"] and "--author" in argv:
    print(json.dumps([{"number": int(n), "title": i["title"], "author": {"login": i["author"]}, "createdAt": i["createdAt"]} for n, i in issues.items() if i["state"] == "OPEN"]))
elif argv[:2] in (["issue", "view"], ["issue", "edit"], ["issue", "close"]):
    if argv[2] in os.environ.get("STUB_BROKEN", "").split():
        sys.exit("HTTP 502")
    if argv[2] not in issues:
        sys.exit("GraphQL: Could not resolve to an issue or pull request with the number of " + argv[2])
    issue = issues[argv[2]]
    if argv[1] == "view":
        print(json.dumps({"state": issue["state"], "labels": [{"name": l} for l in issue["labels"]]}))
    elif argv[1] == "close":
        if os.environ.get("STUB_CLOSE_FAILS") == argv[2]:
            sys.exit("HTTP 502")
        issue.update(state="CLOSED", answer=after("--comment"))
    else:
        gone = after("--remove-label").split(",") if "--remove-label" in argv else []
        issue["labels"] = [l for l in issue["labels"] if l not in gone] + [after("--add-label")]
    json.dump(issues, open(path, "w"))
"""


def issue(title: str, *labels: str, author: str = "boss", state: str = "OPEN", minute: int = 0) -> dict:
    return {"title": title, "author": author, "state": state, "labels": list(labels), "createdAt": f"2026-12-01T10:{minute:02}:00Z"}


def install_switchboard(sb: Sandbox, issues: dict[int, dict]) -> None:
    scripts = sb.repo / "scripts"
    scripts.mkdir(exist_ok=True)
    (scripts / "switchboard.py").write_text(SWITCHBOARD.read_text())
    write_exe(sb.tmp / "bin" / "gh", SWITCH_GH_STUB)
    store = sb.tmp / "issues.json"
    store.write_text(json.dumps(issues))
    sb.env |= {"STUB_ISSUES": str(store), "SWITCH_ATTEMPTS": "2", "SWITCH_WAIT_SECONDS": "0"}


def switched(sb: Sandbox) -> dict[str, dict]:
    return json.loads((sb.tmp / "issues.json").read_text())


def case_switch_pauses_this_tick(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {7: issue("Switch: Pause.")})
    r = sb.run(STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        not (sb.config / "pause").exists() and "no pause file",
        sb.calls("claude") and "claude was called on the tick that read the pause",
        switched(sb)["7"]["state"] != "CLOSED" and "the switch stayed open",
    ] if isinstance(e, str)]


def case_switch_resumes_a_paused_factory(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {7: issue("Switch: pause"), 9: issue("switch: Resume", minute=5)})
    (sb.config / "pause").touch()
    os.utime(sb.config / "pause", (0, 0))
    r = sb.run(STUB_PICKS="[]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        (sb.config / "pause").exists() and "still paused although the later switch resumes",
        len(sb.calls("claude")) != 1 and "the clerk did not run after the resume",
    ] if isinstance(e, str)]


def case_switch_ignores_strangers(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {7: issue("Switch: pause", author="stranger"), 8: issue("Switch: approve #254", author="stranger"),
                             254: issue("A bug", "status:triage")})
    sb.run(STUB_PICKS="[]")
    got = switched(sb)
    return [e for e in [
        (sb.config / "pause").exists() and "a stranger paused the factory",
        got["254"]["labels"] != ["status:triage"] and "a stranger approved a story",
        got["7"]["state"] != "OPEN" and "a stranger's issue was closed",
    ] if isinstance(e, str)]


def case_switch_approves_and_orders(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {
        254: issue("A bug", "type:bug", "status:triage", "priority:low"), 255: issue("In work", "status:in-progress"),
        301: issue("Switch: approve #254, #255 #999"), 302: issue("Switch: first 254"),
        303: issue("Switch: approve"), 306: issue("Switch: first #99999999999999999999"), 304: issue("Switch: pause; rm -rf /"), 305: issue("Switch the logo")})
    r = sb.run(STUB_PICKS="[]")
    got = switched(sb)
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        sorted(got["254"]["labels"]) != ["priority:critical", "status:ready", "type:bug"] and f"#254 labels {got['254']['labels']}",
        got["255"]["labels"] != ["status:in-progress"] and f"#255 labels {got['255']['labels']}",
        "#255 was not waiting" not in got["301"].get("answer", "") and f"answer {got['301'].get('answer')!r}",
        "#999 does not exist" not in got["301"].get("answer", "") and f"answer {got['301'].get('answer')!r}",
        any("do not know" not in got[n].get("answer", "") for n in ("303", "304", "306")) and "a malformed switch was not refused",
        (sb.config / "pause").exists() and "a malformed pause paused the factory",
        got["305"]["state"] != "OPEN" and "an issue that is no switch was closed",
    ] if isinstance(e, str)]


def case_switch_failure_keeps_the_order(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {7: issue("Switch: pause"), 9: issue("Switch: resume", minute=5)})
    failed = sb.run(STUB_PICKS="[]", STUB_CLOSE_FAILS="7")
    first = switched(sb)["9"]["state"]
    sb.run(STUB_PICKS="[]")
    return [e for e in [
        failed.returncode != 0 and f"exit {failed.returncode}, want 0: the pause itself was applied",
        first != "OPEN" and "the resume was used up while the pause before it stayed open",
        (sb.config / "pause").exists() and "still paused after both switches applied",
    ] if isinstance(e, str)]


def case_switch_failure_before_a_pause_stops_the_tick(sb: Sandbox) -> list[str]:
    errors = []
    for title, env in (("Switch: resume", {"STUB_CLOSE_FAILS": "7"}), ("Switch: first #5", {"STUB_BROKEN": "5"})):
        install_switchboard(sb, {5: issue("A bug"), 7: issue(title), 9: issue("Switch: pause", minute=5)})
        r = sb.run(STUB_PICKS="[12]", **env)
        errors += [f"{title}: {e}" for e in [
            r.returncode != 1 and f"exit {r.returncode}, want 1",
            sb.calls("claude") and "a run started past a waiting pause",
            sb.ledger()[-1]["kind"] != "stop" and "no stop line",
        ] if isinstance(e, str)]
    return errors


def case_switch_resume_keeps_a_newer_pause(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {7: issue("Switch: resume")})
    (sb.config / "pause").touch()
    r = sb.run(STUB_PICKS="[12]")
    return [e for e in [
        r.returncode != 0 and f"exit {r.returncode}: {r.stderr}",
        not (sb.config / "pause").exists() and "an old resume removed a newer pause",
        "paused again" not in switched(sb)["7"].get("answer", "") and "the answer does not say why",
        sb.calls("claude") and "claude was called while paused",
    ] if isinstance(e, str)]


def case_switch_unreadable_stops_the_tick(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {})
    r = sb.run(STUB_PICKS="[12]", STUB_GH_DOWN="1")
    last = sb.ledger()[-1] if sb.ledger() else {}
    return [e for e in [
        r.returncode != 1 and f"exit {r.returncode}, want 1",
        sb.calls("claude") and "a run started although a pause could be waiting",
        "could not be read after 2 attempts" not in last.get("reason", "") and f"last ledger line {last}",
    ] if isinstance(e, str)]


def case_switch_dry_run_changes_nothing(sb: Sandbox) -> list[str]:
    install_switchboard(sb, {7: issue("Switch: pause")})
    r = sb.run("--dry-run", STUB_PICKS="[]")
    return [e for e in [
        "would run" not in r.stdout and f"stdout {r.stdout!r}",
        (sb.config / "pause").exists() and "dry run paused the factory",
        switched(sb)["7"]["state"] != "OPEN" and "dry run closed the switch",
    ] if isinstance(e, str)]


def case_console_token_stays_out_of_the_log(sb: Sandbox) -> list[str]:
    sb.run(STUB_PICKS="[12]", STUB_RESULT="Console: http://console.example:3999/?token=s3cr-et_9 (LAN)\nCI: green, merged")
    bodies = [arg_after(c["argv"], "--body") for c in sb.calls("gh") if c["argv"][:2] == ["issue", "comment"]]
    return [e for e in [
        not bodies and "no Factory log comment",
        any("s3cr-et_9" in b for b in bodies) and "the console token reached the public log",
        bodies and "?token=hidden (LAN)" not in bodies[0] and "the link around the token was damaged",
    ] if isinstance(e, str)]


def run_in_wsl(sb: Sandbox, *args: str, docker_exit: int = 0, **env: str) -> subprocess.CompletedProcess:
    """Run the WSL starter. It builds its own PATH, so the stubs go where it looks: ~/.local/bin."""
    home_bin = sb.tmp / "home" / ".local" / "bin"
    home_bin.mkdir(parents=True)
    for stub in (sb.tmp / "bin").iterdir():
        write_exe(home_bin / stub.name, stub.read_text())
    write_exe(home_bin / "docker", f"#!/bin/sh\nexit {docker_exit}\n")
    (home_bin / "node").symlink_to(shutil.which("node"))
    (sb.state / "tick.log").write_text("old line\n" * 6000)
    starter = TICK.with_name("factory-tick-wsl.sh")
    return subprocess.run([str(starter), *args], capture_output=True, text=True, timeout=60,
                          env={**sb.env, "HOME": str(sb.tmp / "home"), "DOCKER_WAIT_SECONDS": "0", **env})


def case_wsl_starter_runs_the_tick_and_logs(sb: Sandbox) -> list[str]:
    r = run_in_wsl(sb, "--dry-run", STUB_PICKS="[12]")
    log = (sb.state / "tick.log").read_text()
    errors = [] if r.returncode == 0 else [f"exit {r.returncode}: {r.stdout} {r.stderr}"]
    if "dry run, dispatching nothing" not in log:
        errors.append(f"the tick's output is not in tick.log: {log[-300:]}")
    if "dry run, dispatching nothing" not in r.stdout or "old line" in r.stdout:
        errors.append(f"expected this tick's output and nothing older, got {r.stdout[:300]}")
    if log.count("old line") != 5000:
        errors.append(f"expected 5000 old lines kept, found {log.count('old line')}")
    return errors


def case_no_docker_stops_the_tick(sb: Sandbox) -> list[str]:
    r = run_in_wsl(sb, docker_exit=1)
    errors = [] if r.returncode == 1 else [f"expected exit 1, got {r.returncode}"]
    if not any(row.get("kind") == "stop" and "Docker" in row.get("reason", "") for row in sb.ledger()):
        errors.append(f"no stop with the reason in the ledger: {sb.ledger()}")
    if not any("Docker did not answer" in " ".join(c["argv"]) for c in sb.calls("gh")):
        errors.append("the Factory log issue does not hear about it")
    if sb.calls("claude"):
        errors.append("claude ran without Docker")
    return errors


def case_wsl_starter_ends_a_run_that_hangs(sb: Sandbox) -> list[str]:
    write_exe(sb.tmp / "bin" / "claude", "#!/bin/sh\nsleep 50\n")
    r = run_in_wsl(sb, TICK_TIME_LIMIT="3s")
    errors = [] if r.returncode == 124 else [f"expected exit 124, got {r.returncode}"]
    if "ended by the time limit of 3s" not in (sb.state / "tick.log").read_text():
        errors.append("tick.log does not name the time limit")
    lock = subprocess.run(["flock", "-n", str(sb.state / "tick.lock"), "true"])
    if lock.returncode != 0:
        errors.append("the hung run still holds the lock")
    return errors


SYSTEMD_STUB = r"""#!/usr/bin/env python3
import json, os, sys
with open(os.environ["STUB_LOG"], "a") as f:
    f.write(json.dumps({"tool": os.path.basename(sys.argv[0]), "argv": sys.argv[1:]}) + "\n")
"""


def install_on_linux(sb: Sandbox, *args: str) -> subprocess.CompletedProcess:
    """Run the installer as on Linux, with a fake systemd: it writes its units under the sandbox's home."""
    for tool in ("systemctl", "systemd-analyze"):
        write_exe(sb.tmp / "bin" / tool, SYSTEMD_STUB)
    home = sb.tmp / "home"
    env = {k: v for k, v in sb.env.items() if k not in ("WSL_DISTRO_NAME", "XDG_CONFIG_HOME", "XDG_STATE_HOME")}
    return subprocess.run([str(TICK.with_name("install-factory-tick.sh")), *args], capture_output=True, text=True, timeout=60,
                          env={**env, "HOME": str(home), "USER": "tester"})


def timer_switches(sb: Sandbox) -> list[str]:
    """What the installer did to the timer, in order: enable, disable, start."""
    return [verb for c in sb.calls("systemctl") for verb in ("enable", "disable", "start") if verb in c["argv"]]


def case_linux_install_leaves_the_schedule_off(sb: Sandbox) -> list[str]:
    r = install_on_linux(sb)
    units = sb.tmp / "home" / ".config" / "systemd" / "user"
    errors = [] if r.returncode == 0 else [f"exit {r.returncode}: {r.stderr}"]
    if timer_switches(sb):
        errors.append(f"a first install touched the timer: {timer_switches(sb)}")
    if ["--user", "daemon-reload"] not in [c["argv"] for c in sb.calls("systemctl")]:
        errors.append("systemd was not told about the units")
    for unit in ("munserv-factory.service", "munserv-factory.timer"):
        text = (units / unit).read_text() if (units / unit).exists() else "@"
        if any(placeholder in text for placeholder in ("@REPO@", "@PATH@", "@ON_CALENDAR@")) or text == "@":
            errors.append(f"{unit} is missing or not filled in")
    if "Schedule:  off" not in r.stdout:
        errors.append(f"the installer does not say that the schedule is off: {r.stdout}")
    return errors


def case_linux_schedule_is_a_step_of_its_own(sb: Sandbox) -> list[str]:
    r = install_on_linux(sb, "--on-schedule")
    errors = [] if r.returncode == 0 else [f"exit {r.returncode}: {r.stderr}"]
    if timer_switches(sb) != ["enable"]:
        errors.append(f"--on-schedule should only switch the timer on, got {timer_switches(sb)}")
    timer = (sb.tmp / "home" / ".config" / "systemd" / "user" / "munserv-factory.timer").read_text()
    if "OnCalendar=*-*-* 00..23/2:00:00" not in timer:
        errors.append("the timer does not follow the hours of tick.env")
    return errors


def case_linux_reinstall_switches_the_schedule_off(sb: Sandbox) -> list[str]:
    install_on_linux(sb, "--on-schedule")
    r = install_on_linux(sb)
    errors = [] if r.returncode == 0 else [f"exit {r.returncode}: {r.stderr}"]
    if timer_switches(sb) != ["enable", "disable"]:
        errors.append(f"want enable, then disable, got {timer_switches(sb)}")
    verbs = [c["argv"][1] for c in sb.calls("systemctl")]
    if verbs[-2:] != ["disable", "daemon-reload"]:
        errors.append(f"the timer must be off before systemd reloads, got {verbs}")
    return errors


def case_linux_install_names_a_checkout_that_is_not_here(sb: Sandbox) -> list[str]:
    sb.set_env("REPO_DIR=/home/old-machine/munserv-factory")
    r = install_on_linux(sb)
    return [] if r.returncode == 0 and "/home/old-machine/munserv-factory, which is not on this machine" in r.stderr else [
        f"exit {r.returncode}, no warning about REPO_DIR: {r.stderr}"]


def spent(amount: float) -> list[dict]:
    return [{"date": TODAY, "kind": "story", "total_cost_usd": amount}, {"date": "2000-01-01", "total_cost_usd": 99}]


CASES = [
    ("pause file exits before anything", case_pause, {}),
    ("a pause switch pauses the tick that reads it", case_switch_pauses_this_tick, {}),
    ("a resume switch reaches a paused factory", case_switch_resumes_a_paused_factory, {}),
    ("switches from anyone but the owner are left alone", case_switch_ignores_strangers, {}),
    ("approve and first relabel, and a malformed switch is refused", case_switch_approves_and_orders, {}),
    ("a switch that fails holds back the later ones", case_switch_failure_keeps_the_order, {}),
    ("a switch that fails before a pause stops the tick", case_switch_failure_before_a_pause_stops_the_tick, {}),
    ("an old resume keeps a newer pause", case_switch_resume_keeps_a_newer_pause, {}),
    ("unreadable switches stop the tick", case_switch_unreadable_stops_the_tick, {}),
    ("a dry run applies no switch", case_switch_dry_run_changes_nothing, {}),
    ("the console token stays out of the Factory log", case_console_token_stays_out_of_the_log, {}),
    ("budget reached skips the clerk", case_budget_reached, {"ledger": spent(10)}),
    ("dispatch caps the run at what is left today", case_dispatch, {"ledger": [*spent(6.75), "not json"]}),
    ("a subagent's denials reach the ledger and the log once each", case_subagent_denials, {}),
    ("nothing ready runs only the clerk", case_nothing_ready, {}),
    ("dry run dispatches nothing", case_dry_run, {}),
    ("a marked piece is named to the clerk", case_marked_piece_is_named, {}),
    ("no marked piece is said as none", case_no_marked_piece, {}),
    ("marked pieces that cannot be read stop the tick", case_marked_piece_unreadable, {}),
    ("a checkout off master stops the tick", case_not_on_master, {"branch": "feat/x"}),
    ("an unreachable origin stops after the retries", case_fetch_fails, {}),
    ("the inbox is published when the tick skips", case_inbox_on_skip, {"ledger": spent(10)}),
    ("the inbox is published when the tick stops", case_inbox_on_stop, {"branch": "feat/x"}),
    ("a failing inbox update keeps the tick's exit code", case_inbox_failure_keeps_exit_code, {"ledger": spent(10)}),
    ("INBOX_UPDATE=0 leaves the inbox alone", case_inbox_off, {"ledger": spent(10)}),
    ("the retro runs once on its weekday, before the clerk", case_retro_runs_once_on_its_day, {}),
    ("the retro waits on other weekdays", case_retro_skips_other_days, {}),
    ("a retro run by hand today is not repeated", case_retro_skips_after_a_manual_run, {}),
    ("a dry run reports the retro but does not run it", case_retro_not_in_dry_run, {}),
    ("requirement drift pushes one sync branch and cleans up", case_sync_pushes_a_branch_on_drift, {}),
    ("no drift pushes nothing", case_sync_quiet_without_drift, {}),
    ("an open sync PR holds the next sync", case_sync_waits_for_an_open_pr, {}),
    ("a failed sync does not stop the tick", case_sync_failure_keeps_the_tick_going, {}),
    ("a dry run does not sync", case_sync_skipped_in_dry_run, {}),
    ("bob-core is updated and its version recorded before the clerk", case_bob_core_updated_and_recorded, {}),
    ("bob-doctor runs once, in the checkout", case_bob_doctor_runs_in_the_checkout, {}),
    ("a problem bob-doctor reports stops the tick before any run, with its line", case_bob_doctor_problem_stops_the_tick, {}),
    ("a missing bob-core stops the tick before any run", case_bob_core_missing_stops_the_tick, {}),
    ("a bob-core older than bob-doctor stops the tick before any run", case_bob_core_without_doctor_stops_the_tick, {}),
    ("another project's install listed first does not count; the user copy's doctor runs", case_another_projects_install_listed_first, {}),
    ("the ledger records the version doctor checked, not another project's", case_ledger_records_this_checkouts_version, {}),
    ("claude plugin list exiting non-zero stops the tick before any run", case_plugin_list_fails_stops_the_tick, {}),
    ("claude plugin list printing no JSON stops the tick before any run", case_plugin_list_not_json_stops_the_tick, {}),
    ("no node on PATH stops the tick before any run", case_no_node_stops_the_tick, {}),
    ("BOB_UPDATE=0 pins bob-core", case_bob_update_off_pins_bob_core, {}),
    ("a plan with room runs, and only the story waits at a limit", case_usage_has_room, {}),
    ("a week that is used too fast ends the tick, with one comment a day", case_usage_week_too_fast, {}),
    ("a dry run says there is no room and leaves no trace", case_usage_dry_run, {}),
    ("a short wait ends and the tick goes on", case_usage_waits_then_goes_on, {}),
    ("a plan that fills up holds the second story", case_usage_full_before_the_second_story, {}),
    ("the waits of one tick add up", case_usage_waits_add_up, {}),
    ("a pause during the wait holds", case_usage_pause_during_the_wait, {}),
    ("a retro that fills the plan leaves the clerk for later", case_usage_full_after_the_retro, {}),
    ("room needs the 5 hours and the week", case_usage_needs_both_windows, {}),
    ("the stop says what Claude said", case_usage_says_why, {}),
    ("the usage question never waits at a limit", case_usage_question_never_waits, {}),
    ("minutes that are no whole number stop the tick", case_usage_wrong_minutes, {}),
    ("usage that cannot be read stops the tick", case_usage_unreadable, {}),
    ("USAGE_CHECK=0 asks nothing", case_usage_off, {}),
    ("the lines give room, a wait or the reset", case_usage_judge, {}),
    ("a wrong usage setting stops the tick", case_usage_wrong_setting, {}),
    ("the WSL starter runs the tick and keeps the end of its log", case_wsl_starter_runs_the_tick_and_logs, {}),
    ("a host without Docker stops the tick and says so", case_no_docker_stops_the_tick, {}),
    ("the WSL starter ends a run that hangs, and its lock comes free", case_wsl_starter_ends_a_run_that_hangs, {}),
    ("installing on Linux leaves the schedule off", case_linux_install_leaves_the_schedule_off, {}),
    ("on Linux the schedule is a step of its own", case_linux_schedule_is_a_step_of_its_own, {}),
    ("installing again on Linux switches the schedule off", case_linux_reinstall_switches_the_schedule_off, {}),
    ("the installer warns when REPO_DIR is not on this machine", case_linux_install_names_a_checkout_that_is_not_here, {}),
]


def run_case(case: tuple) -> list[str]:
    _, check, opts = case
    with tempfile.TemporaryDirectory() as tmp:
        return check(Sandbox(Path(tmp), opts.get("ledger", []), opts.get("branch", "master")))


def main() -> int:
    failures = 0
    # Each case has its own sandbox and waits on subprocesses, so a few run side by side.
    with ThreadPoolExecutor(max_workers=WORKERS) as pool:
        for (name, _, _), errors in zip(CASES, pool.map(run_case, CASES)):
            failures += bool(errors)
            print(f"{'FAIL' if errors else 'ok  '}  {name}" + "".join(f"\n      {e}" for e in errors))
    print(f"{len(CASES) - failures}/{len(CASES)} passed")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
