"""The showcase stack: a second, independent run of origin/master for demos, beside the dev stack.

It has its own detached git worktree (default `../munserv-demo`, tracking only origin/master), its
own database server (`showcase-db`), a backend started with `java -jar` under the `demo`
profile, and the web app built with `pnpm build` and served by `vite preview`. The dev services
and the eyeball checkout are untouched. Four actions: update (move the worktree to origin/master),
build (database, bootJar, web build; a job whose log is the `demo-build` log), start and stop.

Processes are tracked by services.py under the names in SERVICES, with their logs in the console's
main checkout, so `/api/log`, the health dots and the TUI work for them like for any service.
"""
from __future__ import annotations

import os
import re
import shlex
import shutil
import subprocess
import sys
import threading
import time
from pathlib import Path

from . import demo_input, network, remote, services, showcase_mail
from .config import CONFIG, ROOT
from .gitops import ApiError, CommandError, copy_local_files, current_sha, is_worktree, run_captured

BACKEND = "demo-backend"
WEB = "demo-web"
BUILD_LOG = "demo-build"
SERVICES = (BACKEND, WEB)
DATABASE_SERVICE = "showcase-db"
PHOTO_SERVICE = "photo-store"
JOB_SERVICE = "demo"
RESET_KIND = "reset"
BEHIND_MESSAGE = "Update the showcase first: it is behind origin/master"

BRANCH = "master"
SEED_SCRIPT = ROOT / "scripts" / "dev-seed.py"
SEED_WAIT_SECONDS = 240
SEED_POLL_SECONDS = 2
SEED_ATTEMPTS = 3  # the first mail after a cold start can exceed the SMTP timeout; the seed is idempotent
DB_STEP_TIMEOUT_SECONDS = 60
_DB_NAME_RE = re.compile(r"^[a-z_][a-z0-9_]*$")
_HOST_RE = re.compile(r"[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+")
APK_NAME = "munserv-demo.apk"
_log_lock = threading.Lock()


def cfg() -> dict:
    return CONFIG.showcase


def checkout() -> Path:
    return cfg()["checkout_dir"]


def vpn_host() -> str:
    """The showcase's name on the VPN (infrastructure/docs/demo-vpn.md), or an empty string. It comes
    from a file of the owner's user, because a machine without a tunnel has no such name."""
    path = cfg()["public_host_file"]
    name = path.read_text(encoding="utf-8").strip().lower() if path.is_file() else ""
    if name and not _HOST_RE.fullmatch(name):
        raise ApiError(f"{path} does not hold a host name such as showcase.munserv.internal", 409)
    return name


def public_host() -> str:
    """What a visitor's browser and phone call the showcase."""
    return vpn_host() or remote.host()


def owns(name: str) -> bool:
    return name in SERVICES


def runs_here() -> bool:
    """This console holds the showcase: its programs, or a build or a reset."""
    return any(services.process_status(n)["running"] for n in SERVICES) or any(
        j["service"] == JOB_SERVICE for j in services.jobs_snapshot() if j["status"] == "running")


def is_up() -> bool:
    """A showcase runs on this machine, from this console or from another one."""
    return runs_here() or services.health_ok(f"http://localhost:{cfg()['backend_port']}/actuator/health/liveness")


def state_file(name: str) -> Path:
    return services.state_dir(checkout()) / name


def read_state(name: str) -> str:
    path = state_file(name)
    return path.read_text(encoding="utf-8").strip() if path.exists() else ""


# --- update ------------------------------------------------------------------

def update() -> str:
    """Create the worktree on first use, then move it to the latest origin/master. Returns the
    short SHA it now sits on."""
    directory = checkout()
    directory.parent.mkdir(parents=True, exist_ok=True)
    if is_worktree(directory):
        run_captured(["git", "-C", str(directory), "fetch", "origin", BRANCH], cwd=ROOT)
        run_captured(["git", "-C", str(directory), "checkout", "--detach", f"origin/{BRANCH}"], cwd=ROOT)
    else:
        run_captured(["git", "-C", str(ROOT), "fetch", "origin", BRANCH], cwd=ROOT)
        run_captured(["git", "-C", str(ROOT), "worktree", "add", "--detach", str(directory), f"origin/{BRANCH}"],
                     cwd=ROOT)
    copy_local_files(directory)
    return current_sha(directory)


# --- build -------------------------------------------------------------------

def psql_base(settings: dict) -> list[str]:
    """Over TCP with the dev credentials, so no docker access is needed."""
    return ["psql", "-h", settings["db_host"], "-p", str(settings["db_port"]), "-U", settings["db_user"],
            "-v", "ON_ERROR_STOP=1"]


def psql_env(settings: dict) -> dict:
    return {**os.environ, "PGPASSWORD": settings["db_password"]}


def database_commands(settings: dict) -> list[list[str]]:
    """The psql invocations that make the showcase database exist with the extensions Flyway needs. The
    server's log is not emptied by a reset, and an error there quotes the values of a row. So this database writes no errors to it: the backend's own log has them."""
    name = settings["database"]
    if not _DB_NAME_RE.match(name):
        raise ApiError(f"invalid showcase database name: {name!r}", 400)
    base = psql_base(settings)
    return [
        base + ["-d", "postgres", "-tAc", f"SELECT 1 FROM pg_database WHERE datname = '{name}'"],
        base + ["-d", "postgres", "-c", f"CREATE DATABASE {name}"],
        base + ["-d", name, "-c", 'CREATE EXTENSION IF NOT EXISTS postgis; CREATE EXTENSION IF NOT EXISTS "uuid-ossp"',
                "-c", f"ALTER DATABASE {name} SET log_min_messages = fatal"],
    ]


def ensure_stores() -> None:
    """The showcase's own database server, and the photo store that it shares with development."""
    up = ["docker", "compose", "--profile", "showcase", "up", "-d", "--wait"]
    try:
        run_captured([*up, DATABASE_SERVICE], cwd=showcase_mail.COMPOSE_DIR)
        # Development may be using it, started from another checkout: leave a running one as it is.
        run_captured([*up, "--no-recreate", PHOTO_SERVICE], cwd=showcase_mail.COMPOSE_DIR)
    except CommandError as e:
        raise ApiError(f"The showcase's database or the photo store did not start: {e}", 409) from e


def ensure_database(logf) -> bool:
    settings = cfg()
    probe, create, extensions = database_commands(settings)
    env = psql_env(settings)

    def run(command: list[str], capture: bool = False) -> subprocess.CompletedProcess:
        return subprocess.run(command, env=env, text=True, timeout=DB_STEP_TIMEOUT_SECONDS,
                              stdout=subprocess.PIPE if capture else logf, stderr=subprocess.STDOUT)

    exists = run(probe, capture=True)
    if exists.returncode != 0:
        logf.write(exists.stdout or "")
        return False
    if not exists.stdout.strip():
        logf.write(f"creating database {settings['database']}\n")
        if run(create).returncode != 0:
            return False
    return run(extensions).returncode == 0


def web_build_env() -> dict:
    """The build bakes a relative API URL; `vite preview` proxies it to the showcase backend. It
    also bakes the quick-login input, so the showcase site offers the dev accounts."""
    return {**os.environ, "VITE_API_URL": "/api/v1", "VITE_DEMO_ACCOUNTS": demo_input.web_value()}


def apk_command(host: str) -> list[str]:
    """A debug build, because that is the one CI builds on every change."""
    return ["flutter", "build", "apk", "--debug", f"--dart-define=API_HOST={host}",
            f"--dart-define=API_PORT={cfg()['backend_port']}", demo_input.DART_DEFINE]


def _run_build(job_id: str, main: Path) -> None:
    directory = checkout()
    try:
        with open(services.log_path(main, BUILD_LOG), "a", encoding="utf-8") as logf:
            def say(text: str) -> None:
                logf.write(f"\n=== {text} ({time.strftime('%H:%M:%S')}) ===\n")
                logf.flush()

            def step(title: str, command: list[str], cwd: Path, env: dict | None = None) -> bool:
                say(title)
                return subprocess.run(command, cwd=cwd, env=env, stdout=logf, stderr=subprocess.STDOUT).returncode == 0

            logf.write(f"\n--- showcase build {time.strftime('%Y-%m-%d %H:%M:%S')} ---\n")
            if not is_worktree(directory):
                say("update: no worktree yet")
                update()
            # Until this build ends well, nothing counts as built: a broken one leaves half of each part.
            state_file("built-sha").unlink(missing_ok=True)
            say(f"building {current_sha(directory)}")
            say("database")
            ensure_stores()
            ok = ensure_database(logf)
            ok = ok and step("backend: bootJar", ["./gradlew", "bootJar"], directory / "backend")
            ok = ok and step("web: install", ["pnpm", "install", "--frozen-lockfile"], directory / "web")
            env = web_build_env()
            say(f"web: quick login with {demo_input.count(env['VITE_DEMO_ACCOUNTS'])} accounts")
            ok = ok and step("web: build", ["pnpm", "build"], directory / "web", env)
            host = vpn_host()
            if ok and not host:
                say("app: skipped, the showcase has no name on the VPN")
            elif ok and not shutil.which("flutter"):
                say("app: skipped, flutter is not on the path")
            elif ok:
                demo_input.write_mobile_file(directory / "mobile")
                ok = step("app: packages", ["flutter", "pub", "get"], directory / "mobile")
                ok = ok and step(f"app: build for {host}", apk_command(host), directory / "mobile")
                if ok:
                    shutil.copyfile(directory / "mobile/build/app/outputs/flutter-apk/app-debug.apk",
                                    directory / "web/dist" / APK_NAME)
            if not ok:
                say("FAILED")
                services.finish_job(job_id, "failed", "see the demo-build log")
                return
            state_file("built-sha").write_text(current_sha(directory), encoding="utf-8")
            say("done")
            services.finish_job(job_id, "success", f"built {current_sha(directory)}")
    except Exception as e:  # noqa: BLE001 - a job must never crash the server thread
        services.finish_job(job_id, "failed", str(e))


def behind_master() -> bool:
    """True when the worktree's HEAD is not origin/master. The worktree shares the main repo's refs,
    so one fetch there covers both."""
    run_captured(["git", "-C", str(ROOT), "fetch", "origin", BRANCH], cwd=ROOT)
    head = run_captured(["git", "-C", str(checkout()), "rev-parse", "HEAD"], cwd=ROOT).stdout.strip()
    tip = run_captured(["git", "-C", str(ROOT), "rev-parse", f"origin/{BRANCH}"], cwd=ROOT).stdout.strip()
    return head != tip


def claim_job(kind: str) -> tuple[dict, bool]:
    """Build, reset and check exclude each other. A second request for the same one gets the job that
    runs; a request for another one is refused."""
    job, claimed = services.claim_job(JOB_SERVICE, kind)
    if not claimed and job["kind"] != kind:
        raise ApiError(f"The showcase is busy: a {job['kind']} is running", 409)
    return job, claimed


def refuse_while_resetting() -> None:
    """For the requests that would pull the showcase away under a reset."""
    if services.running_job(JOB_SERVICE, RESET_KIND):
        raise ApiError("The showcase is busy: a reset is running", 409)


def start_build(main: Path) -> dict:
    existing = services.running_job(JOB_SERVICE, "build")
    if existing:
        return existing
    if is_worktree(checkout()):
        try:
            behind = behind_master()
        except CommandError as e:
            raise ApiError(str(e), 409) from e
        if behind:
            raise ApiError(BEHIND_MESSAGE, 409)
    job, claimed = claim_job("build")
    if claimed:
        threading.Thread(target=_run_build, args=(job["id"], main), daemon=True).start()
    return job


# --- start and stop ----------------------------------------------------------

def built_jar() -> Path | None:
    libs = checkout() / "backend" / "build" / "libs"
    jars = sorted(p for p in libs.glob("*.jar") if not p.name.endswith("-plain.jar")) if libs.is_dir() else []
    return jars[-1] if jars else None


def backend_command(jar: Path) -> str:
    # The welcome mail links to the app. Only a showcase with a name on the VPN has one to offer.
    app_link = f"MUNSERV_APP_DOWNLOAD_URL=http://{vpn_host()}:{cfg()['web_port']}/{APK_NAME} " if vpn_host() else ""
    hosts = dict.fromkeys(("localhost", "127.0.0.1", remote.host(), remote.hostname(), public_host()))
    origins = shlex.quote(",".join(f"http://{host}:*" for host in hosts))
    # In local mode only this machine reaches it; a phone comes in through the tunnel's door.
    address = "" if remote.enabled() else "SERVER_ADDRESS=127.0.0.1 "
    return (f"{address}"
            # The real AI service, with a key that the owner saves (infrastructure/ai.md). Nobody here is real.
            """AI_KEY_SECRET="$(sed -n 's/^AI_KEY_SECRET=//p' "$HOME/.config/munserv/ai.env" 2>/dev/null)" """
            "AI_INVENTED_DATA_ONLY=true "
            'FCM_SERVICE_ACCOUNT_FILE="$HOME/.config/munserv/firebase-service-account.json" '
            f"CORS_ALLOWED_ORIGIN_PATTERNS={origins} "
            f"MUNSERV_APP_ADMIN_PORTAL_URL=http://{public_host()}:{cfg()['web_port']} "
            f"{app_link}"
            f"PUBLIC_BASE_URL=http://{public_host()}:{cfg()['backend_port']} "
            # The local profile logs the values of every query, and visitors type their own names here.
            "LOGGING_LEVEL_ORG_HIBERNATE_ORM_JDBC_BIND=INFO "
            f"SPRING_PROFILES_ACTIVE=local,mailpit,demo java -jar {shlex.quote(str(jar))}")


def web_command() -> str:
    return (f"PREVIEW_API_TARGET=http://localhost:{cfg()['backend_port']} "
            f"__VITE_ADDITIONAL_SERVER_ALLOWED_HOSTS={vpn_host() or remote.hostname()} "
            f"pnpm exec vite preview --host {remote.listen_address() if remote.enabled() else '127.0.0.1'} --port {cfg()['web_port']} --strictPort")


def require_startable(names: tuple[str, ...]) -> Path:
    """The jar to run, or the reason why the showcase cannot start."""
    jar = built_jar()
    if jar is None or not (checkout() / "web" / "dist").is_dir():
        raise ApiError("Build the showcase first", 409)
    if BACKEND in names:
        ensure_stores()
    return jar


def start(main: Path, names: tuple[str, ...] = SERVICES, seed: bool = True) -> list[str]:
    jar = require_startable(names)
    messages = []
    if BACKEND in names:
        showcase_mail.ensure_running()
        messages.append(services.start_tracked_process(BACKEND, main, backend_command(jar), checkout() / "backend"))
        if seed:
            threading.Thread(target=seed_once, args=(main,), daemon=True).start()
    if WEB in names:
        messages.append(services.start_tracked_process(WEB, main, web_command(), checkout() / "web"))
    return messages


def stop(main: Path) -> list[str]:
    return [services.stop_service(name, main) for name in SERVICES]


def seed_once(main: Path) -> bool:
    """After the first start, create the dev accounts through the API, and say whether they are
    there. A marker file records success, so later starts skip it; dev-seed.py is idempotent anyway."""
    if state_file("seeded").exists():
        return True
    env = {**os.environ, "MAILPIT_AUTH": showcase_mail.ensure_auth()}
    health = f"http://localhost:{cfg()['backend_port']}/actuator/health/liveness"
    deadline = time.monotonic() + SEED_WAIT_SECONDS
    while time.monotonic() < deadline:
        if services.health_ok(health):
            break
        time.sleep(SEED_POLL_SECONDS)
    else:
        return False
    command = [sys.executable, str(SEED_SCRIPT), "--base-url", f"http://localhost:{cfg()['backend_port']}",
               "--mailpit-url", showcase_mail.base_url()]
    for attempt in range(1, SEED_ATTEMPTS + 1):
        with _log_lock, open(services.log_path(main, BACKEND), "a", encoding="utf-8") as logf:
            logf.write(f"\n--- dev-seed (attempt {attempt}) ---\n")
            logf.flush()
            result = subprocess.run(command, cwd=ROOT, env=env, stdout=logf, stderr=subprocess.STDOUT)
        if result.returncode == 0:
            state_file("seeded").write_text("ok", encoding="utf-8")
            return True
    return False


# --- what the state and remote endpoints report ------------------------------

def master_sha() -> str:
    try:
        return run_captured(["git", "-C", str(ROOT), "rev-parse", "--short", f"origin/{BRANCH}"], cwd=ROOT).stdout.strip()
    except CommandError:
        return ""


def snapshot() -> dict:
    directory = checkout()
    exists = is_worktree(directory)
    return {"path": str(directory), "exists": exists, "sha": current_sha(directory) if exists else "",
            "built_sha": read_state("built-sha") if exists else "", "master_sha": master_sha(),
            "seeded": exists and state_file("seeded").exists()}


def ports() -> list[int]:
    return [cfg()["web_port"], cfg()["backend_port"]]


def remote_block(local_caller: bool = False) -> dict:
    """Links for the showcase, its mail page (with the login for a caller on this machine only), and the one firewall command that opens its two ports."""
    base = public_host()
    active = network.detect_active_firewall()
    subnet = network.lan_subnet(network.lan_ip() or "")
    site = f"http://{base}:{cfg()['web_port']}"
    app = {"app": f"{site}/{APK_NAME}"} if (checkout() / "web" / "dist" / APK_NAME).is_file() else {}
    return {"urls": {"web": site, **app,
                     "swagger": f"http://{base}:{cfg()['backend_port']}{CONFIG.remote['swagger_path']}"},
            "mail": showcase_mail.link(local_caller),
            "firewall": {"command": network.firewall_remedy_for_ports(active, ports(), subnet) if remote.enabled() else ""}}
