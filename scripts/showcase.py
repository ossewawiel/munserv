#!/usr/bin/env python3
"""Start and stop the whole showcase with one command, without systemd. Made for the owner's PC (WSL).

`start` keeps this terminal: it runs the factory console, the showcase's containers, its backend and
its site, builds what is not built yet, prints the links, and waits. Ctrl-C there, or `stop` from
another terminal, ends all of it. The photo store stays, because development uses it too. `stop` also
ends a showcase that the TUI started, or one whose start command was killed.

Usage: scripts/showcase.py start [--update] [--phones]
       scripts/showcase.py stop
  --update   move to the newest master and build it first
  --phones   also open the tunnel (infrastructure/docs/demo-vpn.md)
Env:   CONSOLE_PORT (default 3999)
Exit:  0 when it ended because somebody stopped it, 1 when a step failed (the message names it)
"""
from __future__ import annotations

import argparse
import fcntl
import os
import signal
import subprocess
import sys
import time
from collections.abc import Callable
from pathlib import Path
from typing import IO

sys.path.insert(0, str(Path(__file__).resolve().parent))
from console.remote import on_wsl  # noqa: E402
from tui.api import ConsoleApi, ConsoleError  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
COMPOSE_DIR = ROOT / "infrastructure" / "docker"
RELAY = "tunnel-relay"  # Linux only, see docker-compose.yml
CONTAINERS = ("tunnel", "tunnel-door", RELAY, "mailpit-demo", "showcase-db")
SERVICES = ("demo-backend", "demo-web")
CONSOLE_MODULE = "scripts.console"
START_PID = "pid"
CONSOLE_PID = "console-pid"
CONSOLE_WAIT_SECONDS = 60
UP_WAIT_SECONDS = 180
BUILD_WAIT_SECONDS = 3600  # the first build of the app downloads its libraries
STOP_WAIT_SECONDS = 60
POLL_SECONDS = 2


class StepFailed(Exception):
    """A step of the start did not work; the message says which and why."""


def state_dir() -> Path:
    home = Path(os.environ.get("XDG_STATE_HOME") or Path.home() / ".local" / "state")
    return home / "munserv-showcase"


def config_dir() -> Path:
    return Path.home() / ".config" / "munserv"


def tool_path() -> str:
    """mise's shims choose node, pnpm and flutter by the mise.local.toml of the checkout."""
    home = Path.home()
    return os.pathsep.join([str(home / ".local/share/mise/shims"), str(home / ".local/bin"), os.environ.get("PATH", "")])


def compose_env() -> dict:
    """The tunnel reads its token as this user, because nobody else can."""
    return {**os.environ, "TUNNEL_UID": str(os.getuid()), "TUNNEL_GID": str(os.getgid())}


def compose(*args: str) -> subprocess.CompletedProcess:
    command = ["docker", "compose", "--profile", "showcase", "--profile", "tunnel", *args]
    return subprocess.run(command, cwd=COMPOSE_DIR, env=compose_env(), text=True, capture_output=True)


def running_pid(pid_file: Path, program: bytes) -> int | None:
    """The process in this file, or None. A pid that now belongs to another program does not count."""
    try:
        pid = int(pid_file.read_text(encoding="utf-8"))
        command = Path(f"/proc/{pid}/cmdline").read_bytes()
    except (OSError, ValueError):
        return None
    return pid if program in command else None


def wait_until(done: Callable[[], bool], seconds: int, step: str, console: subprocess.Popen | None = None) -> None:
    deadline = time.monotonic() + seconds
    while not done():
        if console is not None and console.poll() is not None:
            raise StepFailed(f"{step}: the console ended, see {state_dir() / 'console.log'}")
        if time.monotonic() > deadline:
            raise StepFailed(f"{step}: not done after {seconds} seconds")
        time.sleep(POLL_SECONDS)


def answers(api: ConsoleApi) -> bool:
    try:
        api.state()
    except ConsoleError:
        return False
    return True


def build(api: ConsoleApi, console: subprocess.Popen) -> None:
    api.showcase_build()
    wait_until(lambda: (job := api.showcase_job("build")) is not None and job.status != "running",
               BUILD_WAIT_SECONDS, "build", console)
    job = api.showcase_job("build")
    if job is None or job.status != "success":
        raise StepFailed(f"build: {job.message if job else 'the console lost it'}. The log: {demo_log(api, 'demo-build')}")


def demo_log(api: ConsoleApi, name: str) -> str:
    return "\n".join(api.log(name).splitlines()[-8:])


def is_up(api: ConsoleApi) -> bool:
    services = {service.name: service for service in api.state().services}
    ended = [name for name in SERVICES if services[name].exit_code is not None and not services[name].up]
    if ended:
        raise StepFailed(f"{ended[0]} ended: {demo_log(api, ended[0])}")
    return all(services[name].up for name in SERVICES)


def bring_up(api: ConsoleApi, console: subprocess.Popen, update: bool, phones: bool) -> None:
    wait_until(lambda: answers(api), CONSOLE_WAIT_SECONDS, "console", console)
    showcase = api.state().showcase
    built = showcase is not None and showcase.exists and showcase.built_sha == showcase.sha
    if update or not built:
        # The console builds the newest master only, so a build always starts with an update.
        print(f"showcase: {api.showcase_update()}", flush=True)
        print("showcase: building; the first time takes a quarter of an hour", flush=True)
        build(api, console)
    print(f"showcase: {api.showcase_start()}", flush=True)
    wait_until(lambda: is_up(api), UP_WAIT_SECONDS, "start", console)
    if phones:
        open_tunnel()


def open_tunnel() -> None:
    if not (config_dir() / "tunnel-token").is_file():
        raise StepFailed("phones: there is no tunnel yet, see infrastructure/docs/demo-vpn.md")
    result = compose("up", "-d", "tunnel", *([] if on_wsl() else [RELAY]))
    if result.returncode != 0:
        raise StepFailed(f"phones: {result.stderr.strip()}")


def print_links(api: ConsoleApi) -> None:
    # On this PC the showcase answers on localhost; its public name exists only on phones.
    print("\nThe showcase runs.\n  Site:  http://localhost:4000")
    remote = api.remote()
    if "app" in remote.showcase_urls:
        print(f"  App:   {remote.showcase_urls['app']} (on a phone that joined)")
    if remote.showcase_mail.get("user"):
        print(f"  Mail:  http://localhost:8027, {remote.showcase_mail['user']} / {remote.showcase_mail['password']}")
    print("Leave this window open, and the PC awake. Ctrl-C stops everything.", flush=True)


def end_console(console: subprocess.Popen) -> bool:
    """The console ends the backend and the site itself. A build that still runs is in its process group."""
    clean = True
    if console.poll() is None:
        console.terminate()
        try:
            console.wait(STOP_WAIT_SECONDS)
        except subprocess.TimeoutExpired:
            console.kill()
            print("showcase: the console hung; the backend or the site may still run", file=sys.stderr)
            clean = False
    end_group(console.pid)
    return clean


def end_group(console_pid: int) -> None:
    try:
        os.killpg(console_pid, signal.SIGTERM)
    except ProcessLookupError:
        pass  # nothing was left


def stop_containers() -> bool:
    result = compose("stop", *CONTAINERS)
    if result.returncode != 0:
        print(f"showcase: the containers did not stop: {result.stderr.strip()}", file=sys.stderr)
    return result.returncode == 0


def interrupt(signum, frame):  # noqa: ARG001 - signal handler signature
    raise KeyboardInterrupt


def hold(lock: IO[str]) -> bool:
    """One start at a time. The lock ends with this process, whatever ends it."""
    try:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except BlockingIOError:
        return False
    return True


def start(update: bool, phones: bool, port: int) -> int:
    folder = state_dir()
    folder.mkdir(mode=0o700, parents=True, exist_ok=True)
    with open(folder / "lock", "w", encoding="utf-8") as lock:
        if not hold(lock):
            print("showcase: it runs already; scripts/showcase.py stop ends it", file=sys.stderr)
            return 1
        signal.signal(signal.SIGTERM, interrupt)
        signal.signal(signal.SIGHUP, interrupt)  # the window was closed
        return run(ConsoleApi(f"http://localhost:{port}"), update, phones, port)


def run(api: ConsoleApi, update: bool, phones: bool, port: int) -> int:
    pid_file, console_pid_file = state_dir() / START_PID, state_dir() / CONSOLE_PID
    console, ours, ended = None, False, True
    code = 1
    try:
        pid_file.write_text(str(os.getpid()), encoding="utf-8")
        if api.is_listening():
            raise StepFailed(f"a console already runs on port {port}; close it, or run scripts/showcase.py stop")
        ours = True
        # The log holds the console's link with its token, so only the owner may read it.
        with open(os.open(state_dir() / "console.log", os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w") as log:
            console = subprocess.Popen([sys.executable, "-m", CONSOLE_MODULE, "--local", "--port", str(port)],
                                       cwd=ROOT, env={**os.environ, "PATH": tool_path()}, stdout=log,
                                       stderr=subprocess.STDOUT, start_new_session=True)
        console_pid_file.write_text(str(console.pid), encoding="utf-8")
        bring_up(api, console, update, phones)
        print_links(api)
        console.wait()
        print("showcase: the console ended by itself", file=sys.stderr)
    except (StepFailed, ConsoleError) as err:
        print(f"showcase: {err}", file=sys.stderr)
    except KeyboardInterrupt:
        code = 0
        print("showcase: stopping", flush=True)
    finally:
        # A second Ctrl-C must not leave half of it behind.
        for name in (signal.SIGINT, signal.SIGTERM, signal.SIGHUP):
            signal.signal(name, signal.SIG_IGN)
        if ours:
            try:
                ended = console is None or end_console(console)
            finally:
                ended = stop_containers() and ended
            console_pid_file.unlink(missing_ok=True)
        pid_file.unlink(missing_ok=True)
    return code if ended else 1


def signal_and_wait(pid: int, pid_file: Path, program: bytes, seconds: int) -> None:
    try:
        os.kill(pid, signal.SIGTERM)
    except ProcessLookupError:
        return  # it ended in the meantime
    wait_until(lambda: running_pid(pid_file, program) is None, seconds, "stop")


def end_programs(api: ConsoleApi) -> None:
    """The start command when it runs; else the console that a killed one left; else the showcase of
    a console that somebody else started, such as the TUI."""
    start_pid_file, console_pid_file = state_dir() / START_PID, state_dir() / CONSOLE_PID
    started = running_pid(start_pid_file, b"showcase.py")
    orphan = running_pid(console_pid_file, CONSOLE_MODULE.encode())
    if started is not None:
        signal_and_wait(started, start_pid_file, b"showcase.py", 2 * STOP_WAIT_SECONDS)
    elif orphan is not None:
        signal_and_wait(orphan, console_pid_file, CONSOLE_MODULE.encode(), STOP_WAIT_SECONDS)
        end_group(orphan)
    elif api.is_listening():
        print(f"showcase: {api.showcase_stop()}")


def stop(port: int) -> int:
    ended = closed = False
    try:
        end_programs(ConsoleApi(f"http://localhost:{port}"))
        ended = True
    except (StepFailed, ConsoleError) as err:
        print(f"showcase: {err}", file=sys.stderr)
    finally:
        closed = stop_containers()  # whatever went wrong before: the tunnel closes
    if not (ended and closed):
        return 1
    print("showcase: stopped")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Start or stop the showcase.")
    commands = parser.add_subparsers(dest="command", required=True)
    start_parser = commands.add_parser("start")
    start_parser.add_argument("--update", action="store_true", help="move to the newest master and build it first")
    start_parser.add_argument("--phones", action="store_true", help="also open the tunnel for phones")
    commands.add_parser("stop")
    args = parser.parse_args(argv)
    port = int(os.environ.get("CONSOLE_PORT", "3999"))
    if args.command == "stop":
        return stop(port)
    return start(args.update, args.phones, port)


if __name__ == "__main__":
    sys.exit(main())
