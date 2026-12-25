#!/usr/bin/env python3
"""Apply the owner's switches from GitHub before a factory tick does anything else.

A switch is an open issue whose title starts with "Switch:". The Operation V1 page links to a
prefilled new-issue form for each one, because an unattended run cannot read the page's own store.

  Switch: pause               create the pause file; no tick works until a resume
  Switch: resume              remove the pause file, unless someone paused again after the switch
  Switch: approve #254 #255   status:triage -> status:ready
  Switch: first #254          priority:critical, which the clerk picks before anything else

The repo is public, so anyone can open such an issue. Only issues opened by the repo's owner are
read; the rest are left alone. The title is matched against the four forms above and nothing in the
issue body is read. Each switch is answered with a comment and closed, oldest first, so a later
switch wins. An unknown command is closed with the list of commands.

Usage: scripts/switchboard.py --config <dir> [--dry-run]
Env:   SWITCH_ATTEMPTS (default 6), SWITCH_WAIT_SECONDS (default 20): retries of the first read,
       because a tick that fires as the laptop wakes can beat the network.
Exit:  0 when every switch was applied (also when there were none). 1 when the switches could not be
       read or one failed to apply: a pause may wait behind it, so the tick must not run. The failed
       switch stays open, with every later one, and the next tick retries.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import time
from collections.abc import Callable
from datetime import datetime
from pathlib import Path

Gh = Callable[..., str]

PREFIX = re.compile(r"^\s*switch\s*:\s*(.*?)[\s.!]*$", re.IGNORECASE)
COMMAND = re.compile(r"^(pause|resume|approve|first)((?:[\s,]+#?\d{1,9})*)$", re.IGNORECASE)
TAKES_ISSUES = {"approve", "first"}
PRIORITIES = ("priority:critical", "priority:high", "priority:medium", "priority:low")
USAGE = ("I do not know this switch. The switches are `Switch: pause`, `Switch: resume`, "
         "`Switch: approve #<issue>` and `Switch: first #<issue>`.")
LIST_LIMIT = "200"


class GhError(RuntimeError):
    pass


def run_gh(*args: str) -> str:
    try:
        done = subprocess.run(["gh", *args], capture_output=True, text=True, timeout=60)
    except (OSError, subprocess.TimeoutExpired) as e:
        raise GhError(str(e)) from e
    if done.returncode:
        raise GhError(done.stderr.strip() or f"gh {args[0]} exited {done.returncode}")
    return done.stdout


def parse(title: str) -> tuple[str, list[int]] | None:
    """The command and its issue numbers, or None when the title is not one of the four forms."""
    prefix = PREFIX.match(title)
    command = COMMAND.match(prefix.group(1)) if prefix else None
    if not command:
        return None
    name, issues = command.group(1).lower(), [int(n) for n in re.findall(r"\d+", command.group(2))]
    if bool(issues) != (name in TAKES_ISSUES):
        return None
    return name, issues


def read_switches(gh: Gh) -> list[dict]:
    """The owner's open switches, oldest first."""
    owner = json.loads(gh("repo", "view", "--json", "owner"))["owner"]["login"]
    rows = json.loads(gh("issue", "list", "--state", "open", "--author", owner, "--limit", LIST_LIMIT,
                         "--json", "number,title,author,createdAt"))
    return sorted((r for r in rows if r["author"]["login"] == owner and PREFIX.match(r["title"])),
                  key=lambda r: r["number"])


def view(gh: Gh, number: int) -> dict | None:
    """The issue, or None when the repo has no such number: a retry would never get past it."""
    try:
        return json.loads(gh("issue", "view", str(number), "--json", "state,labels"))
    except GhError as e:
        if "could not resolve" in str(e).lower():
            return None
        raise


def approve(gh: Gh, number: int) -> str:
    issue = view(gh, number)
    if issue is None:
        return f"#{number} does not exist."
    labels = {label["name"] for label in issue["labels"]}
    if issue["state"] != "OPEN" or "status:triage" not in labels:
        return f"#{number} was not waiting for approval, so nothing changed."
    gh("issue", "edit", str(number), "--remove-label", "status:triage", "--add-label", "status:ready")
    return f"#{number} is approved."


def put_first(gh: Gh, number: int) -> str:
    issue = view(gh, number)
    if issue is None:
        return f"#{number} does not exist."
    if issue["state"] != "OPEN":
        return f"#{number} is closed, so nothing changed."
    old = [label["name"] for label in issue["labels"] if label["name"] in PRIORITIES[1:]]
    remove = ["--remove-label", ",".join(old)] if old else []
    gh("issue", "edit", str(number), "--add-label", PRIORITIES[0], *remove)
    return f"#{number} goes first."


def apply(gh: Gh, command: tuple[str, list[int]], opened: float, pause_file: Path) -> str:
    """`opened`: when the switch's issue was created, so a resume never undoes a later pause."""
    name, issues = command
    if name == "pause":
        pause_file.parent.mkdir(parents=True, exist_ok=True)
        if not pause_file.exists() or pause_file.stat().st_mtime < opened:
            pause_file.touch()
            os.utime(pause_file, (opened, opened))
        return "The factory is paused. `Switch: resume` starts it again."
    if name == "resume":
        if pause_file.exists() and pause_file.stat().st_mtime > opened:
            return "The factory was paused again after this switch, so it stays paused."
        pause_file.unlink(missing_ok=True)
        return "The factory runs again."
    act = approve if name == "approve" else put_first
    return "\n".join(act(gh, n) for n in issues)


def process(gh: Gh, switches: list[dict], pause_file: Path, dry_run: bool) -> tuple[list[str], bool]:
    """One line per switch, and whether every switch was applied."""
    lines = []
    for switch in switches:
        number, command = switch["number"], parse(switch["title"])
        if dry_run:
            lines.append(f"#{number} would run: {command or 'unknown'}")
            continue
        try:
            opened = datetime.fromisoformat(switch["createdAt"].replace("Z", "+00:00")).timestamp()
            answer = apply(gh, command, opened, pause_file) if command else USAGE
            gh("issue", "close", str(number), "--comment", answer)
        except (GhError, json.JSONDecodeError) as e:
            # Stop here: a pause left open behind a closed resume would pause the factory again.
            lines.append(f"#{number} not finished, the next tick retries it and the later ones: {e}")
            return lines, False
        lines.append(f"#{number} {answer}".replace("\n", " "))
    return lines, True


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--config", type=Path, required=True, help="the factory's config dir, which holds the pause file")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    attempts = int(os.environ.get("SWITCH_ATTEMPTS", "6"))
    wait = float(os.environ.get("SWITCH_WAIT_SECONDS", "20"))
    for attempt in range(1, attempts + 1):
        try:
            switches = read_switches(run_gh)
            break
        except (GhError, json.JSONDecodeError, KeyError, TypeError) as e:
            if attempt == attempts:
                print(f"switches could not be read after {attempts} attempts: {e}", file=sys.stderr)
                return 1
            time.sleep(wait)
    try:
        lines, finished = process(run_gh, switches, args.config / "pause", args.dry_run)
    except OSError as e:
        print(f"the pause file could not be changed: {e}", file=sys.stderr)
        return 1
    for line in lines:
        print(line)
    return 0 if finished else 1


if __name__ == "__main__":
    sys.exit(main())
