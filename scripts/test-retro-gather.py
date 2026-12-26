#!/usr/bin/env python3
"""Check the pure parts of scripts/retro-gather.py: verdict extraction, BLOCKED lines, ledger spend
and denials, CI log de-duplication, stalled PRs and body quoting. No gh calls. Exit 1 if any case fails."""
from __future__ import annotations

import importlib.util
import json
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("retro_gather", ROOT / "scripts" / "retro-gather.py")
if spec is None or spec.loader is None:
    sys.exit("cannot load scripts/retro-gather.py")
rg = importlib.util.module_from_spec(spec)
spec.loader.exec_module(rg)


def case_verdicts() -> list[str]:
    pr = {
        "reviews": [{"submittedAt": "2026-11-01T10:00:00Z", "body": "## Review\nFindings\n\nREQUEST CHANGES"}],
        "comments": [
            {"createdAt": "2026-11-01T09:00:00Z", "body": "Design review: one artboard differs\n\nAPPROVE"},
            {"createdAt": "2026-11-01T11:00:00Z", "body": "CI is green"},
        ],
    }
    got = [(v["kind"], v["verdict"]) for v in rg.verdicts(pr)]
    return [] if got == [("design", "APPROVE"), ("code", "REQUEST CHANGES")] else [f"verdicts {got}"]


def case_blocked_lines() -> list[str]:
    got = rg.blocked_lines("Done some work\nBLOCKED: the handoff names a missing table\nnot blocked")
    return [] if got == ["BLOCKED: the handoff names a missing table"] else [f"blocked lines {got}"]


def case_ledger_spend() -> list[str]:
    rows = [
        {"date": "2026-10-01", "kind": "story", "story": 1, "total_cost_usd": 9},
        {"date": "2026-11-02", "kind": "story", "story": 149, "total_cost_usd": 1.45},
        {"date": "2026-11-02", "kind": "select", "total_cost_usd": 0.05},
        {"date": "2026-11-03", "kind": "story", "story": 150, "total_cost_usd": 5, "subtype": "error_max_budget_usd"},
    ]
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "ticks.jsonl"
        path.write_text("".join(json.dumps(r) + "\n" for r in rows) + "not json\n")
        spend = rg.ledger_spend(path, "2026-11-01")
    return [e for e in [
        round(spend["total"], 2) != 6.5 and f"total {spend['total']}, want 6.5",
        dict(spend["story"]) != {"149": 1.45, "150": 5.0} and f"stories {dict(spend['story'])}",
        spend["capped"] != ["#150 error_max_budget_usd on 2026-11-03"] and f"capped {spend['capped']}",
    ] if isinstance(e, str)]


def case_ledger_denials() -> list[str]:
    rows = [
        {"date": "2026-10-01", "kind": "story", "story": 1, "permission_denials": ["Bash: old"]},
        {"date": "2026-11-02", "kind": "story", "story": 149, "permission_denials": 3},
        {"date": "2026-11-29", "kind": "story", "story": 57, "permission_denials": []},
        {"date": "2026-11-29", "kind": "story", "story": 59,
         "permission_denials": ["Bash: cat > /tmp/review.md <<'EOF'", "Bash: B=x; git show $B:a"]},
        {"date": "2026-11-29", "kind": "select", "stories": []},
    ]
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "ticks.jsonl"
        path.write_text("".join(json.dumps(r) + "\n" for r in rows) + "not json\n")
        got = rg.ledger_denials(path, "2026-11-01")
        missing = rg.ledger_denials(Path(tmp) / "absent.jsonl", "2026-11-01")
    want = [
        {"story": 149, "date": "2026-11-02", "count": 3, "calls": []},
        {"story": 59, "date": "2026-11-29", "count": 2,
         "calls": ["Bash: cat > /tmp/review.md <<'EOF'", "Bash: B=x; git show $B:a"]},
    ]
    return [e for e in [
        got != want and f"denials {got}",
        missing != [] and f"missing ledger {missing}",
    ] if isinstance(e, str)]


def case_log_key() -> list[str]:
    a = ["web\tLint\t2026-11-01T10:00:00.1234567Z error  'x' is unused"]
    b = ["web\tLint\t2026-11-02T08:30:12.0000001Z error  'x' is unused"]
    c = ["web\tLint\t2026-11-02T08:30:12.0000001Z error  'y' is unused"]
    return [e for e in [
        rg.log_key(a) != rg.log_key(b) and "same failure on two days does not match",
        rg.log_key(a) == rg.log_key(c) and "different failures match",
    ] if isinstance(e, str)]


def case_is_hold() -> list[str]:
    infra = ["Infra review guard\tUNKNOWN STEP\t2026-11-06T14:28:34.0580321Z ##[error]Held: this PR changes infrastructure"]
    release = ["CI edit guard\tHold\t2026-11-06T13:09:44Z ##[error]New commits arrived after the release, so the label was removed."]
    listing = ["CI edit guard\tHold\t2026-11-06T13:09:43Z \x1b[36;1mecho \"::error::Held: this PR changes CI.\"\x1b[0m"]
    api = ["Baseline guard\tHold\t2026-11-06T13:09:43Z ##[error]The API listed 3 of 5 changed files, so this guard cannot clear the PR."]
    stopped = ["Infra review guard\tHold\t2026-12-25T13:09:43Z ##[error]Stopped: 3 reviews asked for changes."]
    return [e for e in [
        not rg.is_hold(stopped) and "a stop after three reviews is not a hold",
        not rg.is_hold(infra) and "an infra review hold is not a hold",
        not rg.is_hold(release) and "a voided release is not a hold",
        rg.is_hold(listing) and "the script listing alone reads as a hold",
        rg.is_hold(api) and "an API failure reads as a hold",
    ] if isinstance(e, str)]


def case_clip_quotes() -> list[str]:
    got = rg.clip("## Heading\n\nbody", 1000)
    long = rg.clip("x" * 50, 10)
    return [e for e in [
        got != "> ## Heading\n>\n> body" and f"quoted {got!r}",
        not long.endswith("> [... clipped]") and f"clipped {long!r}",
    ] if isinstance(e, str)]


def case_sizes() -> list[str]:
    names = [name for name, _, _ in rg.sizes(ROOT)]
    return [e for e in [
        "CLAUDE.md" not in names and "root card missing",
        ".claude/skills/factory-retro/SKILL.md" not in names and "retro skill missing",
        any("worktrees" in n for n in names) and "agent worktrees counted",
    ] if isinstance(e, str)]


def case_stalled() -> list[str]:
    now = rg.datetime.fromisoformat("2026-12-14T08:00:00+00:00")
    old, recent = "2026-12-07T14:51:00Z", "2026-12-13T20:00:00Z"
    red = [{"name": "CI status", "conclusion": "SUCCESS"}, {"name": "CI status", "conclusion": "FAILURE"},
           {"name": "Backend (Kotlin)", "conclusion": "FAILURE"}, {"context": "legacy", "state": "SUCCESS"}]
    prs = [
        {"number": 369, "updatedAt": old, "mergeStateStatus": "BEHIND", "statusCheckRollup": red},
        {"number": 1, "updatedAt": old, "mergeStateStatus": "CLEAN", "statusCheckRollup": []},
        {"number": 2, "updatedAt": recent, "mergeStateStatus": "BEHIND", "statusCheckRollup": red},
        {"number": 3, "updatedAt": old, "isDraft": True, "mergeStateStatus": "BLOCKED", "statusCheckRollup": red},
        {"number": 4, "updatedAt": "2026-12-01T00:00:00Z", "mergeStateStatus": "DIRTY", "statusCheckRollup": None},
    ]
    got = [(p["number"], p["failed"]) for p in rg.stalled(prs, now)]
    want = [(4, []), (369, ["Backend (Kotlin)", "CI status"])]
    return [] if got == want else [f"stalled {got}"]


CASES = [
    ("verdicts are tagged code or design, oldest first", case_verdicts),
    ("BLOCKED lines are picked out of a report", case_blocked_lines),
    ("ledger spend counts only the window and flags capped runs", case_ledger_spend),
    ("ledger denials list each denied call in the window, or the old count", case_ledger_denials),
    ("a CI failure rerun on another day matches its first run", case_log_key),
    ("a guard hold is set apart from a guard failure", case_is_hold),
    ("bodies are quoted and clipped", case_clip_quotes),
    ("sizes cover cards and skills, not worktrees", case_sizes),
    ("stalled PRs are quiet, not drafts, and red or unmergeable", case_stalled),
]


def main() -> int:
    failures = 0
    for name, check in CASES:
        errors = check()
        failures += bool(errors)
        print(f"{'FAIL' if errors else 'ok  '}  {name}" + "".join(f"\n      {e}" for e in errors))
    print(f"{len(CASES) - failures}/{len(CASES)} passed")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
