"""Closes what an eyeball opened. `ensure` starts the services of one PR for a person's check; this
module stops the ones that were down before, once every check of that PR has a submitted result, or
after `remote.close_after_hours` when nobody comes.

A console started with `--for-check` (scripts/eyeball-up.sh) then ends too. A console that a person
opened stays, and so does everything that was up before `ensure`. The showcase is never closed: while
it runs from this console the console stays, and the photo store stays while any showcase is up.
"""
from __future__ import annotations

import threading
import time
from collections.abc import Callable
from pathlib import Path

from . import eyeball, services, showcase
from .config import CONFIG

# After a submit, a failed ensure or a start: time to read the result, or to try again.
GRACE_SECONDS = 120
POLL_SECONDS = 5
SECONDS_PER_HOUR = 3600

_lock = threading.Lock()
_session: dict = {"pr": None, "opened": [], "due": None}


def _close_in(seconds: float) -> None:
    _session["due"] = time.time() + seconds


def console_started() -> None:
    """A console that runs for a check only ends when no check follows."""
    with _lock:
        _close_in(GRACE_SECONDS)


def opening(pr: int, names: list[str], configured: dict) -> None:
    """Before ensure starts anything: remember which of `names` are down now. What an earlier ensure
    opened stays on the list, since it is still ours to close."""
    down = [n for n in names if not services.process_status(n)["running"]
            and not services.health_ok(configured[n]["health"])]
    with _lock:
        _session["opened"] = [n for n in names if n in down or n in _session["opened"]]
        _session["pr"] = pr


def opened() -> float:
    """Ensure is done and a person can start. Returns when it closes by itself, in epoch seconds."""
    with _lock:
        _close_in(CONFIG.remote["close_after_hours"] * SECONDS_PER_HOUR)
        return _session["due"]


def failed(pr: int) -> None:
    """Ensure stopped with an error. The open check of another PR keeps its time when this one never
    got as far as `opening`."""
    with _lock:
        if _session["pr"] in (None, pr):
            _close_in(GRACE_SECONDS)


def submitted(candidate: dict, data: dict) -> bool:
    """True when this submit finished the check that is open. A submit that leaves a check without a
    result does not: the person may come back for the rest."""
    done = all(data["checks"].get(c["id"], {}).get("result") in ("pass", "fail") for c in candidate["checks"])
    with _lock:
        if not done or candidate.get("number") is None or candidate["number"] != _session["pr"]:
            return False
        _close_in(GRACE_SECONDS)
        return True


def waiting() -> bool:
    with _lock:
        return _session["due"] is not None


def due() -> bool:
    with _lock:
        return _session["due"] is not None and time.time() >= _session["due"] and not eyeball.submitting()


def close(checkout: Path) -> list[str]:
    """Stop what ensure opened, the last one first. Returns the names it stopped."""
    with _lock:
        names = list(reversed(_session["opened"]))
        _session.update(pr=None, opened=[], due=None)
    keep = {showcase.PHOTO_SERVICE} if names and showcase.is_up() else set()
    stopped = [n for n in names if n not in keep]
    for name in stopped:
        services.stop_service(name, checkout)
    return stopped


def watch(checkout: Callable[[], Path], busy: threading.Lock, end_console: Callable[[], None] | None) -> None:
    """Run for the life of the console. `busy` is ensure's lock, so nothing closes under an ensure.
    `end_console` is given for a console that runs for a check only."""
    closed = False
    while True:
        time.sleep(POLL_SECONDS)
        with busy:
            try:
                if due():
                    closed = True
                    print(f"the check is over; stopped: {', '.join(close(checkout())) or 'nothing'}", flush=True)
                over = closed and not waiting() and not showcase.runs_here()
            except Exception as e:  # noqa: BLE001 - one bad look must not leave the services open for good
                print(f"closing failed: {e}", flush=True)
                continue
        if over and end_console:
            end_console()
            return
