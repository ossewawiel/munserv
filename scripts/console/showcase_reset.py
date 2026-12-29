"""Put the showcase back to invented data: stop it, empty its mail, drop its database, empty
its photo bucket and its logs, start it, seed it through the API, and then look whether every email address in it is an invented one.

The guard comes first and works by an allow list: only a database that ends in `_demo`, and a bucket
and a linked worktree that end in `-demo`, can be emptied, so a wrong setting cannot reach the
development data. The check looks for addresses in the whole row of every table, so JSON, free text
and a table that a later migration adds are covered too. It reports a number and never an address,
because its result goes into a log.
"""
from __future__ import annotations

import re
import subprocess
import threading
import time
from pathlib import Path
from typing import Callable, TextIO

from . import services, showcase, showcase_mail
from .config import ROOT
from .gitops import ApiError, is_worktree

RESET_LOG = "demo-reset"
AI_KEY_GONE = "The AI key went with the database: save it again with python3 scripts/save-ai-key.py"
CHECK_KIND = "check"

_DATABASE_RE = re.compile(r"[a-z_][a-z0-9_]*_demo")
_BUCKET_RE = re.compile(r"[a-z0-9][a-z0-9-]*-demo")
_CONTAINER_RE = re.compile(r"[a-z0-9][a-z0-9_.-]*")

# RFC 2606 keeps example.com and RFC 6762 keeps .local away from the public internet, so no real
# person can have an address there. V011 gave the oldest members one at pending-migration.local.
INVENTED_DOMAINS = ("example.com", "munserv.local", "pending-migration.local")

PORT_WAIT_SECONDS = 60
PORT_POLL_SECONDS = 1
BUCKET_TIMEOUT_SECONDS = 60

# Builds one query that finds every email address in the text of every row of every table.
ADDRESS_QUERY_BUILDER = r"""
SELECT string_agg(format('SELECT (regexp_matches(t::text, %L, ''g''))[1] FROM %I.%I t',
                         '[^][[:space:]@"<>(){},;:]+@[[:alnum:].-]+\.[[:alnum:]-]{2,}', table_schema, table_name),
                  ' UNION ')
FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
"""


class StepFailed(Exception):
    """A step of the reset did not work; its message is what the person reads."""


# --- what may be touched -------------------------------------------------------

def guard(settings: dict) -> None:
    if not _DATABASE_RE.fullmatch(settings["database"]):
        raise ApiError(f"Refused: the database {settings['database']!r} does not end in _demo", 409)
    if not _BUCKET_RE.fullmatch(settings["photo_bucket"]):
        raise ApiError(f"Refused: the photo bucket {settings['photo_bucket']!r} does not end in -demo", 409)
    if not _CONTAINER_RE.fullmatch(settings["photo_container"]):
        raise ApiError(f"invalid photo container name: {settings['photo_container']!r}", 400)
    directory = Path(settings["checkout_dir"]).resolve()
    if not directory.name.endswith("-demo") or directory == ROOT.resolve() or (directory / ".git").is_dir():
        raise ApiError(f"Refused: {directory.name!r} is not a worktree of its own that ends in -demo", 409)


# --- the people check ------------------------------------------------------------

def is_invented(address: str) -> bool:
    domain = address.strip().lower().rpartition("@")[2]
    return any(domain == known or domain.endswith(f".{known}") for known in INVENTED_DOMAINS)


def read_addresses(settings: dict) -> list[str]:
    """Every email address in the showcase database, read-only."""
    query = _psql_value(settings, ADDRESS_QUERY_BUILDER)
    if not query:
        raise StepFailed("the database has no tables, so nothing could be checked")
    return [line for line in _psql_value(settings, query).splitlines() if line.strip()]


def check_people(settings: dict) -> str:
    addresses = read_addresses(settings)
    if not addresses:
        raise StepFailed("the database holds no email address at all, so it was not seeded")
    real = sum(1 for address in addresses if not is_invented(address))
    if real:
        raise StepFailed(f"{real} of {len(addresses)} email addresses may belong to a real person")
    return f"all {len(addresses)} email addresses are invented"


def _psql_value(settings: dict, sql: str) -> str:
    """The psql error stays out of the message: it can quote a row."""
    command = [*showcase.psql_base(settings), "-d", settings["database"], "-q", "-tA",
               "-c", "SET default_transaction_read_only = on", "-c", sql]
    result = subprocess.run(command, env=showcase.psql_env(settings), text=True, capture_output=True,
                            timeout=showcase.DB_STEP_TIMEOUT_SECONDS)
    if result.returncode != 0:
        raise StepFailed("the showcase database could not be read")
    return result.stdout.strip()


# --- the steps of the reset --------------------------------------------------------

def drop_database_command(settings: dict) -> list[str]:
    return [*showcase.psql_base(settings), "-d", "postgres", "-c",
            f"DROP DATABASE IF EXISTS {settings['database']} WITH (FORCE)"]


def refill_bucket_command(settings: dict) -> list[str]:
    """Empties the bucket and puts the seed photos back, as docker-compose.yml does on a first start."""
    folder = f"/data/{settings['photo_bucket']}"
    script = (f"mkdir -p {folder} && find {folder} -mindepth 1 -delete"
              f" && cp /seed/*-[0-9].jpg /seed/*-[0-9]-thumb.jpg {folder}/")
    return ["docker", "exec", settings["photo_container"], "sh", "-c", script]


def clean_uploads_command(directory: Path) -> list[str]:
    """Photos on disk, where the backend keeps them while `storage.type` is local: everything in the
    showcase's own worktree that git does not track."""
    return ["git", "-C", str(directory), "clean", "-fdxq", "--", "backend/uploads"]


def _run(command: list[str], logf: TextIO, timeout: int, env: dict | None = None) -> None:
    result = subprocess.run(command, env=env, text=True, timeout=timeout, stdout=logf, stderr=subprocess.STDOUT)
    if result.returncode != 0:
        raise StepFailed(f"exit {result.returncode}")


def _wait_for_port(port: int, wanted: bool, message: str) -> None:
    deadline = time.monotonic() + PORT_WAIT_SECONDS
    while services.health_ok(f"tcp:{port}") != wanted:
        if time.monotonic() > deadline:
            raise StepFailed(message)
        time.sleep(PORT_POLL_SECONDS)


def _stop(main: Path) -> None:
    """Both ports must be free: a leftover backend would keep the old data, and a leftover site would
    make the new one exit."""
    showcase.stop(main)
    _wait_for_port(showcase.cfg()["backend_port"], False, "the showcase backend is still running")
    _wait_for_port(showcase.cfg()["web_port"], False, "the showcase site is still running")


def _empty_database(settings: dict, logf: TextIO) -> None:
    _run(drop_database_command(settings), logf, showcase.DB_STEP_TIMEOUT_SECONDS, showcase.psql_env(settings))
    if not showcase.ensure_database(logf):
        raise StepFailed("the new database was not made")


def _empty_mail() -> None:
    showcase_mail.ensure_running()
    showcase_mail.empty()


def _empty_logs(main: Path) -> None:
    """A log can quote what a visitor typed. The files stay, because the console shows them."""
    for name in showcase.SERVICES:
        services.log_path(main, name).write_text("", encoding="utf-8")


def _forget_seed() -> None:
    showcase.state_file("seeded").unlink(missing_ok=True)


def _seed(main: Path) -> None:
    # Again, because the seed of a start just before the reset may have written its marker late.
    _forget_seed()
    if not showcase.seed_once(main):
        raise StepFailed("the seed did not finish; see the demo-backend log")


def reset_steps(main: Path, settings: dict, logf: TextIO) -> list[tuple[str, Callable[[], object]]]:
    directory = settings["checkout_dir"]  # the one that guard() looked at
    return [
        ("stop the showcase", lambda: _stop(main)),
        ("forget the last seed", _forget_seed),
        # Before the database: a mail catcher that cannot start again must not cost the data.
        ("empty the mail", _empty_mail),
        ("empty the database", lambda: _empty_database(settings, logf)),
        ("empty the photo bucket", lambda: _run(refill_bucket_command(settings), logf, BUCKET_TIMEOUT_SECONDS)),
        ("empty the photos on disk", lambda: _run(clean_uploads_command(directory), logf, BUCKET_TIMEOUT_SECONDS)),
        # Last before the start, so that nothing the old backend still wrote on its way out is left.
        ("empty the logs", lambda: _empty_logs(main)),
        ("start the showcase", lambda: showcase.start(main, seed=False)),
        ("wait for the site", lambda: _wait_for_port(settings["web_port"], True, "the showcase site did not start")),
        ("seed it", lambda: _seed(main)),
        ("check the people", lambda: f"{check_people(settings)}. {AI_KEY_GONE}"),
    ]


# --- the jobs ----------------------------------------------------------------------

def _run_steps(job_id: str, main: Path, title: str, steps_of: Callable[[TextIO], list]) -> None:
    """Runs the steps in order. The first one that fails ends the job under its own name."""
    name = ""
    outcome: object = None
    try:
        with open(services.log_path(main, RESET_LOG), "a", encoding="utf-8") as logf:
            logf.write(f"\n--- {title} {time.strftime('%Y-%m-%d %H:%M:%S')} ---\n")
            for name, step in steps_of(logf):
                logf.write(f"=== {name} ({time.strftime('%H:%M:%S')}) ===\n")
                logf.flush()
                try:
                    outcome = step()
                except Exception as e:
                    logf.write(f"FAILED: {e}\n")
                    raise
            logf.write(f"done: {outcome}\n")
        services.finish_job(job_id, "success", str(outcome))
    except Exception as e:  # noqa: BLE001 - a job must never crash the server thread
        services.finish_job(job_id, "failed", f"{name}: {e}" if name else str(e))


def _start_job(kind: str, main: Path, title: str, steps_of: Callable[[TextIO], list]) -> dict:
    job, claimed = showcase.claim_job(kind)
    if claimed:
        threading.Thread(target=_run_steps, args=(job["id"], main, title, steps_of), daemon=True).start()
    return job


def start_reset(main: Path) -> dict:
    settings = showcase.cfg()
    guard(settings)
    if not is_worktree(showcase.checkout()):
        raise ApiError("Build the showcase first", 409)
    # Everything the start needs is looked at before the first thing is deleted.
    showcase.require_startable(showcase.SERVICES)
    return _start_job(showcase.RESET_KIND, main, "showcase reset", lambda logf: reset_steps(main, settings, logf))


def start_check(main: Path) -> dict:
    settings = showcase.cfg()
    guard(settings)
    return _start_job(CHECK_KIND, main, "people check",
                      lambda _logf: [("check the people", lambda: check_people(settings))])
