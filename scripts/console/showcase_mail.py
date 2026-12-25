"""The showcase's own mail catcher: a Mailpit apart from development's, with a password on its page.

The password is made on the first start and lives in one file that only the owner can read. It is not
in a command line, not in a log, and not in an answer to anyone but this machine. The page itself is
published on localhost only; from outside it is reached through the tunnel's door (demo-vpn.md).
"""
from __future__ import annotations

import base64
import os
import secrets
import time
import urllib.error
import urllib.request
from pathlib import Path

from . import showcase
from .config import ROOT
from .gitops import ApiError, CommandError, run_captured

USER = "demo"
# Not a setting: a reset deletes every message behind this port, and development's mail is on 8026.
PORT = 8027
CONTAINER_SERVICE = "mailpit-demo"
COMPOSE_DIR = ROOT / "infrastructure" / "docker"
PASSWORD_BYTES = 8
AUTH_FILE_MODE = 0o600
AUTH_DIR_MODE = 0o700
READY_WAIT_SECONDS = 30
READY_POLL_SECONDS = 1
REQUEST_TIMEOUT_SECONDS = 10


def _auth_file() -> Path:
    return showcase.cfg()["mail_auth_file"]


def base_url() -> str:
    return f"http://localhost:{PORT}"


def read_auth() -> str:
    """`name:password`, or an empty string before the first start."""
    path = _auth_file()
    if not path.is_file():
        return ""
    auth = path.read_text(encoding="utf-8").strip()
    name, _, password = auth.partition(":")
    if not name or not password or len(auth.splitlines()) != 1:
        raise ApiError(f"{path} must hold one line, name:password. Delete it to get a new password", 409)
    return auth


def ensure_auth() -> str:
    """The name and password of the page, made (0600) when there are none."""
    auth = read_auth()
    if auth:
        return auth
    path = _auth_file()
    path.parent.mkdir(mode=AUTH_DIR_MODE, parents=True, exist_ok=True)
    auth = f"{USER}:{secrets.token_hex(PASSWORD_BYTES)}"
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, AUTH_FILE_MODE)
    with os.fdopen(fd, "w", encoding="utf-8") as f:
        f.write(f"{auth}\n")
    return auth


def ensure_running() -> None:
    # A running Mailpit keeps the password it started with, so a new file needs a new container.
    renew = [] if read_auth() else ["--force-recreate"]
    ensure_auth()
    try:
        run_captured(["env", f"DEMO_MAIL_AUTH_FILE={_auth_file()}", "docker", "compose", "--profile", "showcase",
                      "up", "-d", *renew, CONTAINER_SERVICE], cwd=COMPOSE_DIR)
    except CommandError as e:
        raise ApiError(f"The showcase's mail catcher did not start: {e}", 409) from e


def empty() -> None:
    """Deletes every message. Mailpit needs a moment after its start, so a refused call is tried again."""
    token = base64.b64encode(ensure_auth().encode()).decode()
    request = urllib.request.Request(f"{base_url()}/api/v1/messages", method="DELETE",
                                     headers={"Authorization": f"Basic {token}"})
    deadline = time.monotonic() + READY_WAIT_SECONDS
    while True:
        try:
            with urllib.request.urlopen(request, timeout=REQUEST_TIMEOUT_SECONDS):
                return
        except urllib.error.HTTPError:
            raise
        except OSError:
            if time.monotonic() > deadline:
                raise
        time.sleep(READY_POLL_SECONDS)


def link(local_caller: bool) -> dict:
    """Where the page is, and for a caller on this machine also how to log in."""
    host = showcase.vpn_host() or "localhost"
    result = {"url": f"http://{host}:{PORT}"}
    auth = read_auth() if local_caller else ""
    if auth:
        result["user"], _, result["password"] = auth.partition(":")
    return result
