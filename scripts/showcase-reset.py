#!/usr/bin/env python3
"""Put the showcase back to invented data after a demo, through the factory console on this machine.

Stops the showcase, empties its database and its photos, starts it, seeds it, and then checks that
every email address in it is an invented one. Development's data is never touched. With --check it
only looks, and changes nothing.

Usage: python3 scripts/showcase-reset.py [--check] [--console http://localhost:3999]
Exit:  0 when the job ends well, 1 when it fails (the message names the step), 2 on wrong usage.
"""
from __future__ import annotations

import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from tui.api import DEFAULT_BASE_URL, ConsoleApi, ConsoleError  # noqa: E402

POLL_SECONDS = 2
WAIT_SECONDS = 1200  # the seed alone may wait four minutes for the backend


def wait_for(api: ConsoleApi, job_id: str) -> int:
    deadline = time.monotonic() + WAIT_SECONDS
    while time.monotonic() < deadline:
        job = api.job(job_id)
        if job is None:
            print("showcase: the console no longer knows this job; it was restarted", file=sys.stderr)
            return 1
        if job.status != "running":
            ok = job.status == "success"
            print(f"showcase: {job.message}", file=sys.stdout if ok else sys.stderr)
            return 0 if ok else 1
        time.sleep(POLL_SECONDS)
    print("showcase: still busy after 20 minutes; see the demo-reset log", file=sys.stderr)
    return 1


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Put the showcase back to invented data.")
    parser.add_argument("--check", action="store_true", help="only check that every email address is invented")
    parser.add_argument("--console", default=DEFAULT_BASE_URL)
    args = parser.parse_args(argv)
    api = ConsoleApi(args.console)
    try:
        job_id = api.showcase_check() if args.check else api.showcase_reset()
        print("showcase: checking" if args.check else "showcase: resetting, a few minutes")
        return wait_for(api, job_id)
    except ConsoleError as err:
        print(f"showcase: {err}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
