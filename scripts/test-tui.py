#!/usr/bin/env python3
"""Headless tests for the operator TUI (scripts/tui/) against a stub factory console.

A small HTTP server stands in for scripts/console/server.py; the app runs under Textual's
App.run_test pilot, so no terminal is needed.

Usage: python3 scripts/test-tui.py   (needs textual==8.2.8; ./tui.sh pins the same version)
"""
from __future__ import annotations

import asyncio
import io
import json
import os
import subprocess
import sys
import tempfile
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from unittest.mock import patch
from urllib.parse import parse_qs, urlparse

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))

from textual.content import Content  # noqa: E402
from textual.markup import MarkupError  # noqa: E402
from scripts.tui.api import Check, ConsoleApi, ConsoleError, Service  # noqa: E402
from scripts.tui.app import OperatorApp  # noqa: E402
from scripts.tui.eyeball import EyeballScreen, card_text  # noqa: E402
from scripts.tui.runner import command_of, run_command  # noqa: E402
from scripts.tui.phone import PhoneScreen  # noqa: E402


class StubConsole:
    """In-memory console: three services, a log per service, and a record of every POST."""

    def __init__(self) -> None:
        self.services = {
            "db": {"name": "db", "up": True, "running": False, "manual": False, "url": "postgresql://localhost:5435", "exit_code": 0},
            "backend": {"name": "backend", "up": True, "running": True, "manual": False, "url": "http://79.6.23.52:8080", "exit_code": None},
            "web": {"name": "web", "up": False, "running": False, "manual": False, "url": "http://79.6.23.52:3000", "exit_code": 1},
        }
        self.posts: list[tuple[str, str]] = []
        self.bodies: list[tuple[str, dict]] = []
        self.eyeball_posts: list[tuple[str, dict]] = []
        self.submit_error = ""
        self.candidates = [
            {"id": "pr-12", "number": 12, "title": "feat(web): pod logo", "stage": "awaiting_eyeball", "parse_error": None,
             "results": {"candidate": "pr-12", "checks": {}, "observations": []},
             "checks": [
                 {"id": "E1", "title": "Chief uploads a logo", "as": "sector_admin", "url": "http://localhost:3000/settings",
                  "steps": ["Open Pod Settings.", "`echo logo-ok`", "Click Upload."], "expect": "The logo shows in the header."},
                 {"id": "E2", "title": "Bad file is refused", "as": "none", "url": "", "steps": ["Pick a text file."],
                  "expect": "An error says the file is not an image."}]},
            {"id": "pr-13", "number": 13, "title": "fix(api): bad block", "stage": "in_review",
             "parse_error": "Eyeball block: bad yaml", "checks": [], "results": None},
        ]
        self.pair_error = ""
        self.build_error = ""
        self.pair_message = "done"
        self.devices = [
            {"id": "192.168.1.20:41233", "state": "device", "model": "Pixel_8", "android": {"release": "14", "sdk": 34}},
            {"id": "R58N30ABCDE", "state": "device", "model": "Galaxy_S9", "android": {"release": "10", "sdk": 29}},
        ]

    def handler(self):
        stub = self

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, format: str, *args) -> None:
                pass

            def _json(self, data: dict, status: int = 200) -> None:
                body = json.dumps(data).encode()
                self.send_response(status)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def do_GET(self) -> None:
                url = urlparse(self.path)
                if url.path == "/api/mobile/devices":
                    return self._json({"devices": stub.devices, "lan_ip": "192.168.1.5", "api_port": 8080,
                                       "showcase_api_port": 8090, "min_android_sdk": 30})
                if url.path == "/api/state":
                    return self._json({"jobs": [{"service": "mobile", "kind": "install", "status": "success",
                                                 "message": "installed and opened on x"}],
                                       "checkout": {"path": "/x", "branch": "master", "sha": "a222098abcdef"},
                                       "services": list(stub.services.values()),
                                       "showcase": {"exists": True, "sha": "b111111", "built_sha": "a000000",
                                                    "master_sha": "c222222"}})
                if url.path == "/api/remote":
                    return self._json({"host": "79.6.23.52", "urls": {"web": "http://79.6.23.52:3000",
                                       "swagger": "http://79.6.23.52:8080/swagger-ui.html",
                                       "console_with_token": "http://79.6.23.52:3999/?token=t"},
                                       "firewall": {"command": "sudo ufw allow from 79.6.23.0/24 to any port 3000,3999,8080 proto tcp"},
                                       "showcase": {"mail": {"url": "http://localhost:8027", "user": "demo", "password": "abc123"}}})
                if url.path == "/api/eyeball/candidates":
                    return self._json({"candidates": stub.candidates, "accounts": {
                        "sector_admin": {"email": "admin@ward42.example.com", "password": "admin123"}}})
                if url.path == "/api/log":
                    name = parse_qs(url.query)["name"][0]
                    return self._json({"log": f"{name} line 1\n{name} line 2"})
                self._json({"error": "not found"}, 404)

            def do_POST(self) -> None:
                if self.path.startswith("/api/showcase/"):
                    verb = self.path.rsplit("/", 1)[-1]
                    stub.posts.append(("showcase", verb))
                    if verb == "build" and stub.build_error:
                        return self._json({"ok": False, "error": stub.build_error}, 409)
                    return self._json({"ok": True, "message": f"showcase {verb}", "job": {"id": "job-1", "status": "running"}})
                if self.path.startswith("/api/mobile/"):
                    body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
                    stub.bodies.append((self.path.rsplit("/", 1)[-1], body))
                    if stub.pair_error and self.path.endswith("/pair"):
                        return self._json({"ok": False, "error": stub.pair_error}, 409)
                    return self._json({"ok": True, "message": stub.pair_message})
                if self.path.startswith("/api/eyeball/"):
                    body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
                    verb = self.path.rsplit("/", 1)[-1]
                    stub.eyeball_posts.append((verb, body))
                    if verb == "submit" and stub.submit_error:
                        return self._json({"ok": False, "error": stub.submit_error}, 400)
                    if verb == "submit":
                        saved = [b for v, b in stub.eyeball_posts if v == "save"][-1]["data"]
                        saved["last_submission"] = {"comment_url": "https://github.com/x/y/pull/12#c1",
                                                    "label": "eyeball:fail", "passed": 1, "total": 2}
                        return self._json({"ok": True, "data": saved})
                    return self._json({"ok": True})
                if self.path == "/api/refresh":
                    stub.posts.append(("refresh", ""))
                    return self._json({"ok": True})
                name = json.loads(self.rfile.read(int(self.headers["Content-Length"])))["name"]
                verb = self.path.rsplit("/", 1)[-1]
                stub.posts.append((verb, name))
                service = stub.services[name]
                service["up"] = service["running"] = verb == "start"
                self._json({"ok": True, "message": f"{verb}ed {name}"})

        return Handler


class StubbedTuiCase(unittest.TestCase):
    def setUp(self) -> None:
        self.stub = StubConsole()
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), self.stub.handler())
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.api = ConsoleApi(f"http://127.0.0.1:{self.server.server_port}")

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()

    def run_app(self, scenario) -> None:
        async def main() -> None:
            app = OperatorApp(self.api)
            async with app.run_test(size=(140, 40)) as pilot:
                await wait_for(pilot, lambda: app.query_one("#services").row_count == 3)
                await scenario(app, pilot)
        asyncio.run(main())


class ProxyTest(StubbedTuiCase):
    def test_a_proxy_from_the_environment_never_sees_a_request(self) -> None:
        """In a fresh process, because urllib keeps the proxies that it found first."""
        script = "import sys; from scripts.tui.api import ConsoleApi as A; a = A(sys.argv[1]); a.refresh(); print(a.is_listening())"
        result = subprocess.run([sys.executable, "-c", script, self.api.base_url], cwd=ROOT, text=True, capture_output=True,
                                env={**os.environ, "http_proxy": "http://127.0.0.1:9", "no_proxy": ""})
        self.assertEqual((result.stdout.strip(), result.stderr), ("True", ""))
        self.assertEqual(self.stub.posts, [("refresh", "")])


class TuiTest(StubbedTuiCase):
    def test_table_lists_every_service_with_its_state(self) -> None:
        async def scenario(app, pilot) -> None:
            table = app.query_one("#services")
            states = [str(table.get_cell(key, "state")) for key in ("db", "backend", "web")]
            self.assertEqual(states, ["● up", "● up", "✕ exited 1"])
        self.run_app(scenario)

    def test_table_shows_port_health_and_checkout_sha(self) -> None:
        async def scenario(app, pilot) -> None:
            table = app.query_one("#services")
            row = lambda key: [str(table.get_cell(key, c)) for c in ("port", "health", "sha")]
            self.assertEqual(row("db"), ["5435", "healthy", "a222098"])
            self.assertEqual(row("web"), ["3000", "down", ""])
        self.run_app(scenario)

    def test_demo_keys_post_the_showcase_actions(self) -> None:
        async def scenario(app, pilot) -> None:
            for key, verb in (("u", "update"), ("b", "build"), ("d", "start"), ("e", "stop")):
                await pilot.press(key)
                await wait_for(pilot, lambda verb=verb: ("showcase", verb) in self.stub.posts)
        self.run_app(scenario)

    def test_demo_reset_needs_a_second_press(self) -> None:
        async def scenario(app, pilot) -> None:
            await pilot.press("z")
            await pilot.pause()
            self.assertNotIn(("showcase", "reset"), self.stub.posts)
            await pilot.press("z")
            await wait_for(pilot, lambda: ("showcase", "reset") in self.stub.posts)
        self.run_app(scenario)

    def test_demo_reset_forgets_a_single_press(self) -> None:
        async def scenario(app, pilot) -> None:
            await pilot.press("z")
            app.forget_reset()
            await pilot.press("z")
            await pilot.pause()
            self.assertNotIn(("showcase", "reset"), self.stub.posts)
        self.run_app(scenario)

    def test_demo_build_shows_the_console_refusal(self) -> None:
        self.stub.build_error = "Update the showcase first: it is behind origin/master"
        async def scenario(app, pilot) -> None:
            sent = []
            app.notify = lambda text, **kwargs: sent.append(text)
            await pilot.press("b")
            await wait_for(pilot, lambda: any("Update the showcase first" in text for text in sent))
        self.run_app(scenario)

    def test_top_bar_summarises_the_demo_worktree(self) -> None:
        async def scenario(app, pilot) -> None:
            await wait_for(pilot, lambda: "demo" in str(app.query_one("#topbar").render()))
            self.assertIn("b111111 built a000000, master c222222", str(app.query_one("#topbar").render()))
        self.run_app(scenario)

    def test_refresh_key_posts_to_the_console(self) -> None:
        async def scenario(app, pilot) -> None:
            await pilot.press("f")
            await wait_for(pilot, lambda: ("refresh", "") in self.stub.posts)
        self.run_app(scenario)

    def test_log_follows_the_highlighted_service(self) -> None:
        async def scenario(app, pilot) -> None:
            await pilot.press("down")
            await wait_for(pilot, lambda: app.last_log.startswith("backend"))
            self.assertIn("backend line 2", app.last_log)
        self.run_app(scenario)

    def test_stop_and_start_go_through_the_console(self) -> None:
        async def scenario(app, pilot) -> None:
            await pilot.press("down", "x")
            await wait_for(pilot, lambda: ("stop", "backend") in self.stub.posts)
            await pilot.press("s")
            await wait_for(pilot, lambda: ("start", "backend") in self.stub.posts)
        self.run_app(scenario)

    def test_restart_stops_then_starts(self) -> None:
        async def scenario(app, pilot) -> None:
            await pilot.press("down", "r")
            await wait_for(pilot, lambda: len(self.stub.posts) == 2)
            self.assertEqual(self.stub.posts, [("stop", "backend"), ("start", "backend")])
        self.run_app(scenario)

    def test_start_stack_starts_the_stores_before_the_backend_and_web(self) -> None:
        async def scenario(app, pilot) -> None:
            await pilot.press("a")
            await wait_for(pilot, lambda: len(self.stub.posts) == 4)
            self.assertEqual(self.stub.posts,
                             [("start", "db"), ("start", "photo-store"), ("start", "backend"), ("start", "web")])
        self.run_app(scenario)

    def test_links_show_the_lan_addresses_and_firewall_command(self) -> None:
        async def scenario(app, pilot) -> None:
            await wait_for(pilot, lambda: app.remote_info is not None)
            links = str(app.query_one("#links").render())
            self.assertIn("http://79.6.23.52:3000", links)
            self.assertIn("sudo ufw allow", links)
            self.assertIn("http://localhost:8027  demo / abc123", links)
        self.run_app(scenario)


class PhoneScreenTest(StubbedTuiCase):
    def run_phone(self, scenario) -> None:
        async def main() -> None:
            app = OperatorApp(self.api)
            async with app.run_test(size=(140, 40)) as pilot:
                await wait_for(pilot, lambda: app.query_one("#services").row_count == 3)
                await pilot.press("p")
                await wait_for(pilot, lambda: isinstance(app.screen, PhoneScreen)
                               and app.screen.query_one("#devices").row_count == 2)
                await scenario(app.screen, pilot)
        asyncio.run(main())

    def sent(self, verb: str) -> list[dict]:
        return [body for name, body in self.stub.bodies if name == verb]

    def test_device_list_shows_model_and_android_version(self) -> None:
        async def scenario(screen, pilot) -> None:
            table = screen.query_one("#devices")
            row = lambda key: [str(table.get_cell(key, c)) for c in ("model", "android", "state")]
            self.assertEqual(row("192.168.1.20:41233"), ["Pixel 8", "14", "device"])
            self.assertEqual(row("R58N30ABCDE"), ["Galaxy S9", "10 (too old)", "device"])
            self.assertIn("192.168.1.5", str(screen.query_one("#phone-top").render()))
        self.run_phone(scenario)

    def test_wizard_pairs_then_connects_with_the_typed_addresses(self) -> None:
        async def scenario(screen, pilot) -> None:
            self.assertIn("step 1 of 5", str(screen.query_one("#wizard-title").render()))
            await pilot.press("n", "n")
            self.assertIn("step 3 of 5", str(screen.query_one("#wizard-title").render()))
            await pilot.press(*"192.168.1.20:37099", "enter", *"123456", "enter")
            await wait_for(pilot, lambda: self.sent("pair"))
            self.assertEqual(self.sent("pair"), [{"address": "192.168.1.20:37099", "code": "123456"}])
            await wait_for(pilot, lambda: "step 4 of 5" in str(screen.query_one("#wizard-title").render()))
            await pilot.press(*"192.168.1.20:41233", "enter")
            await wait_for(pilot, lambda: self.sent("connect"))
            self.assertEqual(self.sent("connect"), [{"address": "192.168.1.20:41233"}])
            await wait_for(pilot, lambda: "step 5 of 5" in str(screen.query_one("#wizard-title").render()))
        self.run_phone(scenario)

    def test_phone_notices_are_sent_with_markup_off(self) -> None:
        """adb text such as `[guid=adb-X-Y]` raises MarkupError in a toast that parses markup."""
        message = "Successfully paired to 192.168.1.20:37099 [guid=adb-RZCY124598B-k9NK9H]"
        with self.assertRaises(MarkupError):
            Content.from_markup(message)
        self.stub.pair_message = message
        async def scenario(screen, pilot) -> None:
            sent = []
            screen.notify = lambda text, **kwargs: sent.append((text, kwargs))
            await pilot.press("n", "n", *"192.168.1.20:37099", "enter", *"123456", "enter")
            await wait_for(pilot, lambda: any(text == message for text, _ in sent))
            self.assertTrue(all(kwargs.get("markup") is False for _, kwargs in sent), sent)
        self.run_phone(scenario)

    def test_failed_pairing_stays_on_the_pairing_step(self) -> None:
        self.stub.pair_error = "Failed: wrong pairing code"
        async def scenario(screen, pilot) -> None:
            await pilot.press("n", "n", *"192.168.1.20:37099", "enter", *"000000", "enter")
            await wait_for(pilot, lambda: self.sent("pair"))
            await pilot.pause(0.3)
            self.assertIn("step 3 of 5", str(screen.query_one("#wizard-title").render()))
        self.run_phone(scenario)

    def test_install_keys_pick_the_checkout_for_the_highlighted_phone(self) -> None:
        async def scenario(screen, pilot) -> None:
            screen.query_one("#devices").focus()
            await pilot.press("i")
            await wait_for(pilot, lambda: self.sent("install"))
            await pilot.press("s")
            await wait_for(pilot, lambda: len(self.sent("install")) == 2)
            self.assertEqual(self.sent("install"), [{"device_id": "192.168.1.20:41233", "source": "eyeball"},
                                                    {"device_id": "192.168.1.20:41233", "source": "showcase"}])
        self.run_phone(scenario)

    def test_install_refuses_a_phone_older_than_android_11(self) -> None:
        async def scenario(screen, pilot) -> None:
            screen.query_one("#devices").focus()
            await pilot.press("down", "i")
            await pilot.pause(0.3)
            self.assertEqual(self.sent("install"), [])
        self.run_phone(scenario)

    def test_open_and_log_keys_call_the_console(self) -> None:
        async def scenario(screen, pilot) -> None:
            screen.query_one("#devices").focus()
            await pilot.press("o")
            await wait_for(pilot, lambda: self.sent("launch"))
            await pilot.press("l")
            await wait_for(pilot, lambda: self.sent("logcat"))
            self.assertEqual(self.sent("logcat"), [{"device_id": "192.168.1.20:41233"}])
            self.assertEqual(screen.view, "phone-logcat")
        self.run_phone(scenario)


class EyeballScreenTest(StubbedTuiCase):
    def run_eyeball(self, scenario) -> None:
        async def main() -> None:
            app = OperatorApp(self.api)
            async with app.run_test(size=(140, 50)) as pilot:
                await wait_for(pilot, lambda: app.query_one("#services").row_count == 3)
                await pilot.press("y")
                await wait_for(pilot, lambda: isinstance(app.screen, EyeballScreen) and app.screen.eyeball is not None)
                await pilot.pause(0.1)
                await scenario(app.screen, pilot)
        asyncio.run(main())

    def posts(self, verb: str) -> list[dict]:
        return [body for name, body in self.stub.eyeball_posts if name == verb]

    def cards(self, screen) -> str:
        return "\n".join(str(card.render()) for card in screen.query(".card"))

    def test_each_check_is_a_card_with_login_steps_and_expectation(self) -> None:
        async def scenario(screen, pilot) -> None:
            text = self.cards(screen)
            for word in ("E1  Chief uploads a logo", "admin@ward42.example.com / admin123", "http://localhost:3000/settings",
                         " 1. Open Pod Settings.", " 3. Click Upload.", "You should see  The logo shows in the header.",
                         "E2  Bad file is refused", "no login needed"):
                self.assertIn(word, text)
            self.assertIn("PR #12", str(screen.query_one("#candidates").render()))
        self.run_eyeball(scenario)

    def test_a_merged_candidate_says_merged_in_the_list(self) -> None:
        self.stub.candidates[1]["stage"] = "merged"

        async def scenario(screen, pilot) -> None:
            listing = str(screen.query_one("#candidates").render())
            self.assertIn("PR #13", listing)
            self.assertIn("merged", listing)
        self.run_eyeball(scenario)

    def test_only_a_command_step_gets_a_run_key_and_its_output_shows_under_it(self) -> None:
        async def scenario(screen, pilot) -> None:
            self.assertEqual(self.cards(screen).count("press"), 1)
            self.assertIn(" 2. echo logo-ok   ▶ press 2 to run", self.cards(screen))
            await pilot.press("2")
            await wait_for(pilot, lambda: "logo-ok\n" in self.cards(screen) + "\n" and "exit 0" in self.cards(screen))
            await pilot.press("1")
            await pilot.pause(0.1)
            self.assertNotIn("running", self.cards(screen))
        self.run_eyeball(scenario)

    def test_pass_fail_and_note_save_through_the_console(self) -> None:
        async def scenario(screen, pilot) -> None:
            await pilot.press("p", "down", "f", "n", *"wrong text", "enter")
            await wait_for(pilot, lambda: any(b["data"]["checks"].get("E2", {}).get("note") for b in self.posts("save")))
            saved = self.posts("save")[-1]
            self.assertEqual(saved["candidate"], "pr-12")
            self.assertEqual(saved["data"]["checks"]["E1"]["result"], "pass")
            self.assertEqual(saved["data"]["checks"]["E2"]["result"], "fail")
            self.assertEqual(saved["data"]["checks"]["E2"]["note"], "wrong text")
            self.assertIn("[FAIL]", self.cards(screen))
            await pilot.press("f")
            self.assertNotIn("[FAIL]", self.cards(screen))
        self.run_eyeball(scenario)

    def test_submit_needs_a_second_press_and_reports_the_label(self) -> None:
        async def scenario(screen, pilot) -> None:
            sent = []
            screen.notify = lambda text, **kwargs: sent.append(text)
            await pilot.press("s")
            self.assertEqual(self.posts("submit"), [])
            await pilot.press("p", "s")
            await pilot.pause(0.2)
            self.assertEqual(self.posts("submit"), [])
            await pilot.press("s")
            await wait_for(pilot, lambda: self.posts("submit"))
            await wait_for(pilot, lambda: any("Label: eyeball:fail" in text for text in sent))
            self.assertEqual(self.posts("submit"), [{"candidate": "pr-12"}])
            self.assertTrue(any("Mark at least one" in text for text in sent))
        self.run_eyeball(scenario)

    def test_a_refused_submit_shows_the_console_message(self) -> None:
        self.stub.submit_error = "a submit for pr-12 is already running"
        async def scenario(screen, pilot) -> None:
            sent = []
            screen.notify = lambda text, **kwargs: sent.append(text)
            await pilot.press("p", "s", "s")
            await wait_for(pilot, lambda: any("already running" in text for text in sent))
        self.run_eyeball(scenario)

    def test_a_handoff_that_does_not_parse_says_so(self) -> None:
        async def scenario(screen, pilot) -> None:
            await pilot.press("right_square_bracket")
            self.assertIn("does not parse: Eyeball block: bad yaml", self.cards(screen))
        self.run_eyeball(scenario)


class RunnerTest(unittest.TestCase):
    def test_command_steps_are_one_backtick_span_or_a_dollar_line(self) -> None:
        self.assertEqual(command_of("`curl -s localhost:8080/health`"), "curl -s localhost:8080/health")
        self.assertEqual(command_of("$ docker ps"), "docker ps")
        self.assertIsNone(command_of("Click `Save` and wait."))
        self.assertIsNone(command_of("Open Pod Settings."))
        self.assertIsNone(command_of("$ "))

    def test_run_returns_output_then_exit_code(self) -> None:
        self.assertEqual(run_command("echo hi; echo oops >&2; exit 3"), "hi\noops\nexit 3")

    def test_long_output_is_cut(self) -> None:
        lines = run_command("seq 1 100").splitlines()
        self.assertEqual((lines[0], lines[-2], lines[-1]), ("1", "... 60 more lines", "exit 0"))

    def test_card_shows_output_under_its_step(self) -> None:
        check = Check.from_json({"id": "E1", "title": "t", "steps": ["`echo a`"], "expect": "x"})
        self.assertIn("      a", str(card_text(check, {}, {}, {0: "a"})))


class ApiTest(unittest.TestCase):
    def test_service_state_words(self) -> None:
        base = {"name": "x", "url": "", "manual": False, "needs_prepare": False}
        cases = [({"up": True, "running": True, "exit_code": None}, "up"),
                 ({"up": False, "running": True, "exit_code": None}, "starting"),
                 ({"up": False, "running": False, "exit_code": 2}, "exited"),
                 ({"up": False, "running": False, "exit_code": 0}, "stopped")]
        for fields, expected in cases:
            self.assertEqual(Service.from_json({**base, **fields}).state, expected)

    def test_port_and_health_words(self) -> None:
        base = {"name": "x", "manual": False, "needs_prepare": False, "exit_code": None}
        cases = [({"url": "http://h:8080", "up": True, "running": True}, "8080", "healthy"),
                 ({"url": "", "up": False, "running": True}, "", "waiting"),
                 ({"url": "postgresql://localhost:5435", "up": False, "running": False}, "5435", "down"),
                 ({"url": "", "up": False, "running": False, "manual": True}, "", "n/a")]
        for fields, port, health in cases:
            service = Service.from_json({**base, **fields})
            self.assertEqual((service.port, service.health), (port, health))

    def test_unreachable_console_raises_console_error(self) -> None:
        with self.assertRaises(ConsoleError):
            ConsoleApi("http://127.0.0.1:9").state()

    def test_the_saved_token_goes_to_this_machine_only(self) -> None:
        with tempfile.TemporaryDirectory() as home, patch.dict(os.environ, {"XDG_STATE_HOME": home}), \
                patch("scripts.tui.api.DIRECT.open", side_effect=lambda *a, **k: io.BytesIO(b"{}")) as urlopen:
            def sent(base: str) -> str | None:
                ConsoleApi(base).refresh()
                return urlopen.call_args.args[0].get_header("X-console-token")

            self.assertIsNone(sent("http://localhost:3999"))
            token_file = Path(home) / "munserv-console" / "token"
            token_file.parent.mkdir()
            token_file.write_text("abc\n", encoding="utf-8")
            self.assertEqual(sent("http://localhost:3999"), "abc")
            self.assertEqual(sent("http://127.0.0.1:3999"), "abc")
            self.assertIsNone(sent("http://localhost.example.com:3999"))


async def wait_for(pilot, condition, timeout: float = 5.0) -> None:
    loop = asyncio.get_running_loop()
    deadline = loop.time() + timeout
    while not condition():
        if loop.time() > deadline:
            raise AssertionError("condition not met within the timeout")
        await pilot.pause(0.05)


if __name__ == "__main__":
    unittest.main(verbosity=1)
