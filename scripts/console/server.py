"""The factory console HTTP server: a JSON API plus static files. Localhost only in local mode; in
remote mode (remote.py) it listens on the LAN and every non-loopback request needs the access token.

Same request-safety posture as the old eyeball dashboard: an Origin header naming anything other
than this server is rejected (no CORS preflight would stop a same-page POST otherwise), and every
POST must carry an explicit `application/json` Content-Type.
"""
from __future__ import annotations

import json
import mimetypes
import signal
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

from . import autocheck, closing, cost, ensure, eyeball, github, knowledge, mobile, network, release, remote, services, showcase, showcase_reset
from .config import CONFIG, ROOT
from .gitops import ApiError, CommandError, checkout_branch, current_branch, current_sha, default_checkout, \
    ensure_checked_out, is_worktree, local_files_copied, resolve_checkout_dir, validate_branch, validate_name

UI_DIR = Path(__file__).resolve().parent / "ui"


def _load_yaml_or_empty(fn):
    try:
        return fn()
    except Exception:  # noqa: BLE001 - a knowledge-source hiccup must not break the whole page
        return None


class Handler(BaseHTTPRequestHandler):
    checkout: Path = default_checkout()
    checkout_notice: str | None = None

    def log_message(self, *args):  # quiet
        pass

    def _json(self, obj, status=200):
        body = json.dumps(obj).encode("utf-8")
        try:
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            # The browser closed the connection mid-response (tab reload, poll cancelled); nothing to do.
            pass

    def _read_json(self) -> dict:
        length = int(self.headers.get("Content-Length", 0))
        if not length:
            return {}
        return json.loads(self.rfile.read(length) or b"{}")

    def _allowed_origins(self) -> set[str]:
        return remote.allowed_origins(self.server.server_address[1])

    def _authorize(self, query: dict) -> str:
        """How this request got in (see remote.granted_by); raises a 403 when it must be refused."""
        via = remote.granted_by(self.client_address[0], self.headers, query)
        if via is None:
            raise ApiError("access token required", 403)
        return via

    def _redirect_with_cookie(self, location: str) -> None:
        self.send_response(302)
        self.send_header("Location", location)
        self.send_header("Set-Cookie", remote.cookie_header(remote.token()))
        self.send_header("Content-Length", "0")
        self.end_headers()

    def _reject_cross_origin(self) -> None:
        origin = self.headers.get("Origin")
        if origin and origin not in self._allowed_origins():
            raise ApiError("cross-origin request rejected", 403)

    def _require_json_content_type(self) -> None:
        content_type = (self.headers.get("Content-Type") or "").split(";", 1)[0].strip()
        if content_type != "application/json":
            raise ApiError("Content-Type must be application/json", 403)

    # --- static files --------------------------------------------------

    def _serve_static(self, rel_path: str) -> bool:
        path = (UI_DIR / rel_path.lstrip("/")).resolve()
        if UI_DIR.resolve() not in path.parents and path != UI_DIR.resolve():
            return False
        if not path.is_file():
            return False
        mime, _ = mimetypes.guess_type(str(path))
        data = path.read_bytes()
        self.send_response(200)
        self.send_header("Content-Type", mime or "application/octet-stream")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)
        return True

    # --- routing ---------------------------------------------------------

    def do_GET(self):
        try:
            self._reject_cross_origin()
            parsed = urlparse(self.path)
            path = parsed.path
            query = parse_qs(parsed.query)
            if self._authorize(query) == "query" and not path.startswith("/api/"):
                return self._redirect_with_cookie(path)
            if path == "/" or path == "/index.html":
                return self._require_ok(self._serve_static("index.html"))
            if path.startswith("/api/"):
                return self._route_get(path, query)
            if self._serve_static(path):
                return
            self.send_response(404)
            self.end_headers()
        except ApiError as e:
            self._json({"ok": False, "error": str(e)}, e.status)
        except Exception as e:  # noqa: BLE001 - never let a request bring the server down
            self._json({"ok": False, "error": str(e)}, 500)

    def _require_ok(self, served: bool) -> None:
        if not served:
            self.send_response(404)
            self.end_headers()

    def _route_get(self, path: str, qs: dict) -> None:
        if path == "/api/state":
            return self._api_state()
        if path == "/api/remote":
            local_caller = remote.is_loopback(self.client_address[0])
            snapshot = remote.snapshot(self.server.server_address[1], local_caller)
            try:
                snapshot["showcase"] = showcase.remote_block(local_caller)
            except ApiError as e:  # a bad setting of the showcase must not hide the other links
                snapshot["showcase"] = {"error": str(e)}
            return self._json(snapshot)
        if path == "/api/github":
            return self._json(github.get_snapshot())
        if path == "/api/knowledge":
            return self._api_knowledge()
        if path == "/api/cost":
            return self._json(cost.get_snapshot())
        if path == "/api/release":
            return self._json(release.get_snapshot())
        if path == "/api/eyeball/candidates":
            candidates = eyeball.build_candidates(force=bool(qs.get("refresh")))
            for c in candidates:
                c["results"] = eyeball.load_results(self.checkout, c["id"])
            return self._json({"candidates": candidates, "accounts": CONFIG.accounts_config})
        if path == "/api/eyeball/evidence":
            name = (qs.get("file") or [""])[0]
            return self._serve_evidence(name)
        if path == "/api/mobile/devices":
            devices = mobile.devices()
            lan_ip = network.lan_ip()
            api_port = mobile.api_port()
            web_cfg = services.services_config().get("web")
            web_up = bool(web_cfg and web_cfg.get("health") and services.health_ok(web_cfg["health"]))
            return self._json({
                "devices": mobile.describe_devices(devices),
                "min_android_sdk": mobile.MIN_ANDROID_SDK,
                "lan_ip": lan_ip,
                "api_port": api_port,
                "showcase_api_port": showcase.cfg()["backend_port"],
                "emulator_host": mobile.emulator_host(),
                "reachability": mobile.reachability_snapshot(devices, lan_ip, api_port, web_up),
            })
        if path == "/api/log":
            name = validate_name((qs.get("name") or [""])[0], "service name")
            kind = (qs.get("kind") or ["start"])[0]
            log = services.prepare_log(self.checkout, name) if kind == "prepare" else services.tail_log(self.checkout, name)
            return self._json({"log": log})
        self.send_response(404)
        self.end_headers()

    def _serve_evidence(self, name: str) -> None:
        """A screenshot an auto check saved: `<candidate>/<check id>.png` under the checkout's evidence dir."""
        root = (self.checkout / ".console" / autocheck.EVIDENCE_DIR).resolve()
        target = (root / name).resolve()
        if root not in target.parents or target.suffix != ".png" or not target.is_file():
            raise ApiError(f"no such evidence: {name!r}", 404)
        body = target.read_bytes()
        self.send_response(200)
        self.send_header("Content-Type", "image/png")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _api_knowledge(self):
        self._json({
            "concepts": _load_yaml_or_empty(knowledge.domain_concepts) or [],
            "requirements": _load_yaml_or_empty(knowledge.requirements_summary) or [],
            "adrs": _load_yaml_or_empty(knowledge.adr_list) or [],
            "registry": _load_yaml_or_empty(knowledge.registry_pages) or [],
            "tokens": _load_yaml_or_empty(knowledge.color_tokens) or {},
            "canvases": _load_yaml_or_empty(knowledge.design_canvases) or [],
            "fetched_at": time.time(),
        })

    def _api_state(self):
        self._json({
            "checkout": {"path": str(self.checkout), "branch": current_branch(self.checkout),
                         "sha": current_sha(self.checkout), "is_worktree": is_worktree(self.checkout),
                         "notice": self.checkout_notice,
                         "local_files_copied": local_files_copied(self.checkout)},
            "services": services.state_snapshot(self.checkout),
            "jobs": services.jobs_snapshot(),
            "showcase": showcase.snapshot(),
            "otp": services.latest_otp(self.checkout),
            "project": {"name": CONFIG.name, "accent": CONFIG.accent, "links": CONFIG.links,
                        "sections": {s: CONFIG.section_enabled(s) for s in
                                     ("overview", "knowledge", "design", "eyeball", "release", "cost")}},
            "fetched_at": time.time(),
        })

    def do_POST(self):
        try:
            self._reject_cross_origin()
            self._authorize(parse_qs(urlparse(self.path).query))
            self._require_json_content_type()
            self._route_post(self.path, self._read_json())
        except ApiError as e:
            self._json({"ok": False, "error": str(e)}, e.status)
        except CommandError as e:
            self._json({"ok": False, "error": str(e)}, 500)
        except Exception as e:  # noqa: BLE001 - never let a request bring the server down
            self._json({"ok": False, "error": str(e)}, 500)

    def _route_post(self, path: str, body: dict) -> None:
        if path == "/api/refresh":
            github.refresh_now()
            release.refresh_now()
            eyeball.build_candidates(force=True)
            return self._json({"ok": True})
        if path == "/api/checkout":
            branch = validate_branch(body.get("branch", ""))
            branch = checkout_branch(self.checkout, branch)
            return self._json({"ok": True, "branch": branch})
        if path == "/api/prepare":
            name = validate_name(body.get("name", ""), "service name")
            branch = body.get("branch")
            if branch:
                ensure_checked_out(self.checkout, validate_branch(branch))
            job = services.start_prepare(name, self.checkout)
            return self._json({"ok": True, "job": job})
        if path == "/api/service/start":
            name = validate_name(body.get("name", ""), "service name")
            if showcase.owns(name):
                showcase.refuse_while_resetting()
                return self._json({"ok": True, "message": "; ".join(showcase.start(self.checkout, (name,)))})
            msg = services.start_service(name, self.checkout)
            return self._json({"ok": True, "message": msg})
        if path in ("/api/showcase/update", "/api/showcase/start", "/api/showcase/stop"):
            showcase.refuse_while_resetting()
        if path == "/api/showcase/update":
            try:
                sha = showcase.update()
            except CommandError as e:
                raise ApiError(str(e), 409) from e
            return self._json({"ok": True, "message": f"showcase worktree at origin/master {sha}"})
        if path == "/api/showcase/build":
            return self._json({"ok": True, "job": showcase.start_build(self.checkout)})
        if path == "/api/showcase/start":
            return self._json({"ok": True, "message": "; ".join(showcase.start(self.checkout))})
        if path == "/api/showcase/stop":
            return self._json({"ok": True, "message": "; ".join(showcase.stop(self.checkout))})
        if path == "/api/showcase/reset":
            return self._json({"ok": True, "job": showcase_reset.start_reset(self.checkout)})
        if path == "/api/showcase/check":
            return self._json({"ok": True, "job": showcase_reset.start_check(self.checkout)})
        if path == "/api/service/stop":
            name = validate_name(body.get("name", ""), "service name")
            if showcase.owns(name):
                showcase.refuse_while_resetting()
            msg = services.stop_service(name, self.checkout)
            return self._json({"ok": True, "message": msg})
        if path == "/api/service/start-required":
            names = [validate_name(n, "service name") for n in body.get("names", [])]
            branch = body.get("branch")
            if branch:
                ensure_checked_out(self.checkout, validate_branch(branch))
            messages = [services.start_service(n, self.checkout) for n in names]
            return self._json({"ok": True, "messages": messages})
        if path == "/api/mobile/install":
            device_id = mobile.validate_device_id(body.get("device_id", ""))
            if body.get("source") == "showcase":
                if not showcase.checkout().is_dir():
                    raise ApiError("The demo worktree does not exist yet; update it first", 409)
                job = mobile.start_install(device_id, showcase.checkout(), showcase.cfg()["backend_port"], self.checkout)
                return self._json({"ok": True, "job": job})
            branch = body.get("branch")
            if branch:
                ensure_checked_out(self.checkout, validate_branch(branch))
            job = mobile.start_install(device_id, self.checkout)
            return self._json({"ok": True, "job": job})
        if path == "/api/mobile/pair":
            message = mobile.pair(body.get("address", ""), body.get("code", ""))
            return self._json({"ok": True, "message": message})
        if path == "/api/mobile/connect":
            return self._json({"ok": True, "message": mobile.connect(body.get("address", ""))})
        if path == "/api/mobile/launch":
            return self._json({"ok": True, "message": mobile.launch_app(body.get("device_id", ""))})
        if path == "/api/mobile/logcat":
            message = mobile.start_logcat(body.get("device_id", ""), self.checkout)
            return self._json({"ok": True, "message": message})
        if path == "/api/mobile/logcat/stop":
            return self._json({"ok": True, "message": mobile.stop_logcat(self.checkout)})
        if path == "/api/mobile/run":
            device_id = mobile.validate_device_id(body.get("device_id", ""))
            branch = body.get("branch")
            if branch:
                ensure_checked_out(self.checkout, validate_branch(branch))
            message = mobile.start_run(device_id, self.checkout)
            return self._json({"ok": True, "message": message})
        if path == "/api/eyeball/ensure":
            pr = body.get("pr")
            if not isinstance(pr, int) or pr < 1:
                raise ApiError(f"invalid pr: {pr!r}", 400)
            result = ensure.ensure(pr, self.checkout, self.server.server_address[1])
            return self._json({"ok": True, **result})
        if path == "/api/eyeball/auto":
            candidate_id = validate_name(body.get("candidate", ""), "candidate")
            candidate = next((c for c in eyeball.build_candidates(False) if c["id"] == candidate_id), None)
            if not candidate:
                return self._json({"ok": False, "error": "unknown candidate"}, 404)
            data = autocheck.run_auto_checks(candidate, eyeball.load_results(self.checkout, candidate_id), self.checkout)
            eyeball.save_results(self.checkout, candidate_id, data)
            return self._json({"ok": True, "data": data})
        if path == "/api/eyeball/save":
            candidate_id = validate_name(body.get("candidate", ""), "candidate")
            eyeball.save_results(self.checkout, candidate_id, body.get("data", {}))
            return self._json({"ok": True})
        if path == "/api/eyeball/submit":
            candidate_id = validate_name(body.get("candidate", ""), "candidate")
            eyeball.begin_submit(candidate_id)
            try:
                candidate = next((c for c in eyeball.build_candidates(False) if c["id"] == candidate_id), None)
                if not candidate:
                    return self._json({"ok": False, "error": "unknown candidate"}, 404)
                data = eyeball.load_results(self.checkout, candidate_id)
                data = eyeball.submit(candidate, data, self.checkout)
                return self._json({"ok": True, "data": data, "closes": closing.submitted(candidate, data)})
            finally:
                eyeball.end_submit(candidate_id)
        self.send_response(404)
        self.end_headers()


def _raise_system_exit(signum, frame):  # noqa: ARG001 - signal handler signature
    raise SystemExit(0)


def run(port: int | None = None, checkout: Path | None = None, for_check: bool = False) -> int:
    """`for_check`: the console was started for one eyeball and ends when that is over (closing.py)."""
    port = port or CONFIG.port
    if checkout:
        Handler.checkout, Handler.checkout_notice = checkout, None
    else:
        Handler.checkout, Handler.checkout_notice = resolve_checkout_dir(default_checkout())
    Handler.checkout.mkdir(parents=True, exist_ok=True)
    github.start_refresher(port)
    release.start_refresher()
    server = ThreadingHTTPServer((remote.listen_address(), port), Handler)
    signal.signal(signal.SIGTERM, _raise_system_exit)
    print(f"factory console: {remote.local_url(port)}", flush=True)
    if remote.enabled():
        print(f"remote eyeball: listening on {remote.listen_address()}; LAN link {remote.console_url(port, with_token=True)}", flush=True)
    print(f"checkout under test: {Handler.checkout}", flush=True)
    if for_check:
        closing.console_started()
    threading.Thread(target=closing.watch, daemon=True,
                     args=(lambda: Handler.checkout, ensure.ensure_lock, server.shutdown if for_check else None)).start()
    try:
        server.serve_forever()
    except (KeyboardInterrupt, SystemExit):
        pass
    finally:
        closing.close(Handler.checkout)
        services.stop_all(Handler.checkout)
    return 0
