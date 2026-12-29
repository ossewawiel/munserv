#!/usr/bin/env python3
"""Tests for scripts/fake-ai.py and scripts/save-ai-key.py, on free ports of this machine.

scripts/test-console.py runs them too, so CI does.

Usage: python3 scripts/test-fake-ai.py
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import os
import re
import socket
import stat
import subprocess
import sys
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.request
from pathlib import Path
from unittest.mock import patch

import yaml

SCRIPTS = Path(__file__).resolve().parent
ROOT = SCRIPTS.parent
KEY = "sk-ant-test-0000000000000000wXyZ"


def load(name: str):
    spec = importlib.util.spec_from_file_location(name.replace("-", "_"), SCRIPTS / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


fake_ai = load("fake-ai")
save_ai_key = load("save-ai-key")


def free_port() -> int:
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def question(*fields: str, pictures: int = 0) -> dict:
    content = [{"type": "image"}] * pictures + [{"type": "text", "text": "The report says: pothole."}]
    schema = {"type": "object", "properties": {field: {} for field in fields}}
    return {"model": "claude-haiku-5-5", "messages": [{"role": "user", "content": content}],
            "output_config": {"format": {"type": "json_schema", "schema": schema}}}


class FakeAiTests(unittest.TestCase):
    def serve(self, *arguments: str) -> int:
        server = fake_ai.make_server(fake_ai.parse([*arguments, "--port", "0"]))
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        return server.server_address[1]

    def ask(self, port: int, body: dict | bytes, key: str = KEY, path: str = "/v1/messages") -> tuple[int, dict]:
        data = body if isinstance(body, bytes) else json.dumps(body).encode()
        request = urllib.request.Request(f"http://127.0.0.1:{port}{path}", data=data, method="POST")
        if key:
            request.add_header("x-api-key", key)
        try:
            with fake_ai.OPENER.open(request, timeout=10) as response:
                return response.status, json.load(response)
        except urllib.error.HTTPError as err:
            return err.code, json.load(err)

    def answer(self, port: int, *fields: str) -> dict:
        status, message = self.ask(port, question(*fields))
        self.assertEqual(status, 200)
        return json.loads(message["content"][0]["text"])

    def test_it_answers_in_the_form_of_the_service_with_token_counts(self):
        status, message = self.ask(self.serve(), question("reasons", "shows", pictures=2))
        self.assertEqual((status, message["type"], message["stop_reason"], message["model"]),
                         (200, "message", "end_turn", "claude-haiku-5-5"))
        self.assertEqual(message["usage"], {"input_tokens": 3200, "output_tokens": 40})

    def test_without_a_choice_it_finds_nothing_and_suggests_a_pothole(self):
        port = self.serve()
        self.assertEqual(self.answer(port, "shows", "reasons")["reasons"], [])
        self.assertEqual(self.answer(port, "type", "description")["type"], "pothole")
        self.assertIsNone(self.answer(port, "compared", "same_fault_image")["same_fault_image"])
        self.assertEqual(self.ask(port, question("word"))[1]["content"][0]["text"], "yes")

    def test_each_choice_changes_the_answer_of_its_own_helper(self):
        port = self.serve("--photo-check", "unrelated", "--suggest", "water_leak", "--duplicate", "2")
        self.assertEqual(self.answer(port, "shows", "reasons")["reasons"], ["unrelated"])
        self.assertEqual(self.answer(port, "type", "description")["type"], "water_leak")
        self.assertEqual(self.answer(port, "compared", "same_fault_image")["same_fault_image"], 2)
        self.assertEqual(self.answer(self.serve("--suggest", "none"), "type", "description"),
                         {"type": "none", "description": ""})

    def test_it_refuses_the_key_has_no_credit_or_is_down(self):
        for choice, status in (("--refuse-key", 401), ("--no-credit", 402), ("--down", 529)):
            with self.subTest(choice=choice):
                self.assertEqual(self.ask(self.serve(choice), question("reasons"))[0], status)

    def test_like_the_service_it_refuses_a_request_without_a_key_or_with_a_broken_body(self):
        port = self.serve()
        self.assertEqual(self.ask(port, question("reasons"), key="")[0], 401)
        self.assertEqual(self.ask(port, b"{")[0], 400)
        self.assertEqual(self.ask(port, question("reasons"), path="/v1/other")[0], 404)

    def test_slow_waits_before_the_answer(self):
        port = self.serve("--slow", "0.4")
        before = time.monotonic()
        self.assertEqual(self.ask(port, question("reasons"))[0], 200)
        self.assertGreaterEqual(time.monotonic() - before, 0.4)

    def test_it_reads_a_body_that_comes_in_chunks(self):
        body = json.dumps(question("word")).encode()
        head = f"POST /v1/messages HTTP/1.1\r\nHost: x\r\nx-api-key: {KEY}\r\nTransfer-Encoding: chunked\r\n\r\n"
        with socket.create_connection(("127.0.0.1", self.serve()), timeout=10) as s:
            s.sendall(head.encode() + f"{len(body):x}\r\n".encode() + body + b"\r\n0\r\n\r\n")
            self.assertIn(b" 200 ", s.makefile("rb").readline())

    def test_its_words_are_those_of_the_domain(self):
        values = yaml.safe_load((ROOT / "domain" / "language.yaml").read_text(encoding="utf-8"))
        types = next(c["values"]["issue_type"] for c in values["concepts"].values() if "issue_type" in c.get("values", {}))
        self.assertEqual(sorted(fake_ai.TYPES), sorted(types))
        by_ai = re.findall(r"^\| `(\w+)` \| AI \|", (ROOT / "domain" / "photo-check.md").read_text(encoding="utf-8"), re.M)
        self.assertEqual(sorted(fake_ai.REASONS), sorted(by_ai))


class FakeAiProcessTests(unittest.TestCase):
    """The real script with --background, on a free port and with a home of its own."""

    def setUp(self) -> None:
        home = tempfile.TemporaryDirectory()
        self.addCleanup(home.cleanup)
        self.env = {**os.environ, "HOME": home.name, "USERPROFILE": home.name}
        self.port = free_port()
        self.addCleanup(self.run_it, "--stop")

    def run_it(self, *arguments: str) -> subprocess.CompletedProcess:
        return subprocess.run([sys.executable, str(SCRIPTS / "fake-ai.py"), *arguments, "--port", str(self.port)],
                              env=self.env, capture_output=True, text=True, timeout=60)

    def test_a_second_start_takes_the_place_of_the_first_and_stop_ends_it(self):
        self.assertEqual(self.run_it("--background").returncode, 0)
        first = fake_ai.running_pid(self.port)
        self.assertEqual(self.run_it("--background", "--down").returncode, 0)
        second = fake_ai.running_pid(self.port)
        self.assertIsNotNone(first)
        self.assertIsNotNone(second)
        self.assertNotEqual(first, second)

        self.assertIn("stopped", self.run_it("--stop").stdout)
        self.assertIsNone(fake_ai.running_pid(self.port))
        self.assertIn("none was running", self.run_it("--stop").stdout)

    def test_another_program_on_the_port_is_left_alone(self):
        with socket.socket() as other:
            other.bind(("127.0.0.1", self.port))
            other.listen()
            result = self.run_it("--background")
        self.assertEqual(result.returncode, 1)
        self.assertIn("did not start", result.stderr)


class SaveAiKeyTests(unittest.TestCase):
    def test_the_secret_is_made_once_and_only_the_owner_reads_it(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "munserv" / "ai.env"
            self.assertTrue(save_ai_key.make_secret(path))
            first = path.read_text(encoding="utf-8")
            self.assertRegex(first, r"\AAI_KEY_SECRET=[A-Za-z0-9+/]{43}=\n\Z")
            if os.name == "posix":
                self.assertEqual(stat.S_IMODE(path.stat().st_mode), 0o600)
            self.assertFalse(save_ai_key.make_secret(path))
            self.assertEqual(path.read_text(encoding="utf-8"), first)

    def run_it(self, answers: dict, typed: str = KEY) -> tuple[int, str, list]:
        calls = []

        def call(_port: int, method: str, path: str, body: dict | None = None, token: str = ""):
            calls.append((method, path, body))
            return answers.get((method, path), (200, {}))

        out = io.StringIO()
        with patch.object(save_ai_key, "call", call), patch.object(save_ai_key.getpass, "getpass", return_value=typed), \
                contextlib.redirect_stdout(out), contextlib.redirect_stderr(out):
            code = save_ai_key.main([])
        return code, out.getvalue(), calls

    ANSWERS = {("POST", "/auth/admin/login"): (200, {"tokens": {"accessToken": "t"}}),
               ("GET", "/pod/ai"): (200, {"canSaveKey": True}),
               ("PUT", "/pod/ai/key"): (200, {"key": {"lastFour": "wXyZ"}}),
               ("POST", "/pod/ai/key/test"): (200, {"result": "works"})}

    def test_it_saves_and_tests_the_key_and_prints_its_last_four_only(self):
        code, out, calls = self.run_it(self.ANSWERS)
        self.assertEqual(code, 0)
        self.assertIn(("PUT", "/pod/ai/key", {"key": KEY}), calls)
        self.assertIn("ends in wXyZ", out)
        self.assertIn("works", out)
        self.assertNotIn(KEY, out)

    def test_without_a_secret_it_says_what_to_do_and_asks_for_no_key(self):
        code, out, calls = self.run_it({**self.ANSWERS, ("GET", "/pod/ai"): (200, {"canSaveKey": False})})
        self.assertEqual(code, 1)
        self.assertIn("--init", out)
        self.assertNotIn("PUT", [method for method, _, _ in calls])

    def test_a_refused_key_is_not_repeated(self):
        code, out, _ = self.run_it({**self.ANSWERS, ("PUT", "/pod/ai/key"): (400, {})}, typed="hello world")
        self.assertEqual(code, 1)
        self.assertNotIn("hello world", out)

    def test_without_a_terminal_it_reads_no_key(self):
        def shown(_prompt: str) -> str:
            save_ai_key.warnings.warn("echo", save_ai_key.getpass.GetPassWarning)
            return KEY

        with patch.object(save_ai_key.getpass, "getpass", shown), self.assertRaises(save_ai_key.SaveError):
            save_ai_key.ask_for_key()


if __name__ == "__main__":
    unittest.main()
