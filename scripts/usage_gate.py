#!/usr/bin/env python3
"""Say whether the Claude plan has room for another factory run. scripts/factory-tick.sh asks before each one.

A plan has a 5-hour window and a weekly limit, shared with every other Claude session of the account.
Each may be used up to a line that rises with time: START percent when the window opens, STOP percent when
it resets. Above the line the factory goes too fast, and the answer names the moment the line catches up.
So the factory never takes the last (100 - STOP) percent, and work by hand makes it slow down first.

The numbers come from the `rate_limit_event` that Claude Code prints with `--output-format stream-json`,
seen in 2.1.358. Its fields are not documented, so there is room only when both windows were read; a window
that is missing is an error.

Usage: scripts/usage_gate.py     (one small Haiku call, about $0.0002)
Env:   USAGE_5H_START, USAGE_5H_STOP, USAGE_WEEK_START, USAGE_WEEK_STOP (percent),
       USAGE_RETRY_SECONDS (wait before the second and last try, default 20)
Prints one JSON object: room, text, wait_seconds, used (percent per window).
Exit:  0 with an answer; 1 when the usage cannot be read or a setting is wrong, with the reason on stdout.
"""
from __future__ import annotations

import datetime
import json
import math
import os
import subprocess
import sys
import time
from typing import NamedTuple

HOUR = 3600
FULL = 100.0


class Line(NamedTuple):
    name: str
    seconds: int
    start: float
    stop: float


class Window(NamedTuple):
    used: float
    resets_at: float


class UsageError(Exception):
    """The usage or a setting cannot be read; the message says why."""


def setting(name: str, default: float) -> float:
    raw = os.environ.get(name) or str(default)
    try:
        value = float(raw)
    except ValueError:
        raise UsageError(f"{name}={raw} is not a number") from None
    if not 0 <= value <= FULL:
        raise UsageError(f"{name}={raw} is not between 0 and 100")
    return value


def lines_from_env() -> dict[str, Line]:
    lines = {
        "five_hour": Line("5 hours", 5 * HOUR, setting("USAGE_5H_START", 50), setting("USAGE_5H_STOP", 80)),
        "seven_day": Line("week", 7 * 24 * HOUR, setting("USAGE_WEEK_START", 20), setting("USAGE_WEEK_STOP", 90)),
    }
    for line in lines.values():
        if line.start >= line.stop:
            raise UsageError(f"the usage settings for {line.name} must start below where they stop")
    return lines


def windows_from(stream: str) -> dict[str, Window]:
    """The windows in the last rate_limit_event. A limit that is hit counts as fully used."""
    windows: dict[str, Window] = {}
    for raw in stream.splitlines():
        try:
            event = json.loads(raw)
        except json.JSONDecodeError:
            continue
        if not isinstance(event, dict) or event.get("type") != "rate_limit_event":
            continue
        info = event.get("rate_limit_info") or {}
        found = {}
        for key, w in (info.get("unifiedWindows") or {}).items():
            if not isinstance(w, dict):
                continue
            if isinstance(w.get("utilization"), (int, float)) and isinstance(w.get("resetsAt"), (int, float)):
                found[key] = Window(FULL if w.get("status") == "rejected" else w["utilization"] * 100, w["resetsAt"])
        if info.get("status") == "rejected" and isinstance(info.get("resetsAt"), (int, float)):
            found[str(info.get("rateLimitType"))] = Window(FULL, info["resetsAt"])
        windows = found or windows
    return windows


def line_for(key: str, lines: dict[str, Line]) -> Line | None:
    """A limit for one model, such as seven_day_sonnet, follows the line of its period."""
    return next((line for prefix, line in lines.items() if key.startswith(prefix)), None)


def judge(windows: dict[str, Window], lines: dict[str, Line], now: float) -> dict:
    parts, room_at = [], now
    for key, window in windows.items():
        line = line_for(key, lines)
        if line is None or window.resets_at <= now:
            continue
        opened = window.resets_at - line.seconds
        passed = min(max((now - opened) / line.seconds, 0), 1)
        allowed = line.start + (line.stop - line.start) * passed
        part = f"{line.name} {window.used:.0f}% used, {allowed:.0f}% is on pace"
        if window.used > allowed:
            catches_up = opened + line.seconds * (window.used - line.start) / (line.stop - line.start)
            at = min(catches_up, window.resets_at)
            room_at = max(room_at, at)
            part += f", room again {datetime.datetime.fromtimestamp(at):%a %d %b %H:%M}"
        parts.append(part)
    return {
        "room": room_at <= now,
        "text": "; ".join(parts) or "a new window, nothing used",
        # A minute more, so the next look is past the moment and not just before it.
        "wait_seconds": 0 if room_at <= now else math.ceil(room_at - now) + 60,
        "used": {key: round(w.used) for key, w in windows.items() if line_for(key, lines)},
    }


def missing(windows: dict[str, Window], lines: dict[str, Line]) -> list[str]:
    return [line.name for key, line in lines.items() if key not in windows]


def complaint(stream: str) -> str:
    """What Claude said when its call failed, such as an expired login; empty when it did not fail."""
    for raw in stream.splitlines():
        try:
            event = json.loads(raw)
        except json.JSONDecodeError:
            continue
        if isinstance(event, dict) and event.get("type") == "result" and event.get("is_error"):
            return " ".join(str(event.get("result") or event.get("subtype")).split())[:200]
    return ""


def ask_claude() -> str:
    # Without the watchdog setting: at the limit this call must answer at once, not wait for the reset.
    env = {k: v for k, v in os.environ.items() if not k.startswith("CLAUDE_CODE_RETRY_WATCHDOG")}
    command = ["claude", "-p", "ok", "--model", "haiku", "--max-turns", "1", "--tools", "", "--system-prompt", "Reply ok.",
               "--setting-sources", "", "--strict-mcp-config", "--no-session-persistence",
               "--output-format", "stream-json", "--verbose"]
    try:
        return subprocess.run(command, env=env, stdin=subprocess.DEVNULL, capture_output=True, text=True, timeout=90).stdout
    except subprocess.TimeoutExpired:
        raise UsageError("Claude did not answer the question about the plan's usage in 90 seconds") from None
    except OSError as e:
        raise UsageError(f"Claude did not start: {e.strerror}") from None


def answer(lines: dict[str, Line]) -> dict:
    """One question. A window without room settles it alone, but room needs both windows."""
    stream = ask_claude()
    windows = windows_from(stream)
    verdict = judge(windows, lines, time.time())
    absent = missing(windows, lines)
    if verdict["room"] and absent:
        said = complaint(stream)
        raise UsageError(f"the plan's usage cannot be read, Claude said: {said}" if said else
                         f"Claude Code did not report the plan's usage for the {' and the '.join(absent)}; "
                         "log in with a plan, or set USAGE_CHECK=0 in tick.env")
    return verdict


def main() -> int:
    try:
        lines = lines_from_env()
        pause = setting("USAGE_RETRY_SECONDS", 20)
        try:
            verdict = answer(lines)
        except UsageError:
            time.sleep(pause)
            verdict = answer(lines)
        print(json.dumps(verdict))
    except UsageError as e:
        print(e)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
