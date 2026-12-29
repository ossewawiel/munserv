#!/usr/bin/env python3
"""Saves the pod's AI key in the showcase, without showing it.

    python3 scripts/save-ai-key.py --init   # once on a PC: makes the secret that encrypts AI keys
    python3 scripts/save-ai-key.py          # asks for the key, saves it, tests it

The key is typed at a prompt that shows nothing. It goes to the backend on this PC and nowhere else, so
it is in no argument, no history and no file. The pod chief of scripts/console/accounts.yaml saves it.

Usage: python3 scripts/save-ai-key.py [--init] [--port 8090]
"""
from __future__ import annotations

import argparse
import base64
import getpass
import json
import os
import secrets
import sys
import urllib.error
import urllib.request
import warnings
from pathlib import Path

import yaml

ACCOUNTS_FILE = Path(__file__).resolve().parent / "console" / "accounts.yaml"
# scripts/console/services.yaml and showcase.py read this file too
SECRET_FILE = Path.home() / ".config" / "munserv" / "ai.env"
SECRET_BYTES = 32
SHOWCASE_PORT = 8090
# The test of the key waits for the AI service
TIMEOUT_SECONDS = 60
# Never through a proxy from the environment: it would see the key
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))
MEANINGS = {
    "works": "the AI service answered",
    "refused": "the AI service refused the key",
    "no_credit": "the account at the AI service has no credit",
    "limit_reached": "today's limit has no room for the test; try again tomorrow or raise it",
    "unreachable": "the AI service did not answer; the key is saved, try again later",
}


class SaveError(Exception):
    pass


def make_secret(path: Path) -> bool:
    """True when the file is new; one that exists stays, because the saved keys need its secret."""
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    try:
        fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    except FileExistsError:
        return False
    with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as f:
        f.write(f"AI_KEY_SECRET={base64.b64encode(secrets.token_bytes(SECRET_BYTES)).decode()}\n")
    return True


def call(port: int, method: str, path: str, body: dict | None = None, token: str = "") -> tuple[int, dict]:
    request = urllib.request.Request(f"http://127.0.0.1:{port}/api/v1{path}", method=method,
                                     data=json.dumps(body).encode() if body is not None else None)
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", f"Bearer {token}")
    try:
        with OPENER.open(request, timeout=TIMEOUT_SECONDS) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as err:
        # Its body is not shown: whatever it says, it answers a request that held the key
        return err.code, {}


def expect(result: tuple[int, dict], what: str) -> dict:
    status, payload = result
    if status != 200:
        raise SaveError(f"{what} answered {status}")
    return payload


def ask_for_key() -> str:
    with warnings.catch_warnings():
        # Without a terminal getpass would show what is typed
        warnings.simplefilter("error", getpass.GetPassWarning)
        try:
            return getpass.getpass("AI key (it stays invisible): ").strip()
        except (getpass.GetPassWarning, EOFError):
            raise SaveError("run this in a terminal, so that the key stays invisible") from None


def save(port: int) -> str:
    chief = yaml.safe_load(ACCOUNTS_FILE.read_text(encoding="utf-8"))["pod_chief"]
    login = expect(call(port, "POST", "/auth/admin/login", {"email": chief["email"], "password": chief["password"]}),
                   "the login of the pod chief")
    token = login["tokens"]["accessToken"]
    if not expect(call(port, "GET", "/pod/ai", token=token), "the AI account")["canSaveKey"]:
        raise SaveError("the backend has no AI_KEY_SECRET. Run this with --init, then start the showcase again")
    status, account = call(port, "PUT", "/pod/ai/key", {"key": ask_for_key()}, token)
    if status == 400:
        raise SaveError("that is not an AI key: it starts with sk-ant- and has no space")
    last_four = expect((status, account), "saving the key")["key"]["lastFour"]
    result = expect(call(port, "POST", "/pod/ai/key/test", token=token), "the test of the key")["result"]
    return f"the key that ends in {last_four} is saved. Test: {result}, {MEANINGS.get(result, 'see infrastructure/ai.md')}"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Save the AI key of the showcase without showing it.")
    parser.add_argument("--init", action="store_true", help="make the secret that encrypts AI keys, once")
    parser.add_argument("--port", type=int, default=SHOWCASE_PORT, help="port of the backend on this PC")
    args = parser.parse_args(argv)
    if args.init:
        made = make_secret(SECRET_FILE)
        print(f"save-ai-key: {SECRET_FILE} " + ("is made. Start the backend again" if made else "is there already"))
        return 0
    try:
        print(f"save-ai-key: {save(args.port)}")
    except SaveError as err:
        print(f"save-ai-key: {err}", file=sys.stderr)
        return 1
    except urllib.error.URLError as err:
        print(f"save-ai-key: no backend on port {args.port}: {err.reason}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
