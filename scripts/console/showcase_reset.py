"""Put the showcase back to invented data: stop it, drop its database, empty its photo bucket, start
it, seed it through the API, and then look whether every email address in it is an invented one.

The guard comes first and works by an allow list: only a database that ends in `_demo` and a bucket
that ends in `-demo` can be emptied, so a wrong setting cannot reach the development data. The check
finds the email columns itself, so a table that a later migration adds is covered too. It reports a
number and never an address, because its result goes into a log.
"""
from __future__ import annotations

import re
import subprocess
import threading
import time
from pathlib import Path
from typing import Callable, TextIO

from . import services, showcase
from .gitops import ApiError, is_worktree

RESET_LOG = "demo-reset"
RESET_KIND = "reset"
CHECK_KIND = "check"

_DATABASE_RE = re.compile(r"[a-z_][a-z0-9_]*_demo")
_BUCKET_RE = re.compile(r"[a-z0-9][a-z0-9-]*-demo")
_CONTAINER_RE = re.compile(r"[a-z0-9][a-z0-9_.-]*")

# RFC 2606 keeps example.com and RFC 6762 keeps .local away from the public internet, so no real
# person can have an address there. V011 gave the oldest members one at pending-migration.local.
INVENTED_DOMAINS = ("example.com", "munserv.local", "pending-migration.local")

STOP_WAIT_SECONDS = 60
STOP_POLL_SECONDS = 1
BUCKET_TIMEOUT_SECONDS = 60

# Builds one query over every text column that holds email addresses. The hashes are no addresses.
EMAIL_QUERY_BUILDER = """
SELECT string_agg(format('SELECT %I::text FROM %I.%I WHERE %I::text LIKE ''%%@%%''',
                         c.column_name, c.table_schema, c.table_name, c.column_name), ' UNION ')
FROM information_schema.columns c
JOIN information_schema.tables t USING (table_schema, table_name)
WHERE c.table_schema = 'public' AND t.table_type = 'BASE TABLE'
  AND c.column_name LIKE '%email%' AND c.column_name NOT LIKE '%hash%'
  AND c.data_type IN ('character varying', 'text')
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


# --- the people check ------------------------------------------------------------

def is_invented(address: str) -> bool:
    domain = address.strip().lower().rpartition("@")[2]
    return any(domain == known or domain.endswith(f".{known}") for known in INVENTED_DOMAINS)


def read_addresses(settings: dict) -> list[str]:
    """Every email address in the showcase database, read-only."""
    query = _psql_value(settings, EMAIL_QUERY_BUILDER)
    if not query:
        raise StepFailed("the database has no column with email addresses, so nothing could be checked")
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
    # -q and ON_ERROR_STOP come from the base command; the transaction cannot write.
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


def _stop(main: Path) -> None:
    showcase.stop(main)
    health = f"tcp:{showcase.cfg()['backend_port']}"
    deadline = time.monotonic() + STOP_WAIT_SECONDS
    while services.health_ok(health):
        if time.monotonic() > deadline:
            raise StepFailed("the showcase backend is still running")
        time.sleep(STOP_POLL_SECONDS)


def _empty_database(settings: dict, logf: TextIO) -> None:
    _run(drop_database_command(settings), logf, showcase.DB_STEP_TIMEOUT_SECONDS, showcase.psql_env(settings))
    if not showcase.ensure_database(logf):
        raise StepFailed("the new database was not made")


def _seed(main: Path) -> None:
    if not showcase.seed_once(main):
        raise StepFailed("the seed did not finish; see the demo-backend log")


def reset_steps(main: Path, settings: dict, logf: TextIO) -> list[tuple[str, Callable[[], object]]]:
    directory = showcase.checkout()
    return [
        ("stop the showcase", lambda: _stop(main)),
        ("forget the last seed", lambda: showcase.state_file("seeded").unlink(missing_ok=True)),
        ("empty the database", lambda: _empty_database(settings, logf)),
        ("empty the photo bucket", lambda: _run(refill_bucket_command(settings), logf, BUCKET_TIMEOUT_SECONDS)),
        ("empty the photos on disk", lambda: _run(clean_uploads_command(directory), logf, BUCKET_TIMEOUT_SECONDS)),
        ("start the showcase", lambda: showcase.start(main, seed=False)),
        ("seed it", lambda: _seed(main)),
        ("check the people", lambda: check_people(settings)),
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
    job = services.new_job(showcase.JOB_SERVICE, kind)
    threading.Thread(target=_run_steps, args=(job["id"], main, title, steps_of), daemon=True).start()
    return job


def start_reset(main: Path) -> dict:
    settings = showcase.cfg()
    guard(settings)
    existing = services.running_job(showcase.JOB_SERVICE, RESET_KIND)
    if existing:
        return existing
    if services.running_job(showcase.JOB_SERVICE, "build"):
        raise ApiError("The showcase is being built; reset it afterwards", 409)
    if not is_worktree(showcase.checkout()):
        raise ApiError("Build the showcase first", 409)
    # Everything the start needs is looked at before the first thing is deleted.
    showcase.require_startable(showcase.SERVICES)
    return _start_job(RESET_KIND, main, "showcase reset", lambda logf: reset_steps(main, settings, logf))


def start_check(main: Path) -> dict:
    settings = showcase.cfg()
    guard(settings)
    return _start_job(CHECK_KIND, main, "people check",
                      lambda _logf: [("check the people", lambda: check_people(settings))])
