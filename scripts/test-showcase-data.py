#!/usr/bin/env python3
"""Exit M5-2: a script resets the showcase to invented data, and no real resident's data stays in it.

The reset runs once, with its own functions, against a PostGIS container that this file starts and
removes. Before it, a member and an administrator with an address outside the invented domains are in
the showcase, with an issue, its photos, an email and lines in the logs, and beside it stands a copy of that database.

What stands in for the running showcase: `psql` runs inside the container, because a machine may have
none; the folders of the photo store are in that container too; Mailpit is a small web server; and the
start of the backend and its seed are the migrations and the members that scripts/dev-seed.py registers.
Every port, folder and container is this file's own, so development and a real showcase are never touched.

Needs Docker, git and PyYAML. Usage: python3 scripts/test-showcase-data.py
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import re
import socket
import subprocess
import sys
import tempfile
import threading
import time
import unittest
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from unittest import mock

import yaml

from console import services, showcase, showcase_mail, showcase_reset
from console.config import CONFIG

ROOT = Path(__file__).resolve().parent.parent
MIGRATIONS = ROOT / "backend/src/main/resources/db/migration"
UPLOADS = "backend/uploads"
ACCOUNTS = ROOT / "scripts/console/accounts.yaml"
COMPOSE = ROOT / "infrastructure/docker/docker-compose.yml"

CONTAINER = f"munserv-proof-m5-2-{uuid.uuid4().hex[:8]}"
START_SECONDS = 90
JOB_SECONDS = 180

DEMO = "munserv_demo"
# No real database has this name: the planted fault that drops it must be harmless if a killed run leaves it behind.
DEVELOPMENT = "munserv_proof_dev"
SECTOR = "550e8400-e29b-41d4-a716-446655440001"
RESIDENT = "someone@munserv-proof.test"
OFFICIAL = "official@munserv-proof.test"
TWICE_IN_DEMO = "twice-in-demo@munserv-proof.test"
TWICE_IN_DEVELOPMENT = "twice-in-development@munserv-proof.test"
TWICE_AFTER = "twice-after@munserv-proof.test"
RESIDENT_PHOTO = "resident-photo.jpg"
RESIDENT_ID = "aaaaaaaa-0000-4000-8000-000000000001"
RESIDENT_ROWS = f"""
INSERT INTO members (id, sector_id, email, email_hash, first_name, surname, address, registration_location)
VALUES ('{RESIDENT_ID}', '{SECTOR}', '{RESIDENT}', 'proof', 'Some', 'One', '1 Proof Street',
        ST_SetSRID(ST_MakePoint(27.98, -26.13), 4326)::geography);
INSERT INTO admins (id, sector_id, email, password_hash, display_name, role)
VALUES ('{RESIDENT_ID}', '{SECTOR}', '{OFFICIAL}', 'proof', 'Proof Official', 'sector_admin');
INSERT INTO issues (id, sector_id, reporter_id, type, location)
VALUES ('{RESIDENT_ID}', '{SECTOR}', '{RESIDENT_ID}', 'pothole',
        ST_SetSRID(ST_MakePoint(27.98, -26.13), 4326)::geography);
-- No column names: #408 renames the two that hold the photo, and their place stays.
INSERT INTO issue_photos
VALUES ('{RESIDENT_ID}', '{RESIDENT_ID}', '/{RESIDENT_PHOTO}', '/{RESIDENT_PHOTO}');
"""
RESIDENT_LINE = f"binding parameter: [Some One], [1 Proof Street], [{RESIDENT}]\n"
SHOWCASE_LOGS = ("demo-backend", "demo-web")
DEVELOPMENT_LOG = "backend"
RESIDENT_TABLES = ("members", "admins", "issues", "issue_photos")

# An address that is taken: the server quotes it in the error, and by default also in its own log.
TWICE = "INSERT INTO admins (email, password_hash, display_name, role) VALUES ('{0}', 'x', 'Twice', 'sector_admin');" * 2

ADDRESS = re.compile(r"[\w.%+-]*@[\w-]+(?:\.[\w-]+)+")


def run(*command: object, check: bool = True) -> str:
    result = subprocess.run([str(part) for part in command], capture_output=True, text=True, encoding="utf-8")
    if check and result.returncode != 0:
        raise RuntimeError(f"{command[0]} {command[1]}: {result.stderr.strip()}")
    return result.stdout


def in_container(*command: str, check: bool = True) -> str:
    return run("docker", "exec", CONTAINER, *command, check=check)


def psql(database: str, *arguments: str) -> str:
    return in_container("psql", "-U", "munserv", "-d", database, "-v", "ON_ERROR_STOP=1", "-q", "-tA", *arguments)


def refuse_twice(database: str, address: str) -> None:
    result = subprocess.run(["docker", "exec", CONTAINER, "psql", "-U", "munserv", "-d", database, "-c",
                             TWICE.format(address)], capture_output=True, text=True, encoding="utf-8")
    if address not in result.stderr:
        raise RuntimeError(f"{database} did not refuse an address that is taken: {result.stderr.strip()}")


def server_log() -> str:
    result = subprocess.run(["docker", "logs", CONTAINER], capture_output=True, text=True, encoding="utf-8")
    return result.stdout + result.stderr


def free_port() -> int:
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        return probe.getsockname()[1]


def migrate() -> None:
    """What Flyway does when the backend starts: every migration, once, in the order of its number."""
    if psql(DEMO, "-c", "SELECT to_regclass('public.pods')").strip():
        return
    names = sorted(path.name for path in MIGRATIONS.glob("V*.sql"))
    psql(DEMO, *[part for name in names for part in ("-f", f"/migration/{name}")])


# --- what the seed registers --------------------------------------------------------

class SeedBackend:
    """Answers scripts/dev-seed.py like a backend on which every step works. It keeps each member that
    the seed registers, and every address in any call, so that an account made in another way counts too."""
    registered: list[str] = []
    addresses: list[str] = []

    def __init__(self, *_: str) -> None:
        SeedBackend.registered, SeedBackend.addresses = [], []

    def call(self, _method: str, path: str, body: dict | None = None, token: str | None = None) -> tuple[int, dict]:
        self.addresses.extend(ADDRESS.findall(json.dumps(body)))
        if path == "/auth/register/web":
            self.registered.append(body["email"])
            return 201, {"memberId": "new"}
        if path == "/auth/member/login" and body["email"] not in self.registered:
            return 401, {}
        return 200, {"accessToken": "t", "tokens": {"accessToken": "t"}, "status": "active", "items": [{}],
                     "message": "Temporary password: once"}

    def expect(self, _status: int, method: str, path: str, body: dict | None = None, token: str | None = None) -> dict:
        return self.call(method, path, body, token)[1]


def run_seed() -> type[SeedBackend]:
    """The seed as showcase.seed_once() runs it: on the showcase's port, where it saves no AI key."""
    spec = importlib.util.spec_from_file_location("dev_seed", ROOT / "scripts/dev-seed.py")
    seed = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(seed)
    command = ["dev-seed.py", "--base-url", f"http://localhost:{CONFIG.showcase['backend_port']}"]
    with mock.patch.object(seed, "Api", SeedBackend), mock.patch.object(sys, "argv", command), \
            contextlib.redirect_stdout(io.StringIO()):
        if seed.main() != 0:
            raise RuntimeError("dev-seed.py did not finish")
    return SeedBackend


# --- the parts of a showcase that are not under test ----------------------------------

class Mailbox(ThreadingHTTPServer):
    """Mailpit's one call that the reset makes: DELETE /api/v1/messages."""

    def __init__(self) -> None:
        self.messages = [f"Welcome, {RESIDENT}"]
        super().__init__(("127.0.0.1", 0), MailboxHandler)


class MailboxHandler(BaseHTTPRequestHandler):
    def do_DELETE(self) -> None:
        if self.path == "/api/v1/messages":
            self.server.messages.clear()
        self.send_response(200)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def log_message(self, *_: object) -> None:
        pass


class Site:
    """The showcase's processes: a start migrates the database and opens the site's port."""

    def __init__(self, port: int) -> None:
        self.port = port
        self.listener: socket.socket | None = None

    def start(self, _main: Path, seed: bool = True) -> None:
        migrate()
        self.listener = socket.create_server(("127.0.0.1", self.port))

    def stop(self, _main: Path) -> None:
        if self.listener:
            self.listener.close()
            self.listener = None


def seed_members(_main: Path) -> bool:
    for number, address in enumerate(run_seed().registered):
        psql(DEMO, "-c", "INSERT INTO members (sector_id, email, email_hash, first_name, surname, address,"
                         f" registration_location) SELECT id, '{address}', 'seed-{number}', 'Seed', 'Member', 'Seed',"
                         f" center FROM sectors WHERE id = '{SECTOR}'")
    return True


def make_worktree(folder: Path) -> Path:
    """A linked worktree whose name ends in -demo, with the seed photos in git and a resident's photo beside them."""
    source, worktree = folder / "source", folder / "munserv-demo"
    (source / UPLOADS).mkdir(parents=True)
    (source / ".gitignore").write_bytes((ROOT / ".gitignore").read_bytes())
    (source / UPLOADS / "pothole-1.jpg").write_bytes(b"seed")
    run("git", "init", "-q", source)
    run("git", "-C", source, "add", "-f", ".")
    run("git", "-C", source, "-c", "user.name=proof", "-c", "user.email=proof@example.com", "-c",
        "commit.gpgsign=false", "commit", "-q", "-m", "seed")
    run("git", "-C", source, "worktree", "add", "-q", "--detach", worktree)
    (worktree / UPLOADS / RESIDENT_PHOTO).write_bytes(b"resident")
    return worktree


# --- what a showcase holds ------------------------------------------------------------

def resident_rows() -> dict[str, int]:
    """How many of the resident's rows each table of the showcase holds."""
    return {table: int(psql(DEMO, "-c", f"SELECT count(*) FROM {table} WHERE id = '{RESIDENT_ID}'"))
            for table in RESIDENT_TABLES}


def bucket(name: str) -> list[str]:
    return sorted(in_container("ls", f"/data/{name}").split())


def every_row(database: str) -> list[str]:
    """Every row as text, and nothing when the database is gone. pg_dump writes a new random key in
    its \\restrict lines each time."""
    dump = in_container("pg_dump", "-U", "munserv", "--data-only", database, check=False)
    return [line for line in dump.splitlines() if not line.startswith(("\\restrict", "\\unrestrict"))]


def finished(job: dict) -> dict:
    deadline = time.monotonic() + JOB_SECONDS
    while job["status"] == "running":
        if time.monotonic() > deadline:
            raise RuntimeError(f"the {job['kind']} did not end in {JOB_SECONDS} s")
        time.sleep(0.1)
    return job


class ShowcaseDataTest(unittest.TestCase):
    """One reset for all tests; each looks at what was there before it and what is there after it."""

    @classmethod
    def setUpClass(cls) -> None:
        cls.start_container()
        folder = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        cls.addClassCleanup(folder.cleanup)
        main = cls.main = Path(folder.name) / "main"
        main.mkdir()
        for name in (*SHOWCASE_LOGS, DEVELOPMENT_LOG):
            services.log_path(main, name).write_text(RESIDENT_LINE, encoding="utf-8")
        cls.worktree = make_worktree(Path(folder.name))
        cls.mailbox = Mailbox()
        cls.addClassCleanup(cls.mailbox.server_close)
        cls.addClassCleanup(cls.mailbox.shutdown)
        threading.Thread(target=cls.mailbox.serve_forever, daemon=True).start()
        cls.replace_surroundings(Path(folder.name))

        with open(main / "database.log", "w", encoding="utf-8") as log:
            if not showcase.ensure_database(log):
                raise RuntimeError("the showcase database was not made")
        migrate()
        psql(DEMO, "-c", RESIDENT_ROWS)
        psql("postgres", "-c", f"CREATE DATABASE {DEVELOPMENT} TEMPLATE {DEMO}")

        refuse_twice(DEMO, TWICE_IN_DEMO)
        refuse_twice(DEVELOPMENT, TWICE_IN_DEVELOPMENT)

        cls.before = cls.look()
        cls.check_before = finished(showcase_reset.start_check(main))
        cls.reset = finished(showcase_reset.start_reset(main))
        cls.after = cls.look()
        refuse_twice(DEMO, TWICE_AFTER)
        cls.server_log = server_log()
        cls.check_after = finished(showcase_reset.start_check(main))

    @classmethod
    def start_container(cls) -> None:
        image = yaml.safe_load(COMPOSE.read_text(encoding="utf-8"))["services"]["postgres"]["image"]
        cls.addClassCleanup(run, "docker", "rm", "-f", "-v", CONTAINER, check=False)
        run("docker", "run", "-d", "--name", CONTAINER, "--label", "munserv.proof=M5-2",
            "--tmpfs", "/var/lib/postgresql", "-e", "POSTGRES_USER=munserv", "-e", "POSTGRES_PASSWORD=proof", image)
        deadline = time.monotonic() + START_SECONDS
        # Over TCP: while the image sets itself up, its server answers on the socket only.
        while "accepting" not in in_container("pg_isready", "-h", "localhost", "-U", "munserv", check=False):
            if time.monotonic() > deadline:
                raise RuntimeError("PostGIS did not start")
            time.sleep(0.5)
        run("docker", "cp", MIGRATIONS, f"{CONTAINER}:/migration")
        run("docker", "cp", ROOT / UPLOADS, f"{CONTAINER}:/seed")
        in_container("sh", "-c", "for name in munserv-demo munserv-dev; do mkdir -p /data/$name"
                                 f" && cp /seed/pothole-1.jpg /data/$name/ && touch /data/$name/{RESIDENT_PHOTO}; done")

    @classmethod
    def replace_surroundings(cls, folder: Path) -> None:
        settings = {**CONFIG.showcase, "database": DEMO, "db_host": "localhost", "db_port": 5432, "db_user": "munserv",
                    "db_password": "proof", "checkout_dir": cls.worktree, "backend_port": free_port(),
                    "web_port": free_port(), "mail_auth_file": folder / "mail.auth",
                    "public_host_file": folder / "no-host", "photo_bucket": "munserv-demo", "photo_container": CONTAINER}
        site = Site(settings["web_port"])
        cls.addClassCleanup(site.stop, folder)
        psql_command = showcase.psql_base
        for owner, name, value in (
            (showcase, "cfg", lambda: settings),
            (showcase, "psql_base", lambda s: ["docker", "exec", "-e", "PGPASSWORD", CONTAINER, *psql_command(s)]),
            (showcase, "require_startable", lambda _names: folder),
            (showcase, "start", site.start),
            (showcase, "stop", site.stop),
            (showcase, "seed_once", seed_members),
            (showcase_mail, "ensure_running", lambda: None),
            (showcase_mail, "PORT", cls.mailbox.server_port),
        ):
            # Never undone: a reset that outlives its time-out must not reach the real functions. The file
            # runs in a process of its own, which ends that thread too.
            mock.patch.object(owner, name, value).start()

    @classmethod
    def look(cls) -> dict:
        return {"rows": resident_rows(), "bucket": bucket("munserv-demo"), "mail": list(cls.mailbox.messages),
                "logs": {path.stem: path.read_text(encoding="utf-8") for path in services.log_dir(cls.main).iterdir()},
                "disk": sorted(path.name for path in (cls.worktree / UPLOADS).iterdir()),
                "development rows": every_row(DEVELOPMENT), "development bucket": bucket("munserv-dev")}

    def test_a_reset_removes_a_resident_an_official_their_issue_and_its_photo_row(self) -> None:
        self.assertEqual(self.before["rows"], dict.fromkeys(RESIDENT_TABLES, 1))
        self.assertEqual(self.after["rows"], dict.fromkeys(RESIDENT_TABLES, 0), self.reset["message"])
        self.assertEqual(self.reset["status"], "success", self.reset["message"])

    def test_a_reset_leaves_only_the_seed_photos_in_the_bucket_and_on_disk(self) -> None:
        self.assertIn(RESIDENT_PHOTO, self.before["bucket"])
        self.assertIn(RESIDENT_PHOTO, self.before["disk"])
        seed_photos = run("git", "-C", ROOT, "ls-files", UPLOADS).split()
        self.assertEqual(self.after["bucket"], sorted(Path(photo).name for photo in seed_photos))
        self.assertEqual(self.after["disk"], ["pothole-1.jpg"])

    def test_a_reset_empties_the_mailbox(self) -> None:
        self.assertEqual(self.before["mail"], [f"Welcome, {RESIDENT}"])
        self.assertEqual(self.after["mail"], [])

    def test_a_reset_empties_the_logs_of_the_showcase_and_no_other_log(self) -> None:
        for name in SHOWCASE_LOGS:
            self.assertEqual(self.before["logs"][name], RESIDENT_LINE)
        others = {name: text for name, text in self.after["logs"].items() if name != DEVELOPMENT_LOG}
        for trace in ("Some One", "1 Proof Street", RESIDENT):
            self.assertEqual([name for name, text in others.items() if trace in text], [])
        self.assertEqual(self.after["logs"][DEVELOPMENT_LOG], RESIDENT_LINE)

    def test_the_log_of_the_database_server_quotes_no_row_of_the_showcase(self) -> None:
        self.assertIn(TWICE_IN_DEVELOPMENT, self.server_log)
        self.assertNotIn(TWICE_IN_DEMO, self.server_log)
        self.assertNotIn(TWICE_AFTER, self.server_log)

    def test_the_people_check_fails_before_the_reset_and_passes_after_it(self) -> None:
        self.assertEqual(self.check_before["status"], "failed", self.check_before["message"])
        self.assertRegex(self.check_before["message"], r"2 of \d+ email addresses may belong to a real person")
        self.assertEqual(self.check_after["status"], "success", self.check_after["message"])
        self.assertRegex(self.check_after["message"], r"all [1-9]\d* email addresses are invented")

    def test_a_reset_leaves_every_row_and_photo_of_development(self) -> None:
        self.assertTrue(any(RESIDENT in row for row in self.before["development rows"]))
        self.assertTrue(self.after["development rows"] == self.before["development rows"],
                        f"{len(self.before['development rows'])} lines before the reset, "
                        f"{len(self.after['development rows'])} after it")
        self.assertEqual(self.after["development bucket"], self.before["development bucket"])

    def test_every_address_in_the_accounts_the_migrations_and_the_seed_is_invented(self) -> None:
        migrations = "\n".join(path.read_text(encoding="utf-8") for path in MIGRATIONS.glob("V*.sql"))
        sources = {"accounts.yaml": ADDRESS.findall(ACCOUNTS.read_text(encoding="utf-8")),
                   "the migrations": ADDRESS.findall(migrations), "dev-seed.py": run_seed().addresses}
        for source, addresses in sources.items():
            with self.subTest(source):
                self.assertTrue(addresses)
                self.assertEqual([a for a in addresses if not showcase_reset.is_invented(a)], [])
        self.assertFalse(showcase_reset.is_invented(RESIDENT))


if __name__ == "__main__":
    unittest.main()
