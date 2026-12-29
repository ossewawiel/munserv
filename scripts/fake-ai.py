#!/usr/bin/env python3
"""Plays the AI service on this PC, so that the AI helpers can be tried without a key and without cost.

It answers `POST /v1/messages` on 127.0.0.1 in the form of the real service, with token counts. What it
says is chosen when it starts. It knows the helper by the answer schema of the question: `reasons` is
the photo check, `type` the report suggestion, `same_fault_image` the duplicate hint. Anything else gets
the text `yes`. It keeps nothing of a request.

A new start takes the place of the one before, so a tester changes the answer by starting it again.

Usage: python3 scripts/fake-ai.py [--background] [--photo-check REASON|none] [--suggest TYPE|none]
           [--duplicate N|none] [--refuse-key] [--no-credit] [--slow SECONDS] [--down] [--port 8097]
       python3 scripts/fake-ai.py --stop
"""
from __future__ import annotations

import argparse
import json
import os
import signal
import subprocess
import sys
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

HOST = "127.0.0.1"
PORT = 8097
MESSAGES = "/v1/messages"
STATE_DIR = Path.home() / ".local" / "state" / "munserv"
WAIT_SECONDS = 10
POLL_SECONDS = 0.1
NONE = "none"
REASONS = ("unrelated", "other_problem", "unclear", "photo_of_screen")
TYPES = ("pothole", "water_leak", "sewage_leak", "traffic_light", "street_light", "illegal_dumping", "other")
# Picture 1 is the new photo, 2 to 4 are the ones it is compared with
DUPLICATES = ("2", "3", "4")
TEXT_TOKENS = 200
PICTURE_TOKENS = 1500
ANSWER_TOKENS = 40
# Never through a proxy from the environment
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def answer_for(question: dict, choice: argparse.Namespace) -> str:
    schema = question.get("output_config", {}).get("format", {}).get("schema", {})
    fields = schema.get("properties", {})
    if "reasons" in fields:
        reasons = [] if choice.photo_check == NONE else [choice.photo_check]
        return json.dumps({"shows": "A made-up sentence about the picture.", "reasons": reasons})
    if "same_fault_image" in fields:
        image = None if choice.duplicate == NONE else int(choice.duplicate)
        return json.dumps({"compared": "A made-up sentence about the pictures.", "same_fault_image": image})
    if "type" in fields:
        words = "" if choice.suggest == NONE else f"A made-up description of a {choice.suggest.replace('_', ' ')}."
        return json.dumps({"type": choice.suggest, "description": words})
    return "yes"


def pictures_in(question: dict) -> int:
    contents = [message.get("content") for message in question.get("messages", [])]
    return sum(block.get("type") == "image" for content in contents if isinstance(content, list) for block in content)


def message_for(question: dict, choice: argparse.Namespace) -> dict:
    return {
        "id": "msg_fake", "type": "message", "role": "assistant", "model": question.get("model", "claude-fake"),
        "content": [{"type": "text", "text": answer_for(question, choice)}],
        "stop_reason": "end_turn", "stop_sequence": None,
        "usage": {"input_tokens": TEXT_TOKENS + PICTURE_TOKENS * pictures_in(question),
                  "output_tokens": ANSWER_TOKENS},
    }


def refusal(has_key: bool, choice: argparse.Namespace) -> tuple[int, str] | None:
    if choice.down:
        return 529, "overloaded_error"
    if choice.refuse_key or not has_key:
        return 401, "authentication_error"
    if choice.no_credit:
        return 402, "billing_error"
    return None


def make_server(choice: argparse.Namespace) -> ThreadingHTTPServer:
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self) -> None:
            # Says whose process this is, so that a start stops this service only and nothing else
            self._send(200, {"fake_ai": os.getpid()})

        def do_POST(self) -> None:
            body = self._body()
            if self.path != MESSAGES:
                self._refuse(404, "not_found_error")
                return
            time.sleep(choice.slow)
            refused = refusal(bool(self.headers.get("x-api-key")), choice)
            if refused:
                self._refuse(*refused)
                return
            try:
                question = json.loads(body)
            except ValueError:
                self._refuse(400, "invalid_request_error")
                return
            self._send(200, message_for(question, choice))

        def _body(self) -> bytes:
            if self.headers.get("Transfer-Encoding", "").lower() != "chunked":
                return self.rfile.read(int(self.headers.get("Content-Length") or 0))
            parts = []
            while size := int(self.rfile.readline().split(b";")[0], 16):
                parts.append(self.rfile.read(size))
                self.rfile.readline()
            self.rfile.readline()
            return b"".join(parts)

        def _refuse(self, status: int, kind: str) -> None:
            self._send(status, {"type": "error", "error": {"type": kind, "message": "The fake service says no"}})

        def _send(self, status: int, payload: dict) -> None:
            data = json.dumps(payload).encode()
            try:
                self.send_response(status)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)
            except ConnectionError:
                pass  # the caller did not wait, as with --slow

        def log_message(self, *_args) -> None:
            pass

    class Server(ThreadingHTTPServer):
        daemon_threads = True
        # On Windows this lets two processes have one port
        allow_reuse_address = os.name == "posix"

    return Server((HOST, choice.port), Handler)


# --- one at a time ---------------------------------------------------------------

def pid_file(port: int) -> Path:
    return STATE_DIR / f"fake-ai-{port}.pid"


def running_pid(port: int) -> int | None:
    """The process id that the service on the port gives, or None when no such service answers."""
    try:
        with OPENER.open(f"http://{HOST}:{port}/", timeout=2) as response:
            return json.load(response).get("fake_ai")
    except (urllib.error.URLError, OSError, ValueError, AttributeError):
        return None


def stop(port: int) -> bool:
    """Stops the one that runs. Only a process that is in the file and says so itself is stopped."""
    path = pid_file(port)
    known = path.read_text(encoding="utf-8").strip() if path.is_file() else ""
    pid = running_pid(port)
    stopped = pid is not None and known == str(pid)
    if stopped:
        os.kill(pid, signal.SIGTERM)
        wait_until(lambda: running_pid(port) is None)
    path.unlink(missing_ok=True)
    return stopped


def wait_until(done) -> bool:
    deadline = time.monotonic() + WAIT_SECONDS
    while time.monotonic() < deadline:
        if done():
            return True
        time.sleep(POLL_SECONDS)
    return False


def serve(choice: argparse.Namespace) -> int:
    try:
        server = make_server(choice)
    except OSError as err:
        print(f"fake-ai: port {choice.port} is taken: {err}", file=sys.stderr)
        return 1
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    pid_file(choice.port).write_text(f"{os.getpid()}\n", encoding="utf-8")
    print(f"fake-ai: http://{HOST}:{choice.port}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pid_file(choice.port).unlink(missing_ok=True)
    return 0


def start_in_background(arguments: list[str], port: int) -> int:
    command = [sys.executable, str(Path(__file__).resolve()), *(a for a in arguments if a != "--background")]
    own_group = ({"start_new_session": True} if os.name == "posix"
                 else {"creationflags": subprocess.DETACHED_PROCESS | subprocess.CREATE_NEW_PROCESS_GROUP})
    process = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                               stderr=subprocess.DEVNULL, **own_group)
    wait_until(lambda: process.poll() is not None or running_pid(port) is not None)
    if process.poll() is not None or running_pid(port) is None:
        print(f"fake-ai: it did not start; is port {port} taken?", file=sys.stderr)
        return 1
    print(f"fake-ai: http://{HOST}:{port}, in the background. Stop it with --stop")
    return 0


def parse(arguments: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Play the AI service on this PC.")
    parser.add_argument("--background", action="store_true", help="come back at once")
    parser.add_argument("--stop", action="store_true", help="stop the one that runs")
    parser.add_argument("--photo-check", choices=(*REASONS, NONE), default=NONE)
    parser.add_argument("--suggest", choices=(*TYPES, NONE), default="pothole")
    parser.add_argument("--duplicate", choices=(*DUPLICATES, NONE), default=NONE)
    parser.add_argument("--refuse-key", action="store_true")
    parser.add_argument("--no-credit", action="store_true")
    parser.add_argument("--slow", type=float, default=0, metavar="SECONDS", help="wait before each answer")
    parser.add_argument("--down", action="store_true", help="say to everything that it is overloaded")
    parser.add_argument("--port", type=int, default=PORT)
    choice = parser.parse_args(arguments)
    if choice.slow < 0:
        parser.error("--slow takes zero or more seconds")
    return choice


def main(arguments: list[str]) -> int:
    choice = parse(arguments)
    stopped = stop(choice.port)
    if choice.stop:
        print("fake-ai: stopped" if stopped else "fake-ai: none was running")
        return 0
    return start_in_background(arguments, choice.port) if choice.background else serve(choice)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
