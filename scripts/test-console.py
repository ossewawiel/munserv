#!/usr/bin/env python3
"""Unit tests for scripts/console/*.py.

No network, no `gh`, no server: exercises the pure functions directly. Extends (does not replace)
the old scripts/test-eyeball.py test list -- the handoff-matching, request-safety and detached-
worktree tests carry over unchanged in spirit, now against the console package, plus new tests for
config defaults, service prepare detection and knowledge parsing.

Usage: python3 scripts/test-console.py
"""
from __future__ import annotations

import importlib.util
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import PropertyMock, patch

import yaml

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts"))

from console import autocheck, closing, cost, demo_input, ensure, eyeball, gitops, inbox, knowledge, mobile, network, remote, services, showcase, showcase_mail, showcase_reset, smoke_run  # noqa: E402
from console.config import Config  # noqa: E402
from console.pipeline import classify_pr  # noqa: E402
from console.server import Handler  # noqa: E402

# The tests describe a Linux machine; the ones about WSL set this themselves.
os.environ.pop("WSL_DISTRO_NAME", None)
remote.KERNEL_RELEASE_FILE = ROOT / "no-such-file"


def _script(name: str):
    spec = importlib.util.spec_from_file_location(name.replace("-", "_") + "_cli", ROOT / "scripts" / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


showcase_cli = _script("showcase")
dev_seed = _script("dev-seed")
# scripts/test-fake-ai.py has no step of its own in CI
_fake_ai_tests = _script("test-fake-ai")
FakeAiTests = _fake_ai_tests.FakeAiTests
FakeAiProcessTests = _fake_ai_tests.FakeAiProcessTests
SaveAiKeyTests = _fake_ai_tests.SaveAiKeyTests


def head_feature_names() -> list[str]:
    out = subprocess.check_output(
        ["git", "-C", str(ROOT), "ls-tree", "-r", "--name-only", "HEAD", "--", "specs/features"],
        text=True,
    )
    return out.splitlines()


class MatchHandoffTests(unittest.TestCase):
    def test_finds_w29_in_the_real_tree(self):
        names = head_feature_names()
        path = eyeball.match_handoff(names, "W29")
        self.assertIsNotNone(path)
        self.assertTrue(path.endswith("044-W29-support-grant-login-web.md"), path)

    def test_finds_b9_in_the_real_tree(self):
        names = head_feature_names()
        path = eyeball.match_handoff(names, "B9")
        self.assertIsNotNone(path)
        self.assertTrue(path.endswith("068-B9-support-grant-login-backend.md"), path)

    def test_finds_a_mobile_story_by_the_same_convention(self):
        names = [
            "specs/features/pod-chief-bootstrap/completed/044-W29-support-grant-login-web.md",
            "specs/features/onboarding/003-M1-login-mobile.md",
            "specs/features/onboarding/002-M10-other-mobile.md",  # must not falsely match M1
        ]
        path = eyeball.match_handoff(names, "M1")
        self.assertEqual(path, "specs/features/onboarding/003-M1-login-mobile.md")

    def test_does_not_match_a_longer_story_id_as_a_prefix(self):
        names = ["specs/features/x/001-B10-admin-welcome-message-backend.md"]
        self.assertIsNone(eyeball.match_handoff(names, "B1"))

    def test_matches_legacy_naming_with_no_numeric_prefix(self):
        names = ["specs/features/pod-chief-bootstrap/completed/W25-backend-handoff.md"]
        self.assertEqual(eyeball.match_handoff(names, "W25"),
                          "specs/features/pod-chief-bootstrap/completed/W25-backend-handoff.md")

    def test_returns_none_when_nothing_matches(self):
        names = head_feature_names()
        self.assertIsNone(eyeball.match_handoff(names, "W9999"))


class EyeballBlockTests(unittest.TestCase):
    def test_parses_the_worked_example(self):
        text = Path(ROOT / "specs/features/pod-chief-bootstrap/completed/044-W29-support-grant-login-web.md").read_text()
        fm, body = eyeball.frontmatter_and_body(text)
        self.assertEqual(fm.get("story"), "W29")
        checks = eyeball.eyeball_block(body)
        ids = [c["id"] for c in checks]
        self.assertEqual(ids, ["E1", "E2", "E3"])

    def test_raises_on_malformed_yaml_rather_than_dropping_silently(self):
        body = "## Eyeball\n```yaml\nid: [this is not a list of checks\n```\n"
        with self.assertRaises(eyeball.EyeballParseError):
            eyeball.eyeball_block(body)

    def test_raises_when_block_is_not_a_list_of_dicts_with_id(self):
        body = "## Eyeball\n```yaml\n- not_an_id: oops\n```\n"
        with self.assertRaises(eyeball.EyeballParseError):
            eyeball.eyeball_block(body)

    def test_missing_block_returns_empty_list_not_an_error(self):
        self.assertEqual(eyeball.eyeball_block("no eyeball section here"), [])


class ValidateNameTests(unittest.TestCase):
    def test_accepts_a_pr_candidate_id(self):
        self.assertEqual(gitops.validate_name("pr-100", "candidate"), "pr-100")

    def test_accepts_the_smoke_candidate_id(self):
        self.assertEqual(gitops.validate_name("smoke", "candidate"), "smoke")

    def test_rejects_a_path_traversal_attempt(self):
        with self.assertRaises(gitops.ApiError):
            gitops.validate_name("../../etc/passwd", "candidate")

    def test_rejects_a_slash(self):
        with self.assertRaises(gitops.ApiError):
            gitops.validate_name("a/b", "service name")

    def test_rejects_empty(self):
        with self.assertRaises(gitops.ApiError):
            gitops.validate_name("", "candidate")

    def test_validate_branch_allows_slashes(self):
        self.assertEqual(gitops.validate_branch("feat/console-testing"), "feat/console-testing")

    def test_validate_branch_rejects_leading_dash(self):
        with self.assertRaises(gitops.ApiError):
            gitops.validate_branch("--upload-pack=evil")


class SubmitGuardTests(unittest.TestCase):
    def test_submit_refuses_when_nothing_is_ticked(self):
        candidate = {
            "id": "smoke", "kind": "smoke", "number": None, "story": "SMOKE", "platform": "web",
            "url": "", "checks": [{"id": "S1", "title": "t", "as": "none", "services": [],
                                    "url": "", "steps": [], "expect": "e"}],
        }
        data = {"candidate": "smoke", "checks": {}, "observations": []}
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(gitops.ApiError):
                eyeball.submit(candidate, data, Path(d))


class SubmitImprovementTests(unittest.TestCase):
    """A check ticked Pass, with a note, and "File as improvement" checked must file a
    `type:feature` issue on submit -- same title format and body shape as a failed check's
    `type:bug` issue, and the submission's per-check result and PR comment table must both carry
    an "improvement" marker."""

    def test_a_passing_check_marked_improvement_files_a_type_feature_issue(self):
        candidate = {
            "id": "smoke", "kind": "smoke", "number": None, "story": "SMOKE", "platform": "web",
            "url": "", "checks": [{"id": "S1", "title": "Some check", "as": "none", "services": [],
                                    "url": "", "steps": [], "expect": "e"}],
        }
        data = {
            "candidate": "smoke",
            "checks": {"S1": {"result": "pass", "note": "would make a nice shortcut",
                               "file_as_improvement": True, "issue_url": None}},
            "observations": [],
        }
        original_ensure_labels = eyeball.ensure_labels
        original_search = eyeball.search_open_issues
        original_run_captured = eyeball.run_captured
        eyeball.ensure_labels = lambda: None
        eyeball.search_open_issues = lambda prefix: []
        captured = {}

        class FakeResult:
            stdout = "https://github.com/x/y/issues/42\n"

        def fake_run_captured(args, cwd=None, check=True):
            captured["args"] = args
            return FakeResult()

        eyeball.run_captured = fake_run_captured
        try:
            with tempfile.TemporaryDirectory() as d:
                result = eyeball.submit(candidate, data, Path(d))
        finally:
            eyeball.ensure_labels = original_ensure_labels
            eyeball.search_open_issues = original_search
            eyeball.run_captured = original_run_captured

        self.assertEqual(result["checks"]["S1"]["issue_url"], "https://github.com/x/y/issues/42")
        self.assertFalse(result["checks"]["S1"]["issue_reused"])
        args = captured["args"]
        title = args[args.index("--title") + 1]
        self.assertEqual(title, "[Eyeball] SMOKE S1: Some check")
        body = args[args.index("--body") + 1]
        self.assertIn("would make a nice shortcut", body)
        self.assertTrue(any("type:feature" in a for a in args))
        self.assertFalse(any(a.startswith("type:bug") or ",type:bug" in a for a in args))

    def test_a_passing_check_without_the_improvement_flag_files_no_issue(self):
        candidate = {
            "id": "smoke", "kind": "smoke", "number": None, "story": "SMOKE", "platform": "web",
            "url": "", "checks": [{"id": "S1", "title": "Some check", "as": "none", "services": [],
                                    "url": "", "steps": [], "expect": "e"}],
        }
        data = {
            "candidate": "smoke",
            "checks": {"S1": {"result": "pass", "note": "worked fine", "issue_url": None}},
            "observations": [],
        }
        original_ensure_labels = eyeball.ensure_labels
        eyeball.ensure_labels = lambda: None
        try:
            with tempfile.TemporaryDirectory() as d:
                result = eyeball.submit(candidate, data, Path(d))
        finally:
            eyeball.ensure_labels = original_ensure_labels
        self.assertIsNone(result["checks"]["S1"].get("issue_url"))


class StartServiceGuardTests(unittest.TestCase):
    """Starting a service before anything has been checked out must fail with a 409 ApiError, not
    a raw FileNotFoundError from Popen."""

    def test_missing_checkout_dir_raises_409_not_a_traceback(self):
        original = services.services_config
        services.services_config = lambda: {
            "db": {"cwd": "infrastructure/docker", "start": "true", "health": "tcp:1"}
        }
        try:
            with tempfile.TemporaryDirectory() as d:
                checkout = Path(d) / "not-checked-out-yet"
                checkout.mkdir()
                with self.assertRaises(gitops.ApiError) as ctx:
                    services.start_service("db", checkout)
                self.assertEqual(ctx.exception.status, 409)
        finally:
            services.services_config = original

    def test_existing_cwd_is_not_blocked(self):
        original = services.services_config
        services.services_config = lambda: {"ok": {"cwd": ".", "start": "true", "health": "tcp:1"}}
        try:
            with tempfile.TemporaryDirectory() as d:
                checkout = Path(d)
                msg = services.start_service("ok", checkout)
                self.assertIn("starting", msg)
                services._processes["ok"].wait(timeout=5)
                services.stop_service("ok", checkout)
        finally:
            services.services_config = original


class PrepareTests(unittest.TestCase):
    def test_needed_when_marker_missing(self):
        original = services.services_config
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d)
            (checkout / "web").mkdir()
            services.services_config = lambda: {
                "web": {"cwd": "web", "start": "true", "health": "tcp:1",
                        "prepare": {"marker": "node_modules", "command": "true"}}
            }
            try:
                self.assertTrue(services.prepare_needed("web", checkout))
                (checkout / "web" / "node_modules").mkdir()
                self.assertFalse(services.prepare_needed("web", checkout))
            finally:
                services.services_config = original

    def test_needed_when_lockfile_newer_than_marker(self):
        original = services.services_config
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d)
            web = checkout / "web"
            web.mkdir()
            (web / "node_modules").mkdir()
            (web / "pnpm-lock.yaml").write_text("x", encoding="utf-8")
            import os
            import time as time_mod
            os.utime(web / "node_modules", (time_mod.time() - 100, time_mod.time() - 100))
            services.services_config = lambda: {
                "web": {"cwd": "web", "start": "true", "health": "tcp:1",
                        "prepare": {"marker": "node_modules", "newer_than": "pnpm-lock.yaml", "command": "true"}}
            }
            try:
                self.assertTrue(services.prepare_needed("web", checkout))
            finally:
                services.services_config = original

    def test_not_needed_without_a_prepare_block(self):
        original = services.services_config
        services.services_config = lambda: {"db": {"cwd": ".", "start": "true", "health": "tcp:1"}}
        try:
            with tempfile.TemporaryDirectory() as d:
                self.assertFalse(services.prepare_needed("db", Path(d)))
        finally:
            services.services_config = original

    def test_run_prepare_job_reaches_success(self):
        original = services.services_config
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d)
            (checkout / "svc").mkdir()
            services.services_config = lambda: {
                "svc": {"cwd": "svc", "start": "true", "health": "tcp:1", "prepare": {"command": "true"}}
            }
            try:
                job = services.start_prepare("svc", checkout)
                for _ in range(50):
                    jobs = {j["id"]: j for j in services.jobs_snapshot()}
                    if jobs[job["id"]]["status"] != "running":
                        break
                    import time as time_mod
                    time_mod.sleep(0.05)
                jobs = {j["id"]: j for j in services.jobs_snapshot()}
                self.assertEqual(jobs[job["id"]]["status"], "success")
            finally:
                services.services_config = original


class DetachedWorktreeTests(unittest.TestCase):
    """The console checkout must never claim a branch name: factory agents hold feature branches
    checked out in their own worktrees, so `git worktree add <dir> <branch>` (or `-B`) fails with
    "already used by worktree". Adding and switching detached against `origin/<branch>` never
    touches that ref."""

    def test_worktree_add_is_detached_against_origin_never_claims_the_branch(self):
        args = gitops.worktree_add_args(Path("/tmp/checkout"), "feat/console-testing")
        self.assertIn("--detach", args)
        self.assertIn("origin/feat/console-testing", args)
        self.assertNotIn("-B", args)
        self.assertNotIn("feat/console-testing", args[:-1])

    def test_worktree_switch_is_detached_against_origin(self):
        fetch, switch = gitops.worktree_switch_args(Path("/tmp/checkout"), "W29")
        self.assertEqual(fetch, ["git", "-C", "/tmp/checkout", "fetch", "origin", "W29"])
        self.assertIn("--detach", switch)
        self.assertIn("origin/W29", switch)
        self.assertNotIn("-B", switch)

    def test_branch_state_file_round_trips_the_requested_branch(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d)
            self.assertEqual(gitops.current_branch(checkout), "")
            gitops.branch_state_file(checkout).parent.mkdir(parents=True, exist_ok=True)
            gitops.branch_state_file(checkout).write_text("W29", encoding="utf-8")
            self.assertEqual(gitops.current_branch(checkout), "W29")

    def test_current_sha_is_empty_when_not_a_worktree(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(gitops.current_sha(Path(d)), "")

    def test_preserves_and_restores_state_around_worktree_add(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "checkout"
            (checkout / ".console" / "results").mkdir(parents=True)
            (checkout / ".console" / "results" / "pr-1.json").write_text("{}", encoding="utf-8")

            tmp = gitops._preserve_state(checkout)
            self.assertIsNotNone(tmp)
            self.assertFalse((checkout / ".console").exists())
            self.assertTrue((tmp / "results" / "pr-1.json").exists())

            checkout.rmdir()
            checkout.mkdir()

            gitops._restore_state(checkout, tmp)
            self.assertTrue((checkout / ".console" / "results" / "pr-1.json").exists())

    def test_no_preserved_state_when_directory_has_other_content(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "checkout"
            (checkout / ".console").mkdir(parents=True)
            (checkout / "something-else.txt").write_text("x", encoding="utf-8")
            self.assertIsNone(gitops._preserve_state(checkout))


class ResolveCheckoutDirTests(unittest.TestCase):
    """A configured checkout_dir rename must not orphan an existing checkout: if the configured
    directory is not yet a real worktree but a pre-rename legacy directory already is, the legacy
    one is reused instead of starting a second checkout alongside it."""

    def _make_worktree_like(self, path: Path) -> None:
        path.mkdir(parents=True, exist_ok=True)
        (path / ".git").write_text("gitdir: /somewhere", encoding="utf-8")

    def test_uses_preferred_when_it_is_already_a_worktree(self):
        with tempfile.TemporaryDirectory() as d:
            preferred = Path(d) / "munserv-console"
            self._make_worktree_like(preferred)
            resolved, notice = gitops.resolve_checkout_dir(preferred)
            self.assertEqual(resolved, preferred)
            self.assertIsNone(notice)

    def test_falls_back_to_legacy_when_preferred_is_not_yet_a_worktree(self):
        original = gitops.CONFIG
        with tempfile.TemporaryDirectory() as d:
            legacy = Path(d) / "munserv-eyeball"
            self._make_worktree_like(legacy)
            preferred = Path(d) / "munserv-console"  # not a worktree: never checked out

            class _Cfg:
                legacy_checkout_dir = legacy

            gitops.CONFIG = _Cfg()
            try:
                resolved, notice = gitops.resolve_checkout_dir(preferred)
                self.assertEqual(resolved, legacy)
                self.assertIsNotNone(notice)
                self.assertIn(str(legacy), notice)
            finally:
                gitops.CONFIG = original

    def test_uses_preferred_when_neither_is_a_worktree(self):
        original = gitops.CONFIG
        with tempfile.TemporaryDirectory() as d:
            legacy = Path(d) / "munserv-eyeball"
            preferred = Path(d) / "munserv-console"

            class _Cfg:
                legacy_checkout_dir = legacy

            gitops.CONFIG = _Cfg()
            try:
                resolved, notice = gitops.resolve_checkout_dir(preferred)
                self.assertEqual(resolved, preferred)
                self.assertIsNone(notice)
            finally:
                gitops.CONFIG = original


class EnsureCheckedOutTests(unittest.TestCase):
    def test_skips_the_checkout_when_already_on_the_requested_branch(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "checkout"
            checkout.mkdir()
            (checkout / ".git").write_text("gitdir: /somewhere", encoding="utf-8")
            gitops.branch_state_file(checkout).parent.mkdir(parents=True, exist_ok=True)
            gitops.branch_state_file(checkout).write_text("master", encoding="utf-8")

            original = gitops.checkout_branch
            gitops.checkout_branch = lambda *a, **k: self.fail("must not re-run checkout")
            try:
                self.assertEqual(gitops.ensure_checked_out(checkout, "master"), "master")
            finally:
                gitops.checkout_branch = original

    def test_runs_the_checkout_when_the_folder_does_not_exist_yet(self):
        # The exact regression: pressing Start (or Prepare) directly, with nothing ever checked
        # out, must trigger a real checkout rather than raising "Check out a branch first".
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "not-yet-checked-out"
            calls = []
            original = gitops.checkout_branch
            gitops.checkout_branch = lambda co, branch: calls.append((co, branch)) or branch
            try:
                result = gitops.ensure_checked_out(checkout, "master")
                self.assertEqual(result, "master")
                self.assertEqual(calls, [(checkout, "master")])
            finally:
                gitops.checkout_branch = original

    def test_runs_the_checkout_when_on_a_different_branch(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "checkout"
            checkout.mkdir()
            (checkout / ".git").write_text("gitdir: /somewhere", encoding="utf-8")
            gitops.branch_state_file(checkout).parent.mkdir(parents=True, exist_ok=True)
            gitops.branch_state_file(checkout).write_text("feat/other", encoding="utf-8")

            calls = []
            original = gitops.checkout_branch
            gitops.checkout_branch = lambda co, branch: calls.append((co, branch)) or branch
            try:
                result = gitops.ensure_checked_out(checkout, "master")
                self.assertEqual(result, "master")
                self.assertEqual(calls, [(checkout, "master")])
            finally:
                gitops.checkout_branch = original

    def test_wraps_a_failed_checkout_as_a_409_with_the_git_error_text(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "not-yet-checked-out"
            original = gitops.checkout_branch

            def _boom(co, branch):
                raise gitops.CommandError("fatal: couldn't find remote ref origin/nope")

            gitops.checkout_branch = _boom
            try:
                with self.assertRaises(gitops.ApiError) as ctx:
                    gitops.ensure_checked_out(checkout, "nope")
                self.assertEqual(ctx.exception.status, 409)
                self.assertIn("couldn't find remote ref", str(ctx.exception))
            finally:
                gitops.checkout_branch = original


class _FakeServer:
    def __init__(self, port):
        self.server_address = ("localhost", port)


class _FakeHandler:
    _allowed_origins = Handler._allowed_origins
    _reject_cross_origin = Handler._reject_cross_origin
    _require_json_content_type = Handler._require_json_content_type

    def __init__(self, headers, port=3999):
        self.headers = headers
        self.server = _FakeServer(port)


class RequestSafetyTests(unittest.TestCase):
    def test_rejects_a_foreign_origin(self):
        handler = _FakeHandler({"Origin": "https://evil.example"})
        with self.assertRaises(gitops.ApiError) as ctx:
            handler._reject_cross_origin()
        self.assertEqual(ctx.exception.status, 403)

    def test_allows_no_origin_header(self):
        _FakeHandler({})._reject_cross_origin()

    def test_allows_localhost_on_the_serving_port(self):
        _FakeHandler({"Origin": "http://localhost:3999"}, port=3999)._reject_cross_origin()

    def test_allows_127_0_0_1_on_the_serving_port(self):
        _FakeHandler({"Origin": "http://127.0.0.1:3999"}, port=3999)._reject_cross_origin()

    def test_rejects_localhost_on_a_different_port(self):
        handler = _FakeHandler({"Origin": "http://localhost:4000"}, port=3999)
        with self.assertRaises(gitops.ApiError):
            handler._reject_cross_origin()

    def test_rejects_a_non_json_content_type(self):
        handler = _FakeHandler({"Content-Type": "text/plain"})
        with self.assertRaises(gitops.ApiError) as ctx:
            handler._require_json_content_type()
        self.assertEqual(ctx.exception.status, 403)

    def test_rejects_a_missing_content_type(self):
        with self.assertRaises(gitops.ApiError):
            _FakeHandler({})._require_json_content_type()

    def test_allows_json_content_type_with_charset_suffix(self):
        _FakeHandler({"Content-Type": "application/json; charset=utf-8"})._require_json_content_type()


class ConfigDefaultsTests(unittest.TestCase):
    def test_defaults_apply_when_project_yaml_is_missing(self):
        with tempfile.TemporaryDirectory() as d:
            cfg = Config(console_dir=Path(d), root=Path(d))
            self.assertEqual(cfg.port, 3999)
            self.assertEqual(cfg.story_label_prefix, "story:")
            self.assertEqual(cfg.sections, {})
            self.assertTrue(cfg.section_enabled("overview"))

    def test_eyeball_merged_days_defaults_to_14(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(Config(console_dir=Path(d), root=Path(d)).eyeball_merged_days, 14)

    def test_section_can_be_disabled(self):
        with tempfile.TemporaryDirectory() as d:
            console_dir = Path(d)
            (console_dir / "project.yaml").write_text("sections:\n  release: false\n", encoding="utf-8")
            cfg = Config(console_dir=console_dir, root=console_dir)
            self.assertFalse(cfg.section_enabled("release"))
            self.assertTrue(cfg.section_enabled("overview"))

    def test_real_project_yaml_loads(self):
        cfg = Config()
        self.assertEqual(cfg.name, "munserv")
        self.assertTrue(cfg.section_enabled("eyeball"))


class KnowledgeTests(unittest.TestCase):
    def test_domain_concepts_parses_the_real_file(self):
        concepts = knowledge.domain_concepts()
        names = {c["name"] for c in concepts}
        self.assertIn("pod", names)
        self.assertIn("member", names)

    def test_requirements_summary_counts_the_real_web_table(self):
        summaries = {s["file"]: s for s in knowledge.requirements_summary()}
        self.assertIn("web.md", summaries)
        counts = summaries["web.md"]["counts"]
        self.assertGreater(counts["done"], 0)
        self.assertGreater(counts["pending"], 0)

    def test_adr_list_finds_real_decisions(self):
        titles = [a["file"] for a in knowledge.adr_list()]
        self.assertIn("001-kotlin-backend.md", titles)

    def test_missing_files_return_empty_not_an_error(self):
        cfg = Config(console_dir=Path("/nonexistent"), root=Path("/nonexistent"))
        import console.knowledge as k
        original_cfg = k.CONFIG
        k.CONFIG = cfg
        try:
            self.assertEqual(k.domain_concepts(), [])
            self.assertEqual(k.requirements_summary(), [])
            self.assertEqual(k.adr_list(), [])
            self.assertEqual(k.registry_pages(), [])
            self.assertEqual(k.color_tokens(), {})
        finally:
            k.CONFIG = original_cfg


class ClassifyPrTests(unittest.TestCase):
    """MunServ's reviewer/design-reviewer agents post their verdict with `gh pr review --comment`
    -- a PR *review*, not a plain issue comment, and never a real GitHub approval -- so
    `reviewDecision` must never be consulted. Fixtures below mirror the real shape found on PR
    #100: the verdict line is bold markdown and can carry a trailing parenthetical."""

    def test_no_labels_no_comments_is_in_progress(self):
        self.assertEqual(classify_pr(set(), []), "in_progress")

    def test_eyeball_pass_label_wins_outright(self):
        self.assertEqual(classify_pr({"eyeball:pass", "status:review"}, []), "ready_to_merge")

    def test_checks_that_claude_ran_wait_for_nobody(self):
        self.assertEqual(classify_pr({"eyeball:claude"}, [{"body": "**APPROVE**"}]), "ready_to_merge")

    def test_status_review_label_alone_is_in_review(self):
        self.assertEqual(classify_pr({"status:review"}, []), "in_review")

    def test_latest_approve_review_is_awaiting_eyeball(self):
        comments = [{"body": "Looks close.\n\n**REQUEST CHANGES**"}, {"body": "Fixed.\n\n**APPROVE**"}]
        self.assertEqual(classify_pr(set(), comments), "awaiting_eyeball")

    def test_only_the_latest_verdict_counts(self):
        comments = [{"body": "**APPROVE**"}, {"body": "**REQUEST CHANGES**"}]
        self.assertEqual(classify_pr(set(), comments), "in_review")

    def test_approve_with_eyeball_fail_label_is_not_awaiting_eyeball(self):
        comments = [{"body": "**APPROVE**"}]
        self.assertEqual(classify_pr({"eyeball:fail"}, comments), "in_progress")

    def test_approve_but_design_review_requests_changes_is_not_awaiting_eyeball(self):
        comments = [{"body": "**APPROVE**"}, {"body": "Design review: spacing is off.\n\n**REQUEST CHANGES**"}]
        self.assertEqual(classify_pr(set(), comments), "in_review")

    def test_approve_with_design_review_approve_is_awaiting_eyeball(self):
        comments = [{"body": "Design review: matches the canvas.\n\n**APPROVE**"}, {"body": "**APPROVE**"}]
        self.assertEqual(classify_pr(set(), comments), "awaiting_eyeball")

    def test_request_changes_alone_is_in_review(self):
        comments = [{"body": "Needs another pass.\n\n**REQUEST CHANGES**"}]
        self.assertEqual(classify_pr(set(), comments), "in_review")

    def test_unrelated_comments_do_not_count_as_a_verdict(self):
        comments = [{"body": "This looks great, nice work!"}]
        self.assertEqual(classify_pr(set(), comments), "in_progress")

    def test_request_changes_with_a_trailing_parenthetical_note_still_counts(self):
        # The real shape from PR #100's first review: the verdict line names the blockers too.
        comments = [{"body": "## Reviewer verdict\n\nSome findings.\n\n**REQUEST CHANGES** (B1 rebase, B2 wording)."}]
        self.assertEqual(classify_pr(set(), comments), "in_review")

    def test_approve_bold_markdown_alone_on_its_own_line_is_awaiting_eyeball(self):
        # The real shape from PR #100's second (re-verify) review.
        comments = [{"body": "## Reviewer verdict (re-verify)\n\nEverything checks out.\n\n**APPROVE**\n"}]
        self.assertEqual(classify_pr(set(), comments), "awaiting_eyeball")

    def test_re_review_after_request_changes_supersedes_it(self):
        comments = [
            {"body": "## Reviewer verdict\n\n**REQUEST CHANGES** (B1 rebase, B2 wording)."},
            {"body": "## Reviewer verdict (re-verify)\n\n**APPROVE**"},
        ]
        self.assertEqual(classify_pr(set(), comments), "awaiting_eyeball")

    def test_verdict_named_at_the_end_of_a_heading_line_counts(self):
        # The real shape from PR #102: the verdict word is the last word of a markdown heading,
        # not the start of a line, and the body's actual last line ("No findings. Merging remains
        # the maintainer's call.") names no verdict at all.
        comments = [{"body": "## Reviewer verdict: APPROVE\n\nRe-reviewed; the one finding is resolved.\n\n"
                              "No findings. Merging remains the maintainer's call.\n"}]
        self.assertEqual(classify_pr(set(), comments), "awaiting_eyeball")

    def test_verdict_followed_by_a_dash_aside_counts(self):
        # The real shape from PR #106: not wrapped in bold, and followed by an em-dash aside.
        comments = [{"body": "Nothing else moved since the last pass.\n\nAPPROVE — merging is the user's call.\n"}]
        self.assertEqual(classify_pr(set(), comments), "awaiting_eyeball")

    def test_a_bot_comment_with_no_verdict_line_posted_after_the_review_is_ignored(self):
        # The real shape from PR #102: a lint bot comments after the reviewer's APPROVE. It must
        # not be treated as "the latest body, which happens to have no verdict" -- it is not a
        # verdict source at all, so the reviewer's APPROVE still stands.
        comments = [
            {"body": "## Reviewer verdict: APPROVE\n\nAll good.\n"},
            {"body": "Style nit found by the linter.\n\n*This is a warning only - not blocked.*\n"},
        ]
        self.assertEqual(classify_pr(set(), comments), "awaiting_eyeball")

    def test_heading_request_changes_then_bot_comment_stays_in_review(self):
        comments = [
            {"body": "## Reviewer verdict: REQUEST CHANGES\n\nOne finding.\n"},
            {"body": "Style nit found by the linter.\n\n*This is a warning only - not blocked.*\n"},
        ]
        self.assertEqual(classify_pr(set(), comments), "in_review")


class ChecklistModelTests(unittest.TestCase):
    """The JS checklist view-model builder is pure and DOM-independent (see
    scripts/console/ui/sections/eyeball.model.mjs); run it under Node so its own tests execute
    alongside the Python suite."""

    def test_node_model_tests_pass(self):
        node = shutil.which("node")
        if not node:
            self.skipTest("node not on PATH")
        result = subprocess.run(
            [node, "--test", str(ROOT / "scripts/console/ui/sections/eyeball.model.test.mjs")],
            capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)




class MobileDeviceParsingTests(unittest.TestCase):
    def test_parses_a_normal_device(self):
        output = ("List of devices attached\n"
                   "R58N30ABCDE    device usb:1-1 product:foo model:Galaxy_S21 device:foo transport_id:3\n")
        self.assertEqual(mobile.parse_devices(output),
                          [{"id": "R58N30ABCDE", "state": "device", "model": "Galaxy_S21"}])

    def test_parses_an_unauthorized_device_with_no_model_token(self):
        output = "List of devices attached\n192.168.1.20:5555    unauthorized transport_id:5\n"
        self.assertEqual(mobile.parse_devices(output),
                          [{"id": "192.168.1.20:5555", "state": "unauthorized", "model": None}])

    def test_parses_an_emulator(self):
        output = ("List of devices attached\n"
                   "emulator-5554  device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 "
                   "device:emu64a transport_id:1\n")
        self.assertEqual(mobile.parse_devices(output),
                          [{"id": "emulator-5554", "state": "device", "model": "sdk_gphone64_x86_64"}])

    def test_header_only_output_is_no_devices(self):
        self.assertEqual(mobile.parse_devices("List of devices attached\n"), [])

    def test_no_adb_on_path_returns_empty_list_not_an_error(self):
        with patch("console.mobile.shutil.which", return_value=None):
            self.assertEqual(mobile.devices(), [])

    def test_adb_present_but_failing_returns_empty_list(self):
        with patch("console.mobile.shutil.which", return_value="/usr/bin/adb"), \
                patch("console.mobile.subprocess.run") as run:
            run.return_value = subprocess.CompletedProcess(args=[], returncode=1, stdout="")
            self.assertEqual(mobile.devices(), [])


class MobileLanIpTests(unittest.TestCase):
    def test_uses_the_ip_command_first(self):
        ip_output = "2: eth0    inet 192.168.1.42/24 brd 192.168.1.255 scope global eth0\n"
        with patch("console.mobile.subprocess.run") as run:
            run.return_value = subprocess.CompletedProcess(args=[], returncode=0, stdout=ip_output)
            self.assertEqual(network.lan_ip(), "192.168.1.42")

    def test_falls_back_to_hostname_when_the_ip_command_is_unavailable(self):
        def fake_run(cmd, **kwargs):
            if cmd[0] == "ip":
                raise FileNotFoundError("no ip command")
            return subprocess.CompletedProcess(args=cmd, returncode=0, stdout="192.168.1.7 172.17.0.1\n")
        with patch("console.mobile.subprocess.run", side_effect=fake_run):
            self.assertEqual(network.lan_ip(), "192.168.1.7")

    def test_falls_back_to_hostname_when_the_ip_command_finds_nothing(self):
        def fake_run(cmd, **kwargs):
            if cmd[0] == "ip":
                return subprocess.CompletedProcess(args=cmd, returncode=0, stdout="")
            return subprocess.CompletedProcess(args=cmd, returncode=0, stdout="10.0.0.5\n")
        with patch("console.mobile.subprocess.run", side_effect=fake_run):
            self.assertEqual(network.lan_ip(), "10.0.0.5")

    def test_returns_none_when_neither_source_has_an_address(self):
        with patch("console.mobile.subprocess.run") as run:
            run.return_value = subprocess.CompletedProcess(args=[], returncode=1, stdout="")
            self.assertIsNone(network.lan_ip())


class MobileRequestValidationTests(unittest.TestCase):
    def test_rejects_an_invalid_device_id(self):
        with self.assertRaises(gitops.ApiError) as ctx:
            mobile.validate_device_id("not a device id!")
        self.assertEqual(ctx.exception.status, 400)

    def test_rejects_an_empty_device_id(self):
        with self.assertRaises(gitops.ApiError):
            mobile.validate_device_id("")

    def test_accepts_a_usb_serial_and_a_wireless_address(self):
        self.assertEqual(mobile.validate_device_id("R58N30ABCDE"), "R58N30ABCDE")
        self.assertEqual(mobile.validate_device_id("192.168.1.20:5555"), "192.168.1.20:5555")

    def test_install_requires_a_checkout_with_a_mobile_directory(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "not-checked-out-yet"
            checkout.mkdir()
            with self.assertRaises(gitops.ApiError) as ctx:
                mobile.start_install("emulator-5554", checkout)
            self.assertEqual(ctx.exception.status, 409)

    def test_run_requires_a_checkout_with_a_mobile_directory(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d) / "not-checked-out-yet"
            checkout.mkdir()
            with self.assertRaises(gitops.ApiError) as ctx:
                mobile.start_run("emulator-5554", checkout)
            self.assertEqual(ctx.exception.status, 409)


def _adb_result(stdout: str = "", returncode: int = 0, stderr: str = "") -> subprocess.CompletedProcess:
    return subprocess.CompletedProcess(args=[], returncode=returncode, stdout=stdout, stderr=stderr)


class MobileWirelessDebuggingTests(unittest.TestCase):
    def setUp(self):
        which = patch("console.mobile.shutil.which", return_value="/usr/bin/adb")
        which.start()
        self.addCleanup(which.stop)
        mobile._android_versions.clear()

    def test_pair_passes_the_address_and_code_to_adb(self):
        with patch("console.mobile.subprocess.run",
                   return_value=_adb_result("Successfully paired to 192.168.1.20:37099 [guid=x]\n")) as run:
            message = mobile.pair("192.168.1.20:37099", "123456")
        self.assertEqual(run.call_args.args[0], ["adb", "pair", "192.168.1.20:37099", "123456"])
        self.assertIn("Successfully paired", message)

    def test_pair_reports_adb_text_when_the_code_is_wrong(self):
        with patch("console.mobile.subprocess.run", return_value=_adb_result("Failed: Wrong password\n")):
            with self.assertRaises(gitops.ApiError) as ctx:
                mobile.pair("192.168.1.20:37099", "000000")
        self.assertEqual(ctx.exception.status, 409)
        self.assertIn("Wrong password", str(ctx.exception))

    def test_pair_and_connect_reject_malformed_input_before_running_adb(self):
        with patch("console.mobile.subprocess.run") as run:
            for call in (lambda: mobile.pair("not-an-address", "123456"),
                         lambda: mobile.pair("192.168.1.20:37099", "12345"),
                         lambda: mobile.connect("192.168.1.20; rm -rf /")):
                with self.assertRaises(gitops.ApiError) as ctx:
                    call()
                self.assertEqual(ctx.exception.status, 400)
        run.assert_not_called()

    def test_connect_succeeds_on_connected_and_already_connected(self):
        for text in ("connected to 192.168.1.20:41233\n", "already connected to 192.168.1.20:41233\n"):
            with patch("console.mobile.subprocess.run", return_value=_adb_result(text)):
                self.assertEqual(mobile.connect("192.168.1.20:41233"), text.strip())

    def test_connect_fails_on_adb_text_even_with_exit_code_zero(self):
        text = "failed to connect to '192.168.1.20:41233': Connection refused\n"
        with patch("console.mobile.subprocess.run", return_value=_adb_result(text)):
            with self.assertRaises(gitops.ApiError):
                mobile.connect("192.168.1.20:41233")

    def test_android_version_is_read_once_and_cached(self):
        with patch("console.mobile.subprocess.run", return_value=_adb_result("14\n34\n")) as run:
            self.assertEqual(mobile.android_version("R58N30ABCDE"), {"release": "14", "sdk": 34})
            self.assertEqual(mobile.android_version("R58N30ABCDE"), {"release": "14", "sdk": 34})
        self.assertEqual(run.call_count, 1)

    def test_android_version_is_none_while_the_phone_does_not_answer(self):
        with patch("console.mobile.subprocess.run", return_value=_adb_result("", 1, "error: device unauthorized")):
            self.assertIsNone(mobile.android_version("R58N30ABCDE"))

    def test_describe_devices_skips_phones_that_are_not_authorised(self):
        rows = [{"id": "a", "state": "unauthorized", "model": None}]
        with patch("console.mobile.subprocess.run") as run:
            self.assertEqual(mobile.describe_devices(rows), [{**rows[0], "android": None}])
        run.assert_not_called()

    def test_launch_opens_the_app_by_its_application_id(self):
        with patch("console.mobile.subprocess.run", return_value=_adb_result("Events injected: 1\n")) as run:
            mobile.launch_app("R58N30ABCDE")
        self.assertIn(mobile.APP_ID, run.call_args.args[0])

    def test_launch_fails_when_the_app_is_not_installed(self):
        with patch("console.mobile.subprocess.run",
                   return_value=_adb_result("** No activities found to run, monkey aborted.\n")):
            with self.assertRaises(gitops.ApiError):
                mobile.launch_app("R58N30ABCDE")

    def test_logcat_needs_the_app_running(self):
        with tempfile.TemporaryDirectory() as d, \
                patch("console.mobile.subprocess.run", return_value=_adb_result("\n", 1)):
            with self.assertRaises(gitops.ApiError) as ctx:
                mobile.start_logcat("R58N30ABCDE", Path(d))
        self.assertEqual(ctx.exception.status, 409)

    def test_logcat_filters_to_the_apps_pid_and_starts_a_tracked_process(self):
        with tempfile.TemporaryDirectory() as d, \
                patch("console.mobile.subprocess.run", return_value=_adb_result("4242\n")), \
                patch("console.mobile.services_mod.stop_service"), \
                patch("console.mobile.services_mod.start_tracked_process", return_value="started") as start:
            mobile.start_logcat("R58N30ABCDE", Path(d))
        self.assertEqual(start.call_args.args[0], mobile.LOGCAT_PROCESS)
        self.assertEqual(start.call_args.args[2], "adb -s R58N30ABCDE logcat -v time --pid=4242")

    def test_install_job_logs_under_the_log_root_and_uses_the_given_port(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            build, logs = root / "demo", root / "main"
            (build / "mobile" / ".dart_tool").mkdir(parents=True)
            logs.mkdir()
            commands = []
            def fake_run(cmd, **kwargs):
                commands.append(cmd)
                return _adb_result("")
            with patch("console.mobile.subprocess.run", side_effect=fake_run), \
                    patch("console.mobile.lan_ip", return_value="192.168.1.5"), \
                    patch("console.mobile.is_worktree", return_value=False), \
                    patch("console.mobile.demo_input.write_mobile_file", return_value=build / "mobile" / "demo-accounts.json"), \
                    patch("console.mobile.launch_app", return_value="opened"):
                job = mobile.start_install("R58N30ABCDE", build, 8090, logs)
                for _ in range(100):
                    if services.running_job("mobile", "install") is None:
                        break
                    threading.Event().wait(0.05)
            self.assertIn("--dart-define=API_PORT=8090", commands[0])
            self.assertIn("--dart-define=API_HOST=192.168.1.5", commands[0])
            self.assertIn("--dart-define-from-file=demo-accounts.json", commands[0])
            self.assertTrue(services.log_path(logs, mobile.INSTALL_LOG).exists())
            self.assertFalse(services.log_path(build, mobile.INSTALL_LOG).exists())
            self.assertEqual(services.jobs_snapshot()[-1]["id"], job["id"])
            self.assertEqual(services.jobs_snapshot()[-1]["status"], "success")

    def test_install_from_showcase_checkout_writes_the_file_there(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            build, logs = root / "demo", root / "main"
            (build / "mobile" / ".dart_tool").mkdir(parents=True)
            logs.mkdir()
            written = []
            def fake_write(mobile_dir):
                written.append(mobile_dir)
                return mobile_dir / "demo-accounts.json"
            with patch("console.mobile.subprocess.run", return_value=_adb_result("")), \
                    patch("console.mobile.lan_ip", return_value="192.168.1.5"), \
                    patch("console.mobile.is_worktree", return_value=False), \
                    patch("console.mobile.demo_input.write_mobile_file", side_effect=fake_write), \
                    patch("console.mobile.launch_app", return_value="opened"):
                mobile.start_install("R58N30ABCDE", build, 8090, logs)
                for _ in range(100):
                    if services.running_job("mobile", "install") is None:
                        break
                    threading.Event().wait(0.05)
            self.assertEqual(written, [build / "mobile"])

    def test_run_command_passes_the_define_file(self):
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d)
            (checkout / "mobile").mkdir()
            with patch("console.mobile.lan_ip", return_value="192.168.1.5"), \
                    patch("console.mobile.is_worktree", return_value=False), \
                    patch("console.mobile.demo_input.write_mobile_file") as write, \
                    patch("console.mobile.services_mod.start_tracked_process", return_value="started") as start:
                mobile.start_run("emulator-5554", checkout)
            write.assert_called_once_with(checkout / "mobile")
            self.assertIn("--dart-define-from-file=demo-accounts.json", start.call_args.args[2])


class ShowcaseVpnTests(unittest.TestCase):
    NAME = "showcase.munserv.internal"

    def _named(self, text: str | None) -> Path:
        """The showcase settings with a name file that holds `text`, or none at all."""
        folder = Path(self.enterContext(tempfile.TemporaryDirectory()))
        if text is not None:
            (folder / "showcase-host").write_text(text, encoding="utf-8")
        settings = {**showcase.cfg(), "public_host_file": folder / "showcase-host", "checkout_dir": folder}
        self.enterContext(patch.object(showcase, "cfg", return_value=settings))
        self.enterContext(patch("console.remote.host", return_value="192.168.1.42"))
        self.enterContext(patch("console.remote.hostname", return_value="laptop"))
        return folder

    def test_every_link_uses_the_name_on_the_vpn(self) -> None:
        self._named(f"{self.NAME}\n")
        command = showcase.backend_command(Path("/w/app.jar"))
        self.assertIn(f"MUNSERV_APP_ADMIN_PORTAL_URL=http://{self.NAME}:4000 ", command)
        self.assertIn(f"PUBLIC_BASE_URL=http://{self.NAME}:8090 ", command)
        self.assertIn(f"MUNSERV_APP_DOWNLOAD_URL=http://{self.NAME}:4000/munserv-demo.apk ", command)
        self.assertIn(f"http://192.168.1.42:*,http://laptop:*,http://{self.NAME}:*", command)
        self.assertIn(f"ALLOWED_HOSTS={self.NAME} ", showcase.web_command())
        with patch.object(network, "detect_active_firewall", return_value=None):
            self.assertEqual(showcase.remote_block()["urls"]["web"], f"http://{self.NAME}:4000")

    def test_without_the_name_all_stays_on_the_home_network(self) -> None:
        self._named(None)
        command = showcase.backend_command(Path("/w/app.jar"))
        self.assertIn("PUBLIC_BASE_URL=http://192.168.1.42:8090 ", command)
        self.assertNotIn("DOWNLOAD_URL", command)
        self.assertIn("'http://localhost:*,http://127.0.0.1:*,http://192.168.1.42:*,http://laptop:*'", command)
        self.assertIn("ALLOWED_HOSTS=laptop ", showcase.web_command())

    def test_a_file_that_holds_no_host_name_is_refused(self) -> None:
        for text in ("http://showcase.munserv.internal", "a b.internal", "x.internal; rm -rf /", "$(id).internal", "laptop"):
            with self.subTest(text=text):
                self._named(text)
                with self.assertRaises(gitops.ApiError):
                    showcase.vpn_host()

    def _build(self, flutter: str | None) -> tuple[list[list[str]], str, Path]:
        folder = self._named(self.NAME)
        ran: list[list[str]] = []

        def run(command, cwd=None, **_):
            ran.append(command)
            if command[:3] == ["flutter", "build", "apk"]:
                target = folder / "mobile/build/app/outputs/flutter-apk/app-debug.apk"
                target.parent.mkdir(parents=True)
                target.write_bytes(b"apk")
            return SimpleNamespace(returncode=0)

        (folder / "web" / "dist").mkdir(parents=True)
        with patch.object(showcase.subprocess, "run", side_effect=run), \
                patch.object(showcase, "is_worktree", return_value=True), \
                patch.object(showcase, "current_sha", return_value="abc1234"), \
                patch.object(showcase, "ensure_database", return_value=True), \
                patch.object(showcase, "web_build_env", return_value={"VITE_DEMO_ACCOUNTS": "[]"}), \
                patch.object(demo_input, "count", return_value=0), \
                patch.object(demo_input, "write_mobile_file"), \
                patch.object(showcase.shutil, "which", return_value=flutter):
            job = services.new_job("demo", "build")
            showcase._run_build(job["id"], folder)
        self.assertEqual(job["status"], "success", job["message"])
        return ran, services.log_path(folder, showcase.BUILD_LOG).read_text(encoding="utf-8"), folder

    def test_a_build_that_breaks_off_does_not_count_as_built(self) -> None:
        folder = self._named(self.NAME)
        showcase.state_file("built-sha").write_text("abc1234", encoding="utf-8")
        with patch.object(showcase, "is_worktree", return_value=True), \
                patch.object(showcase, "current_sha", return_value="abc1234"), \
                patch.object(showcase, "ensure_stores"), \
                patch.object(showcase, "ensure_database", return_value=False):
            job = services.new_job("demo", "build")
            showcase._run_build(job["id"], folder)
        self.assertEqual((job["status"], showcase.read_state("built-sha")), ("failed", ""))

    def test_the_build_puts_an_app_for_that_name_on_the_site(self) -> None:
        ran, _, folder = self._build("/usr/bin/flutter")
        self.assertIn(f"--dart-define=API_HOST={self.NAME}", ran[-1])
        self.assertIn("--dart-define=API_PORT=8090", ran[-1])
        self.assertEqual((folder / "web/dist/munserv-demo.apk").read_bytes(), b"apk")
        with patch.object(network, "detect_active_firewall", return_value=None):
            self.assertEqual(showcase.remote_block()["urls"]["app"], f"http://{self.NAME}:4000/munserv-demo.apk")

    def test_a_machine_without_flutter_builds_the_rest(self) -> None:
        ran, log, folder = self._build(None)
        self.assertNotIn("flutter", [command[0] for command in ran])
        self.assertIn("app: skipped, flutter is not on the path", log)
        self.assertFalse((folder / "web/dist/munserv-demo.apk").exists())

    def test_the_name_on_the_vpn_leads_to_the_two_showcase_ports_only(self) -> None:
        compose = yaml.safe_load((ROOT / "infrastructure/docker/docker-compose.yml").read_text(encoding="utf-8"))
        tunnel, door = (compose["services"][name] for name in ("tunnel", "tunnel-door"))
        self.assertNotIn("network_mode", tunnel)
        self.assertNotIn("extra_hosts", tunnel)
        self.assertEqual(tunnel["networks"], ["tunnel"])
        self.assertIn("--token-file", tunnel["command"])
        # Without this, Docker makes a folder where the token file is missing.
        self.assertFalse(tunnel["volumes"][0]["bind"]["create_host_path"])
        self.assertEqual(door["networks"]["tunnel"]["aliases"], [self.NAME])
        self.assertNotIn("network_mode", door)
        self.assertIn("TCP-LISTEN:8027,fork,reuseaddr TCP:mailpit-demo:8025", door["command"][0])
        self.assertEqual(len(re.findall("TCP-LISTEN", door["command"][0])), 3)
        opened = re.findall(r"TCP-LISTEN:(\d+)\S* TCP:host\.docker\.internal:(\d+)", door["command"][0])
        settings = showcase.cfg()
        self.assertEqual(opened, [(str(settings[key]),) * 2 for key in ("web_port", "backend_port")])

    def test_the_relay_on_linux_serves_the_door_only(self) -> None:
        compose = yaml.safe_load((ROOT / "infrastructure/docker/docker-compose.yml").read_text(encoding="utf-8"))
        relay = compose["services"]["tunnel-relay"]
        command, settings = relay["command"][0], showcase.cfg()
        # On the host's network it must listen on Docker's own address, for the tunnel's network alone.
        door_range = compose["networks"]["tunnel"]["ipam"]["config"][0]["subnet"]
        opened = re.findall(r"TCP-LISTEN:(\d+),bind=host\.docker\.internal,range=(\S+?),\S* TCP:127\.0\.0\.1:(\d+)", command)
        self.assertEqual(opened, [(str(settings[key]), door_range, str(settings[key]))
                                  for key in ("web_port", "backend_port")])
        self.assertEqual(len(re.findall("TCP-LISTEN", command)), 2)
        self.assertNotIn("tunnel-relay", compose["services"]["tunnel"]["depends_on"])


class ShowcaseMailTests(unittest.TestCase):
    def setUp(self) -> None:
        self.auth = Path(self.enterContext(tempfile.TemporaryDirectory())) / "munserv" / "mailpit-demo.auth"
        settings = {**showcase.cfg(), "mail_auth_file": self.auth, "public_host_file": self.auth.parent / "none"}
        self.enterContext(patch.object(showcase, "cfg", return_value=settings))

    def test_the_first_start_makes_a_password_that_only_the_owner_reads(self) -> None:
        first = showcase_mail.ensure_auth()
        self.assertRegex(first, r"^demo:[0-9a-f]{16}$")
        self.assertEqual(self.auth.stat().st_mode & 0o777, 0o600)
        self.assertEqual(self.auth.parent.stat().st_mode & 0o777, 0o700)
        self.assertEqual(showcase_mail.ensure_auth(), first)

    def test_a_file_without_a_password_is_refused(self) -> None:
        self.auth.parent.mkdir()
        for text in ("", "demo", "demo:", ":x", "a:b\nc:d"):
            with self.subTest(text=text):
                self.auth.write_text(text, encoding="utf-8")
                with self.assertRaises(gitops.ApiError):
                    showcase_mail.ensure_auth()

    def test_the_password_is_in_no_command_line(self) -> None:
        with patch.object(showcase_mail, "run_captured") as ran:
            showcase_mail.ensure_running()
        password = showcase_mail.read_auth().partition(":")[2]
        self.assertNotIn(password, " ".join(ran.call_args.args[0]))
        with patch.object(showcase, "state_file", return_value=self.auth.parent / "seeded"), \
                patch.object(services, "health_ok", return_value=True), \
                patch.object(showcase.subprocess, "run", return_value=SimpleNamespace(returncode=0)) as seeded:
            self.assertTrue(showcase.seed_once(self.auth.parent))
        self.assertNotIn(password, " ".join(seeded.call_args.args[0]))
        self.assertIn("http://localhost:8027", seeded.call_args.args[0])
        self.assertEqual(seeded.call_args.kwargs["env"]["MAILPIT_AUTH"], f"demo:{password}")

    def test_a_new_password_gets_a_new_container_and_an_old_one_does_not(self) -> None:
        with patch.object(showcase_mail, "run_captured") as ran:
            showcase_mail.ensure_running()
            showcase_mail.ensure_running()
            self.auth.unlink()
            showcase_mail.ensure_running()
        self.assertEqual(["--force-recreate" in call.args[0] for call in ran.call_args_list], [True, False, True])

    def test_no_setting_can_point_the_reset_at_the_mail_of_development(self) -> None:
        settings = {**showcase.cfg(), "mail_port": 8026}
        with patch.object(showcase, "cfg", return_value=settings):
            self.assertEqual(showcase_mail.base_url(), "http://localhost:8027")

    def test_only_this_machine_is_told_the_password(self) -> None:
        self.assertEqual(showcase_mail.link(True), {"url": "http://localhost:8027"})
        password = showcase_mail.ensure_auth().partition(":")[2]
        with patch.object(network, "detect_active_firewall", return_value=None):
            self.assertEqual(showcase.remote_block(True)["mail"]["password"], password)
            self.assertNotIn(password, json.dumps(showcase.remote_block(False)))
            self.assertNotIn(password, json.dumps(showcase.remote_block()))

    def test_a_reset_empties_the_mail_before_the_database(self) -> None:
        names = [name for name, _ in showcase_reset.reset_steps(Path("/w"), showcase.cfg(), None)]
        self.assertLess(names.index("stop the showcase"), names.index("empty the mail"))
        self.assertLess(names.index("empty the mail"), names.index("empty the database"))
        seen = []

        def answer(request, timeout):
            seen.append((request.get_method(), request.full_url, request.get_header("Authorization")))
            if len(seen) == 1:
                raise ConnectionRefusedError
            return self.enterContext(tempfile.TemporaryFile())

        with patch.object(showcase_mail, "run_captured"), patch.object(showcase_mail, "READY_POLL_SECONDS", 0), \
                patch.object(showcase_mail.urllib.request, "urlopen", side_effect=answer):
            showcase_reset._empty_mail()
        self.assertEqual(len(seen), 2)
        self.assertEqual(seen[1][:2], ("DELETE", "http://localhost:8027/api/v1/messages"))
        self.assertTrue(seen[1][2].startswith("Basic "))

    def test_showcase_and_development_mail_go_to_different_catchers(self) -> None:
        compose = yaml.safe_load((ROOT / "infrastructure/docker/docker-compose.yml").read_text(encoding="utf-8"))
        ports = {name: compose["services"][name]["ports"] for name in ("mailpit", "mailpit-demo")}
        self.assertEqual(ports["mailpit-demo"], ["127.0.0.1:1027:1025", "127.0.0.1:8027:8025"])
        self.assertFalse(set(ports["mailpit"]) & set(ports["mailpit-demo"]))
        self.assertEqual(compose["services"]["mailpit-demo"]["networks"], ["tunnel"])
        version = re.search(r":v(\d+)\.(\d+)\.(\d+)$", compose["services"]["mailpit-demo"]["image"])
        self.assertGreaterEqual(tuple(map(int, version.groups())), (1, 28, 1))  # CVE-2026-21859
        # Without this, Docker makes a folder where the password file is missing.
        self.assertFalse(compose["services"]["mailpit-demo"]["volumes"][0]["bind"]["create_host_path"])
        profile = yaml.safe_load((ROOT / "backend/src/main/resources/application-demo.yml").read_text(encoding="utf-8"))
        self.assertEqual(profile["spring"]["mail"]["port"], 1027)


class PushSetupTests(unittest.TestCase):
    KEY = 'FCM_SERVICE_ACCOUNT_FILE="$HOME/.config/munserv/firebase-service-account.json"'

    def test_both_backends_get_the_path_of_the_push_key(self) -> None:
        self.assertIn(self.KEY, services.services_config()["backend"]["start"])
        self.assertIn(self.KEY, showcase.backend_command(Path("/w/app.jar")))

    def test_the_firebase_file_of_the_app_reaches_a_fresh_checkout(self) -> None:
        relpath = "mobile/android/app/google-services.json"
        with tempfile.TemporaryDirectory() as d:
            root, checkout = Path(d) / "root", Path(d) / "checkout"
            checkout.mkdir()
            (root / relpath).parent.mkdir(parents=True)
            subprocess.run(["git", "init", "-q"], cwd=root, check=True)
            self.assertEqual(gitops.copy_local_files(checkout, root=root), [])
            (root / relpath).write_text("{}", encoding="utf-8")
            self.assertEqual(gitops.copy_local_files(checkout, root=root), [relpath])
            self.assertTrue((checkout / relpath).is_file())

    def test_git_ignores_both_firebase_files(self) -> None:
        for path in ("mobile/android/app/google-services.json", "firebase-service-account.json",
                     "munserv-demo-firebase-adminsdk-ab1.json"):
            result = subprocess.run(["git", "check-ignore", "-q", path], cwd=ROOT)
            self.assertEqual(result.returncode, 0, path)


class AiSetupTests(unittest.TestCase):
    def backends(self) -> dict[str, str]:
        return {"development": services.services_config()["backend"]["start"],
                "showcase": showcase.backend_command(Path("/w/app.jar"))}

    def test_only_the_development_backend_asks_the_fake_service(self) -> None:
        commands = self.backends()
        self.assertIn(" AI_BASE_URL=http://localhost:8097 ", commands["development"])
        self.assertNotIn("AI_BASE_URL", commands["showcase"])
        for name, command in commands.items():
            self.assertIn(" AI_INVENTED_DATA_ONLY=true ", command, name)

    def test_both_backends_get_the_secret_from_the_file_and_run_without_it(self) -> None:
        secret = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
        for name, command in self.backends().items():
            setting = re.search(r'AI_KEY_SECRET="\$\([^)]*\)"', command)
            self.assertIsNotNone(setting, name)
            self.assertNotIn(secret, command)
            with tempfile.TemporaryDirectory() as home:
                show = [shutil.which("sh"), "-c", f"{setting.group()} env | grep ^AI_KEY_SECRET="]
                env = {**os.environ, "HOME": home}
                self.assertEqual(subprocess.run(show, env=env, capture_output=True, text=True).stdout, "AI_KEY_SECRET=\n")
                file = Path(home) / ".config" / "munserv" / "ai.env"
                file.parent.mkdir(parents=True)
                file.write_text(f"AI_KEY_SECRET={secret}\n", encoding="utf-8", newline="\n")
                self.assertEqual(subprocess.run(show, env=env, capture_output=True, text=True).stdout,
                                 f"AI_KEY_SECRET={secret}\n")

    def test_the_seed_gives_a_made_up_key_to_the_development_backend_only(self) -> None:
        self.assertTrue(dev_seed.is_dev_backend("http://localhost:8080"))
        self.assertFalse(dev_seed.is_dev_backend("http://localhost:8090"))
        self.assertFalse(dev_seed.is_dev_backend("http://showcase.munserv.internal:8080"))

    def test_the_seed_leaves_a_saved_key_alone(self) -> None:
        for account, saves in (({"key": {"state": "none"}, "canSaveKey": True}, 1),
                               ({"key": {"state": "none"}, "canSaveKey": False}, 0),
                               ({"key": {"state": "ready"}, "canSaveKey": True}, 0),
                               ({"key": {"state": "refused"}, "canSaveKey": True}, 0)):
            with self.subTest(account=account), patch("builtins.print"):
                calls = []
                api = SimpleNamespace(expect=lambda *a, **_k: calls.append(a[1]) or account)
                dev_seed.ensure_ai_key(api, "token")
                self.assertEqual(calls.count("PUT"), saves)

    def test_a_reset_says_that_the_key_is_gone(self) -> None:
        with patch.object(showcase_reset, "check_people", return_value="12 people, all invented"):
            steps = dict(showcase_reset.reset_steps(Path("/w"), ShowcaseResetTests.SETTINGS, None))
            self.assertIn("save-ai-key.py", steps["check the people"]())


class LocalFilesTests(unittest.TestCase):
    """gitops.copy_local_files against a real (temporary) git repo, so "never copies a tracked
    file" is exercised against real `git ls-files`, not a mock."""

    def _init_repo(self, root: Path) -> None:
        root.mkdir()
        subprocess.run(["git", "init", "-q"], cwd=root, check=True)
        (root / "tracked.txt").write_text("tracked", encoding="utf-8")
        subprocess.run(["git", "add", "tracked.txt"], cwd=root, check=True)
        subprocess.run(["git", "-c", "user.email=test@example.com", "-c", "user.name=Test",
                         "commit", "-q", "-m", "init"], cwd=root, check=True)

    def test_copies_a_missing_untracked_file_but_not_a_tracked_or_absent_one(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d) / "repo"
            self._init_repo(root)
            (root / "mise.local.toml").write_text("x", encoding="utf-8")
            checkout = Path(d) / "checkout"
            checkout.mkdir()
            copied = gitops.copy_local_files(
                checkout, root=root, file_list=["mise.local.toml", "tracked.txt", "missing.file"])
            self.assertEqual(copied, ["mise.local.toml"])
            self.assertTrue((checkout / "mise.local.toml").exists())
            self.assertFalse((checkout / "tracked.txt").exists())
            self.assertFalse((checkout / "missing.file").exists())

    def test_never_overwrites_an_existing_copy(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d) / "repo"
            self._init_repo(root)
            (root / "mise.local.toml").write_text("from repo", encoding="utf-8")
            checkout = Path(d) / "checkout"
            checkout.mkdir()
            (checkout / "mise.local.toml").write_text("edited by tester", encoding="utf-8")
            copied = gitops.copy_local_files(checkout, root=root, file_list=["mise.local.toml"])
            self.assertEqual(copied, [])
            self.assertEqual((checkout / "mise.local.toml").read_text(encoding="utf-8"), "edited by tester")

    def test_records_the_running_total_across_calls(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d) / "repo"
            self._init_repo(root)
            (root / "a.toml").write_text("a", encoding="utf-8")
            (root / "b.toml").write_text("b", encoding="utf-8")
            checkout = Path(d) / "checkout"
            checkout.mkdir()
            gitops.copy_local_files(checkout, root=root, file_list=["a.toml"])
            gitops.copy_local_files(checkout, root=root, file_list=["b.toml"])
            self.assertEqual(gitops.local_files_copied(checkout), ["a.toml", "b.toml"])

    def test_a_checkout_with_no_copies_yet_reports_an_empty_list(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(gitops.local_files_copied(Path(d)), [])


class IssueReuseTests(unittest.TestCase):
    """The double-submit guard's other half: before filing a new issue for a failed check or an
    observation, reuse an already-open one from a title search rather than filing a duplicate --
    this is what would have prevented #122 being filed as a duplicate of #123."""

    def test_pick_reusable_issue_matches_an_exact_prefix(self):
        issues = [{"number": 1, "url": "https://x/1", "title": "[Eyeball] B10 E1: something else"}]
        found = eyeball.pick_reusable_issue(issues, "[Eyeball] B10 E1:")
        self.assertEqual(found["url"], "https://x/1")

    def test_pick_reusable_issue_ignores_a_title_that_merely_contains_the_prefix(self):
        # gh's `in:title` search is loose (substring/fuzzy); a title that mentions the prefix
        # somewhere other than at the start must not count as a match.
        issues = [{"number": 2, "url": "https://x/2", "title": "Unrelated bug mentioning [Eyeball] B10 E1: in passing"}]
        self.assertIsNone(eyeball.pick_reusable_issue(issues, "[Eyeball] B10 E1:"))

    def test_pick_reusable_issue_returns_none_for_a_different_check_id(self):
        issues = [{"number": 3, "url": "https://x/3", "title": "[Eyeball] B10 E2: other check"}]
        self.assertIsNone(eyeball.pick_reusable_issue(issues, "[Eyeball] B10 E1:"))

    def test_pick_reusable_issue_returns_none_on_an_empty_result(self):
        self.assertIsNone(eyeball.pick_reusable_issue([], "[Eyeball] B10 E1:"))

    def test_pick_reusable_issue_returns_the_first_match(self):
        issues = [
            {"number": 4, "url": "https://x/4", "title": "[Eyeball] B10 E1: first"},
            {"number": 5, "url": "https://x/5", "title": "[Eyeball] B10 E1: second"},
        ]
        found = eyeball.pick_reusable_issue(issues, "[Eyeball] B10 E1:")
        self.assertEqual(found["url"], "https://x/4")

    def test_search_open_issues_returns_empty_list_when_gh_fails(self):
        original = eyeball.gh_json
        eyeball.gh_json = lambda *a: (_ for _ in ()).throw(eyeball.CommandError("boom"))
        try:
            self.assertEqual(eyeball.search_open_issues("[Eyeball] B10 E1:"), [])
        finally:
            eyeball.gh_json = original

    def test_search_open_issues_parses_the_gh_json_shape(self):
        original = eyeball.gh_json
        captured = {}

        def fake_gh_json(*args):
            captured["args"] = args
            return [{"number": 9, "url": "https://x/9", "title": "[Eyeball] B10 E1: dup"}]

        eyeball.gh_json = fake_gh_json
        try:
            result = eyeball.search_open_issues("[Eyeball] B10 E1:")
            self.assertEqual(result, [{"number": 9, "url": "https://x/9", "title": "[Eyeball] B10 E1: dup"}])
            self.assertIn("--search", captured["args"])
            self.assertIn('in:title "[Eyeball] B10 E1:"', captured["args"])
            self.assertIn("--state", captured["args"])
            self.assertIn("open", captured["args"])
        finally:
            eyeball.gh_json = original

    def test_find_or_create_issue_reuses_a_match_without_calling_create(self):
        original = eyeball.search_open_issues
        eyeball.search_open_issues = lambda prefix: [{"number": 1, "url": "https://x/1", "title": prefix + " dup"}]
        try:
            def boom():
                self.fail("must not create a new issue when one can be reused")
            result = eyeball.find_or_create_issue("[Eyeball] B10 E1:", boom)
            self.assertEqual(result, {"url": "https://x/1", "reused": True})
        finally:
            eyeball.search_open_issues = original

    def test_find_or_create_issue_creates_when_nothing_matches(self):
        original = eyeball.search_open_issues
        eyeball.search_open_issues = lambda prefix: []
        try:
            result = eyeball.find_or_create_issue("[Eyeball] B10 E1:", lambda: "https://x/new")
            self.assertEqual(result, {"url": "https://x/new", "reused": False})
        finally:
            eyeball.search_open_issues = original


class SubmitDoubleGuardTests(unittest.TestCase):
    """/api/eyeball/submit must refuse a second concurrent submit for the same candidate with a
    409 -- the exact scenario that let a click-again on PR #100 file issue #122 as a duplicate of
    #123 while the first submit was still running."""

    def tearDown(self) -> None:
        eyeball._submitting_candidates.clear()

    def test_begin_submit_raises_409_while_already_running(self):
        eyeball.begin_submit("pr-100")
        with self.assertRaises(gitops.ApiError) as ctx:
            eyeball.begin_submit("pr-100")
        self.assertEqual(ctx.exception.status, 409)

    def test_begin_submit_allows_a_different_candidate_concurrently(self):
        eyeball.begin_submit("pr-100")
        eyeball.begin_submit("pr-101")  # must not raise

    def test_end_submit_clears_the_guard_so_a_later_submit_can_run(self):
        eyeball.begin_submit("pr-100")
        eyeball.end_submit("pr-100")
        eyeball.begin_submit("pr-100")  # must not raise


class MobileFirewallRemedyTests(unittest.TestCase):
    """The exact scenario from live use: ufw blocked the backend port from a phone on the LAN.
    The remedy line must name the actual command for whichever firewall systemd reports active."""

    def test_ufw_active_gives_the_ufw_allow_command(self):
        remedy = network.firewall_remedy("ufw", 8080, "192.168.1.0/24")
        self.assertEqual(remedy, "sudo ufw allow from 192.168.1.0/24 to any port 8080 proto tcp")

    def test_firewalld_active_gives_the_firewall_cmd_command(self):
        remedy = network.firewall_remedy("firewalld", 8080, "192.168.1.0/24")
        self.assertEqual(remedy, "sudo firewall-cmd --add-port=8080/tcp")

    def test_no_known_firewall_gives_a_generic_hint(self):
        remedy = network.firewall_remedy(None, 3000, "192.168.1.0/24")
        self.assertIn("3000", remedy)
        self.assertNotIn("ufw", remedy)
        self.assertNotIn("firewall-cmd", remedy)

    def test_lan_subnet_derives_the_slash_24(self):
        self.assertEqual(network.lan_subnet("192.168.1.42"), "192.168.1.0/24")

    def test_lan_subnet_returns_input_unchanged_when_not_ipv4(self):
        self.assertEqual(network.lan_subnet("not-an-ip"), "not-an-ip")

    def test_detect_active_firewall_prefers_ufw_when_both_checked(self):
        def fake_run(cmd, **kwargs):
            active = "ufw" in cmd
            return subprocess.CompletedProcess(args=cmd, returncode=0 if active else 3,
                                                stdout="active\n" if active else "inactive\n")
        with patch("console.mobile.subprocess.run", side_effect=fake_run):
            self.assertEqual(network.detect_active_firewall(), "ufw")

    def test_detect_active_firewall_falls_back_to_firewalld(self):
        def fake_run(cmd, **kwargs):
            active = "firewalld" in cmd
            return subprocess.CompletedProcess(args=cmd, returncode=0 if active else 3,
                                                stdout="active\n" if active else "inactive\n")
        with patch("console.mobile.subprocess.run", side_effect=fake_run):
            self.assertEqual(network.detect_active_firewall(), "firewalld")

    def test_detect_active_firewall_returns_none_when_neither_is_active(self):
        with patch("console.mobile.subprocess.run") as run:
            run.return_value = subprocess.CompletedProcess(args=[], returncode=3, stdout="inactive\n")
            self.assertIsNone(network.detect_active_firewall())

    def test_detect_active_firewall_returns_none_when_systemctl_is_unavailable(self):
        with patch("console.mobile.subprocess.run", side_effect=FileNotFoundError()):
            self.assertIsNone(network.detect_active_firewall())


class MobileReachabilitySnapshotTests(unittest.TestCase):
    def setUp(self) -> None:
        mobile._reachability.clear()
        mobile._reachability_threads.clear()

    def test_returns_empty_dict_without_a_lan_address(self):
        self.assertEqual(mobile.reachability_snapshot([{"id": "d1", "state": "device"}], None, 8080, False), {})

    def test_skips_unauthorized_devices(self):
        with patch("console.mobile.ensure_reachability_watch") as ensure:
            result = mobile.reachability_snapshot([{"id": "d1", "state": "unauthorized"}], "192.168.1.5", 8080, False)
            self.assertEqual(result, {})
            ensure.assert_not_called()

    def test_web_entry_is_none_when_web_is_not_up(self):
        with patch("console.mobile.ensure_reachability_watch"):
            result = mobile.reachability_snapshot([{"id": "d1", "state": "device"}], "192.168.1.5", 8080, False)
            self.assertIsNone(result["d1"]["web"])

    def test_reports_an_unreachable_backend_with_a_remedy(self):
        mobile._reachability["d1:8080"] = {"reachable": False, "checked_at": 123.0}
        with patch("console.mobile.ensure_reachability_watch"), \
                patch("console.mobile.detect_active_firewall", return_value="ufw"):
            result = mobile.reachability_snapshot([{"id": "d1", "state": "device"}], "192.168.1.5", 8080, False)
            self.assertFalse(result["d1"]["backend"]["reachable"])
            self.assertIn("ufw allow", result["d1"]["backend"]["remedy"])

    def test_reports_a_reachable_backend_with_no_remedy(self):
        mobile._reachability["d1:8080"] = {"reachable": True, "checked_at": 123.0}
        with patch("console.mobile.ensure_reachability_watch"):
            result = mobile.reachability_snapshot([{"id": "d1", "state": "device"}], "192.168.1.5", 8080, False)
            self.assertTrue(result["d1"]["backend"]["reachable"])
            self.assertIsNone(result["d1"]["backend"]["remedy"])


class MobileProbeReachableTests(unittest.TestCase):
    def test_runs_toybox_nc_with_stdin_closed(self):
        with patch("console.mobile.subprocess.run") as run:
            run.return_value = subprocess.CompletedProcess(args=[], returncode=0)
            self.assertTrue(mobile.probe_reachable("d1", "192.168.1.5", 8080))
            args, kwargs = run.call_args
            self.assertEqual(args[0], ["adb", "-s", "d1", "shell", "toybox", "nc", "-w", "3", "192.168.1.5", "8080"])
            self.assertEqual(kwargs.get("stdin"), subprocess.DEVNULL)

    def test_nonzero_exit_is_unreachable(self):
        with patch("console.mobile.subprocess.run") as run:
            run.return_value = subprocess.CompletedProcess(args=[], returncode=1)
            self.assertFalse(mobile.probe_reachable("d1", "192.168.1.5", 8080))

    def test_timeout_is_unreachable_not_an_error(self):
        with patch("console.mobile.subprocess.run", side_effect=subprocess.TimeoutExpired(cmd="adb", timeout=8)):
            self.assertFalse(mobile.probe_reachable("d1", "192.168.1.5", 8080))


class HealthDebounceTests(unittest.TestCase):
    def setUp(self) -> None:
        services._health_misses.clear()
        services._health_seen_up.clear()

    def test_one_slow_probe_does_not_flip_a_running_service_down(self) -> None:
        seq = [True, False, True, False, False, True]
        got = [services.debounced_up("backend", ok) for ok in seq]
        self.assertEqual(got, [True, True, True, True, False, True])

    def test_a_service_never_seen_up_is_down_at_once(self) -> None:
        self.assertFalse(services.debounced_up("web", False))


class HandoffLookupCaseTests(unittest.TestCase):
    def test_label_id_matches_lower_case_and_hyphenated_file_names(self) -> None:
        files = [
            "specs/features/x/077-fix-114-pod-admin-web.md",
            "specs/features/x/078-FIX123-dialog-web.md",
            "specs/features/x/044-W29-support-grant-login-web.md",
        ]
        self.assertEqual(eyeball.match_handoff(files, "FIX114"), files[0])
        self.assertEqual(eyeball.match_handoff(files, "fix123"), files[1])
        self.assertEqual(eyeball.match_handoff(files, "W29"), files[2])
        self.assertIsNone(eyeball.match_handoff(files, "W2"))


def _handoff(story: str, ui: bool = False, user_facing: bool = False) -> str:
    return (f"---\nstory: {story}\nplatform: backend\nui: {str(ui).lower()}\n"
            f"user_facing: {str(user_facing).lower()}\n---\n\n## Eyeball\n```yaml\n"
            f"- id: E1\n  title: t\n  as: none\n```\n")


class IssueHandoffLookupTests(unittest.TestCase):
    """FIX329: a PR's handoff is found from its closing issue, not only from a `story:` label."""

    NAMES = [
        "specs/features/a/055-B14-avg-resolution-days-backend.md",
        "specs/features/a/329-eyeball-merged-prs-investigation.md",
        "specs/features/a/329-FIX329-eyeball-merged-prs-infra.md",
        "specs/features/a/5550-W99-other-web.md",
    ]

    def test_issue_lookup_ignores_investigation_records(self):
        self.assertEqual(eyeball.issue_handoff_names(self.NAMES, 329),
                         ["specs/features/a/329-FIX329-eyeball-merged-prs-infra.md"])

    def test_issue_lookup_accepts_zero_padding(self):
        self.assertEqual(eyeball.issue_handoff_names(self.NAMES, 55),
                         ["specs/features/a/055-B14-avg-resolution-days-backend.md"])
        self.assertEqual(eyeball.issue_handoff_names(self.NAMES, 5), [])

    def _find(self, files: dict[str, str], issues: list[int], story: str | None):
        def fake_gh_run(args):
            if args[1] == "ls-tree":
                return "\n".join(files) + "\n"
            path = args[2].split(":", 1)[1]
            return files[path]
        with patch.object(eyeball, "gh_run", fake_gh_run):
            return eyeball.find_handoff("abc123", issues, story)

    def test_issue_lookup_skips_a_handoff_with_neither_flag(self):
        files = {"specs/features/a/060-B20-x-backend.md": _handoff("B20"),
                 "specs/features/a/060-W20-x-web.md": _handoff("W20", ui=True)}
        self.assertEqual(self._find(files, [60], None), ("specs/features/a/060-W20-x-web.md", files["specs/features/a/060-W20-x-web.md"]))
        files = {"specs/features/a/060-B20-x-backend.md": _handoff("B20")}
        self.assertIsNone(self._find(files, [60], None))

    def test_lookup_falls_back_to_story_label(self):
        files = {"specs/features/a/070-W31-quick-login-web.md": _handoff("W31")}
        self.assertEqual(self._find(files, [], "W31"),
                         ("specs/features/a/070-W31-quick-login-web.md", files["specs/features/a/070-W31-quick-login-web.md"]))


class BuildCandidatesTests(unittest.TestCase):
    """FIX329: open PRs are found by closing issue as well as label, and merged ui/user_facing PRs
    with no eyeball:* label stay listed with stage `merged`."""

    FILES = {
        "specs/features/a/055-B14-avg-backend.md": _handoff("B14", user_facing=True),
        "specs/features/a/056-B15-plain-backend.md": _handoff("B15"),
        "specs/features/a/057-W31-login-web.md": _handoff("W31", ui=True),
    }

    def _build(self, open_prs: list[dict], merged_prs: list[dict]) -> list[dict]:
        def fake_gh_json(*args):
            if "--state" in args:
                return open_prs if args[args.index("--state") + 1] == "open" else merged_prs
            raise AssertionError(args)

        def fake_gh_run(args):
            if args[1] == "fetch":
                return ""
            if args[1] == "ls-tree":
                return "\n".join(self.FILES) + "\n"
            return self.FILES[args[2].split(":", 1)[1]]

        eyeball._cache["candidates"] = None
        with patch.object(eyeball, "gh_json", fake_gh_json), patch.object(eyeball, "gh_run", fake_gh_run), \
                patch.object(eyeball, "pr_verdict_sources", lambda n, r: []), \
                patch.object(eyeball, "repo", lambda: "o/r"):
            try:
                return [c for c in eyeball.build_candidates(force=True) if c["kind"] == "pr"]
            finally:
                eyeball._cache["candidates"] = None

    @staticmethod
    def _open(number: int, issue: int | None, labels: tuple[str, ...] = ()) -> dict:
        return {"number": number, "title": f"pr {number}", "headRefName": f"b{number}", "url": f"u{number}",
                "reviewDecision": "", "labels": [{"name": n} for n in labels],
                "closingIssuesReferences": [{"number": issue}] if issue else []}

    @staticmethod
    def _merged(number: int, issue: int, labels: tuple[str, ...] = ()) -> dict:
        return {"number": number, "title": f"pr {number}", "baseRefName": "master", "url": f"u{number}",
                "labels": [{"name": n} for n in labels], "mergeCommit": {"oid": f"sha{number}"},
                "closingIssuesReferences": [{"number": issue}]}

    def test_open_pr_without_story_label_is_found_by_closing_issue(self):
        [c] = self._build([self._open(100, 55)], [])
        self.assertEqual((c["id"], c["story"], c["branch"], c["merged"]), ("pr-100", "B14", "b100", False))
        self.assertEqual([k["id"] for k in c["checks"]], ["E1"])

    def test_story_labelled_open_pr_is_still_listed(self):
        [c] = self._build([self._open(101, None, ("story:W31",))], [])
        self.assertEqual((c["story"], c["handoff_path"]), ("W31", "specs/features/a/057-W31-login-web.md"))

    def test_open_pr_without_label_or_flagged_handoff_is_not_listed(self):
        self.assertEqual(self._build([self._open(102, 56)], []), [])

    def test_merged_user_facing_pr_is_a_candidate(self):
        [c] = self._build([], [self._merged(200, 55)])
        self.assertEqual((c["id"], c["stage"], c["branch"], c["merged"], c["story"]),
                         ("pr-200", "merged", "master", True, "B14"))
        self.assertEqual([k["id"] for k in c["checks"]], ["E1"])

    def test_merged_pr_with_eyeball_label_is_not_listed(self):
        for label in ("eyeball:pass", "eyeball:claude"):
            self.assertEqual(self._build([], [self._merged(201, 55, (label,))]), [])

    def test_merged_pr_without_flag_is_not_listed(self):
        self.assertEqual(self._build([], [self._merged(202, 56)]), [])


class SubmitGhFailureTests(unittest.TestCase):
    """FIX329: a failed `gh pr comment` / `gh pr edit` is a 502, never a reported label."""

    CANDIDATE = {"id": "pr-9", "kind": "pr", "number": 9, "story": "B14", "platform": "backend", "url": "u",
                 "checks": [{"id": "E1", "title": "t", "as": "none", "steps": [], "expect": "e"}]}

    def _submit(self, failing: str):
        class Result:
            def __init__(self, code: int, out: str, err: str) -> None:
                self.returncode, self.stdout, self.stderr = code, out, err

        def fake_run_captured(args, cwd=None, check=True):
            if args[:3] == ["gh", "pr", failing]:
                return Result(1, "", "HTTP 403: denied")
            return Result(0, "https://github.com/o/r/pull/9#c1\n", "")

        data = {"candidate": "pr-9", "checks": {"E1": {"result": "pass", "note": ""}}, "observations": []}
        with tempfile.TemporaryDirectory() as d, patch.object(eyeball, "ensure_labels", lambda: None), \
                patch.object(eyeball, "run_captured", fake_run_captured), patch.object(eyeball, "repo", lambda: "o/r"):
            with self.assertRaises(gitops.ApiError) as ctx:
                eyeball.submit(self.CANDIDATE, data, Path(d))
            saved = eyeball.load_results(Path(d), "pr-9")
        self.assertEqual(ctx.exception.status, 502)
        self.assertIn("HTTP 403: denied", str(ctx.exception))
        self.assertNotIn("last_submission", saved)

    def test_submit_raises_502_when_label_edit_fails(self):
        self._submit("edit")

    def test_submit_raises_502_when_comment_fails(self):
        self._submit("comment")


# --- remote eyeball -----------------------------------------------------------

class _RemoteTestCase(unittest.TestCase):
    """Runs against a throwaway project.yaml (token file in a temp dir) with remote mode forced on
    or off, a fixed LAN address and hostname, and no real firewall lookups."""
    remote_on = True

    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        (self.tmp / "project.yaml").write_text(
            f"name: demo\nport: 3999\nremote:\n  enabled: false\n  token_file: {self.tmp / 'state' / 'token'}\n"
            "  ports: {web: 3000, backend: 8080, console: 3999}\n", encoding="utf-8")
        patchers = [
            patch("console.remote.CONFIG", Config(self.tmp, self.tmp)),
            patch("console.network.lan_ip", return_value="192.168.1.42"),
            patch("console.remote.socket.gethostname", return_value="sagan"),
            patch("console.network.detect_active_firewall", return_value="ufw"),
            # the machine that hosts the demo has this file
            patch.object(showcase, "cfg", return_value={**showcase.cfg(), "public_host_file": self.tmp / "none"}),
        ]
        for patcher in patchers:
            patcher.start()
            self.addCleanup(patcher.stop)
        remote._host_cache.update(value="", at=None)
        remote.set_mode(self.remote_on)
        self.addCleanup(remote.set_mode, None)


class RemoteTokenTests(_RemoteTestCase):
    def test_token_is_created_private_and_stable(self) -> None:
        first = remote.token()
        path = self.tmp / "state" / "token"
        self.assertEqual(path.stat().st_mode & 0o777, 0o600)
        self.assertEqual(remote.token(), first)
        self.assertGreaterEqual(len(first), 32)

    def test_loopback_needs_no_token(self) -> None:
        self.assertEqual(remote.granted_by("127.0.0.1", {}, {}), "open")
        self.assertEqual(remote.granted_by("::1", {}, {}), "open")

    def test_other_addresses_without_a_token_are_refused(self) -> None:
        self.assertIsNone(remote.granted_by("192.168.1.9", {}, {}))

    def test_token_accepted_from_cookie_header_or_query(self) -> None:
        token = remote.token()
        self.assertEqual(remote.granted_by("192.168.1.9", {"Cookie": f"console_token={token}"}, {}), "cookie")
        self.assertEqual(remote.granted_by("192.168.1.9", {"X-Console-Token": token}, {}), "header")
        self.assertEqual(remote.granted_by("192.168.1.9", {}, {"token": [token]}), "query")

    def test_a_wrong_token_is_refused_everywhere(self) -> None:
        remote.token()
        self.assertIsNone(remote.granted_by("192.168.1.9", {"Cookie": "console_token=nope"}, {}))
        self.assertIsNone(remote.granted_by("192.168.1.9", {"X-Console-Token": "nope"}, {}))
        self.assertIsNone(remote.granted_by("192.168.1.9", {}, {"token": ["nope"]}))

    def test_malformed_cookie_header_counts_as_no_token(self) -> None:
        self.assertIsNone(remote.cookie_token("garbage;;="))

    def test_cookie_is_http_only_strict_and_site_wide(self) -> None:
        header = remote.cookie_header("abc")
        for part in ("console_token=abc", "HttpOnly", "SameSite=Strict", "Path=/"):
            self.assertIn(part, header)


class RemoteLocalModeTests(_RemoteTestCase):
    remote_on = False

    def test_local_mode_needs_no_token_from_anyone(self) -> None:
        self.assertEqual(remote.granted_by("192.168.1.9", {}, {}), "open")

    def test_local_mode_binds_localhost_and_allows_only_local_origins(self) -> None:
        self.assertEqual(remote.listen_address(), "localhost")
        self.assertEqual(remote.allowed_origins(3999), {"http://localhost:3999", "http://127.0.0.1:3999"})

    def test_snapshot_reports_disabled(self) -> None:
        self.assertEqual(remote.snapshot(3999, True), {"enabled": False})


class RemoteModeTests(_RemoteTestCase):
    def test_binds_the_configured_address(self) -> None:
        self.assertEqual(remote.listen_address(), "0.0.0.0")

    def test_origin_allow_list_gains_lan_address_and_hostname(self) -> None:
        self.assertEqual(remote.allowed_origins(3999), {
            "http://localhost:3999", "http://127.0.0.1:3999",
            "http://192.168.1.42:3999", "http://sagan:3999"})

    def test_a_foreign_origin_is_still_rejected(self) -> None:
        handler = _FakeHandler({"Origin": "http://evil.example:3999"})
        with self.assertRaises(gitops.ApiError):
            handler._reject_cross_origin()

    def test_the_lan_origin_is_accepted(self) -> None:
        _FakeHandler({"Origin": "http://192.168.1.42:3999"})._reject_cross_origin()

    def test_urls_use_the_lan_address(self) -> None:
        self.assertEqual(remote.urls(3999), {
            "web": "http://192.168.1.42:3000", "swagger": "http://192.168.1.42:8080/swagger-ui.html",
            "console": "http://192.168.1.42:3999"})

    def test_firewall_command_opens_all_three_ports_in_one_ufw_rule(self) -> None:
        fw = remote.firewall(3999)
        self.assertEqual(fw["command"], "sudo ufw allow from 192.168.1.0/24 to any port 3000,3999,8080 proto tcp")
        self.assertEqual((fw["active"], fw["subnet"]), ("ufw", "192.168.1.0/24"))

    def test_firewalld_command_lists_each_port(self) -> None:
        self.assertEqual(network.firewall_remedy_for_ports("firewalld", [8080, 3000], "10.0.0.0/24"),
                         "sudo firewall-cmd --add-port=3000/tcp --add-port=8080/tcp")

    def test_snapshot_hides_the_token_from_remote_users(self) -> None:
        shown = remote.snapshot(3999, loopback=False)
        self.assertNotIn("console_with_token", shown["urls"])
        self.assertNotIn(remote.token(), repr(shown))
        local = remote.snapshot(3999, loopback=True)
        self.assertEqual(local["urls"]["console_with_token"], f"http://192.168.1.42:3999/?token={remote.token()}")
        self.assertEqual(local["ports"], {"web": 3000, "backend": 8080, "console": 3999})


class DemoInputTests(unittest.TestCase):
    def setUp(self) -> None:
        demo_input._web_cache.update(mtime=None, value="")

    def test_web_value_is_a_json_array(self) -> None:
        self.assertEqual(demo_input.count(demo_input.web_value()), 6)

    def test_web_value_is_cached_until_accounts_change(self) -> None:
        with tempfile.TemporaryDirectory() as d:
            accounts = Path(d) / "accounts.yaml"
            accounts.write_text("x: {}\n", encoding="utf-8")
            with patch.object(demo_input, "ACCOUNTS", accounts), \
                    patch.object(demo_input, "_run", return_value="[]") as run:
                demo_input.web_value()
                demo_input.web_value()
                self.assertEqual(run.call_count, 1)
                os.utime(accounts, (1, 1))
                demo_input.web_value()
                self.assertEqual(run.call_count, 2)

    def test_write_mobile_file_writes_the_define_file(self) -> None:
        with tempfile.TemporaryDirectory() as d:
            path = demo_input.write_mobile_file(Path(d))
            self.assertEqual(path, Path(d) / "demo-accounts.json")
            define = json.loads(path.read_text(encoding="utf-8"))
            self.assertEqual(demo_input.count(define["DEMO_ACCOUNTS"]), 3)


class ServiceTemplateTests(_RemoteTestCase):
    def test_expand_fills_demo_accounts_web_shell_quoted(self) -> None:
        with patch.object(demo_input, "web_value", return_value='[{"name":"it\'s"}]'):
            self.assertEqual(remote.expand("X={demo_accounts_web}"), "X='[{\"name\":\"it'\"'\"'s\"}]'")

    def test_web_start_command_carries_the_demo_accounts(self) -> None:
        start = services.services_config()["web"]["start"]
        self.assertTrue(start.startswith("VITE_DEMO_ACCOUNTS='["), start[:40])

    def test_storybook_start_does_not_carry_the_demo_accounts(self) -> None:
        self.assertNotIn("VITE_DEMO_ACCOUNTS", services.services_config()["storybook"]["start"])

    def test_expand_fills_every_placeholder_and_leaves_other_braces(self) -> None:
        self.assertEqual(remote.expand("{bind} {host} {hostname} [{api_base}] ${HOME} {x}"),
                         "0.0.0.0 192.168.1.42 sagan [] ${HOME} {x}")

    def test_remote_web_start_uses_a_relative_api_and_binds_the_lan(self) -> None:
        start = services.services_config()["web"]["start"]
        self.assertIn("VITE_API_URL=/api/v1 ", start)
        self.assertIn("__VITE_ADDITIONAL_SERVER_ALLOWED_HOSTS=sagan", start)
        self.assertTrue(start.endswith("--host 0.0.0.0"))

    def test_remote_backend_start_points_emailed_links_at_the_public_web_url(self) -> None:
        start = services.services_config()["backend"]["start"]
        self.assertIn("MUNSERV_APP_ADMIN_PORTAL_URL=http://192.168.1.42:3000", start)

    def test_remote_backend_start_allows_the_lan_web_origin(self) -> None:
        start = services.services_config()["backend"]["start"]
        self.assertIn("http://192.168.1.42:*", start)

    def test_backend_photo_links_use_the_address_of_the_testers_browser(self) -> None:
        self.assertIn(" PUBLIC_BASE_URL=http://192.168.1.42:8080 ", services.services_config()["backend"]["start"])
        self.assertIn(" PUBLIC_BASE_URL=http://192.168.1.42:8090 ", showcase.backend_command(Path("/w/app.jar")))

    def test_showcase_backend_allows_the_lan_web_origin(self) -> None:
        command = showcase.backend_command(Path("/w/app.jar"))
        self.assertIn("http://192.168.1.42:*", command)

    def test_health_checks_keep_probing_localhost(self) -> None:
        cfg = services.services_config()
        self.assertEqual(cfg["web"]["health"], "http://localhost:3000")
        self.assertEqual(cfg["web"]["url"], "http://192.168.1.42:3000")

    def test_local_mode_keeps_todays_commands(self) -> None:
        remote.set_mode(False)
        web = services.services_config()["web"]
        self.assertIn("VITE_API_URL=http://localhost:8080/api/v1 ", web["start"])
        self.assertTrue(web["start"].endswith("--host localhost"))
        self.assertEqual(web["url"], "http://localhost:3000")


class _ServerTestCase(_RemoteTestCase):
    """A real console server on an ephemeral port. Every request is treated as non-loopback unless
    a test says otherwise, because the test client is itself on loopback."""

    def setUp(self) -> None:
        super().setUp()
        from http.server import ThreadingHTTPServer
        self.is_loopback = patch("console.remote.is_loopback", return_value=False)
        self.is_loopback.start()
        self.addCleanup(self.is_loopback.stop)
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.port = self.server.server_address[1]
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)

    def request(self, path, headers=None, method="GET", body=None):
        import http.client
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        conn.request(method, path, body=body, headers=headers or {})
        response = conn.getresponse()
        response.read()
        conn.close()
        return response


class ConsoleAuthHttpTests(_ServerTestCase):
    def test_static_files_and_api_are_refused_without_a_token(self) -> None:
        self.assertEqual(self.request("/").status, 403)
        self.assertEqual(self.request("/app.css").status, 403)
        self.assertEqual(self.request("/api/remote").status, 403)

    def test_post_is_refused_without_a_token_and_reaches_routing_with_one(self) -> None:
        json_headers = {"Content-Type": "application/json"}
        self.assertEqual(self.request("/api/nope", json_headers, "POST", "{}").status, 403)
        with_token = {**json_headers, "X-Console-Token": remote.token()}
        self.assertEqual(self.request("/api/nope", with_token, "POST", "{}").status, 404)

    def test_header_token_is_accepted(self) -> None:
        self.assertEqual(self.request("/app.css", {"X-Console-Token": remote.token()}).status, 200)

    def test_wrong_token_is_refused(self) -> None:
        self.assertEqual(self.request("/?token=wrong").status, 403)

    def test_query_token_sets_the_cookie_and_redirects_without_the_token(self) -> None:
        response = self.request(f"/?token={remote.token()}")
        self.assertEqual(response.status, 302)
        self.assertEqual(response.getheader("Location"), "/")
        self.assertIn(f"console_token={remote.token()}", response.getheader("Set-Cookie"))

    def test_cookie_then_opens_the_page(self) -> None:
        self.assertEqual(self.request("/", {"Cookie": f"console_token={remote.token()}"}).status, 200)

    def test_loopback_is_exempt(self) -> None:
        self.is_loopback.stop()
        self.addCleanup(self.is_loopback.start)
        self.assertEqual(self.request("/").status, 200)

    def test_local_mode_serves_everyone_without_a_token(self) -> None:
        remote.set_mode(False)
        self.assertEqual(self.request("/").status, 200)

    def test_on_wsl_a_local_caller_needs_the_token_in_both_modes(self) -> None:
        """A container that calls host.docker.internal arrives from 127.0.0.1 there."""
        self.is_loopback.stop()
        self.addCleanup(self.is_loopback.start)
        with patch.dict(os.environ, {"WSL_DISTRO_NAME": "Ubuntu"}):
            for mode in (True, False):
                with self.subTest(remote_mode=mode):
                    remote.set_mode(mode)
                    self.assertEqual(self.request("/").status, 403)
                    self.assertEqual(self.request("/api/state").status, 403)
                    self.assertEqual(self.request("/api/showcase/stop", {"Content-Type": "application/json"},
                                                  "POST", "{}").status, 403)
                    self.assertEqual(self.request("/", {"X-Console-Token": remote.token()}).status, 200)

    def test_wsl_is_recognised_without_its_variable(self) -> None:
        release = self.tmp / "osrelease"
        for text, wsl in (("6.18.58.1-microsoft-standard-WSL2", True), ("6.8.0-45-generic", False)):
            release.write_text(text, encoding="utf-8")
            with self.subTest(kernel=text), patch.object(remote, "KERNEL_RELEASE_FILE", release):
                self.assertEqual(remote.trusts_loopback(), not wsl)

    def test_the_link_for_this_machine_works_in_both_modes(self) -> None:
        for wsl, mode in ((False, True), (False, False), (True, True), (True, False)):
            remote.set_mode(mode)
            with self.subTest(wsl=wsl, remote=mode), patch.object(remote, "on_wsl", return_value=wsl):
                expected = f"http://localhost:3999/?token={remote.token()}" if wsl else "http://localhost:3999/"
                self.assertEqual(remote.local_url(3999), expected)

    def test_on_wsl_the_console_stays_on_localhost_and_its_link_carries_the_token(self) -> None:
        remote.set_mode(None)
        with patch.dict(os.environ, {"WSL_DISTRO_NAME": "Ubuntu"}):
            self.assertEqual(remote.listen_address(), "localhost")
            self.assertEqual(remote.console_url(3999, with_token=True), f"http://localhost:3999/?token={remote.token()}")


class RestartReasonTests(unittest.TestCase):
    base = dict(detached=False, tracked_running=True, healthy=True, recorded_sha="abc1234", head_sha="abc1234")

    def reason(self, **overrides):
        return ensure.restart_reason(**{**self.base, **overrides})

    def test_unchanged_healthy_service_is_left_alone(self) -> None:
        self.assertIsNone(self.reason())

    def test_exited_process_restarts(self) -> None:
        self.assertEqual(self.reason(tracked_running=False), "process exited")

    def test_never_started_service_starts(self) -> None:
        self.assertEqual(self.reason(tracked_running=False, recorded_sha=None), "not running")

    def test_moved_checkout_restarts(self) -> None:
        self.assertIn("abc1234 -> def5678", self.reason(head_sha="def5678"))

    def test_unhealthy_service_restarts(self) -> None:
        self.assertEqual(self.reason(healthy=False), "unhealthy")

    def test_detached_service_is_kept_while_healthy_even_if_the_checkout_moved(self) -> None:
        self.assertIsNone(self.reason(detached=True, tracked_running=False, head_sha="def5678"))

    def test_detached_service_starts_when_down(self) -> None:
        self.assertEqual(self.reason(detached=True, tracked_running=False, healthy=False), "not running")


class EnsureFlowTests(_RemoteTestCase):
    """ensure() with git, gh and the service processes mocked: what it starts, what it keeps."""
    CFG = {"db": {"health": "tcp:1", "detached": True}, "photo-store": {"health": "http://h/p", "detached": True},
           "backend": {"health": "http://h/b"}, "web": {"health": "http://h/w"}}
    HEALTH_OWNER = {"tcp:1": "db", "http://h/p": "photo-store", "http://h/b": "backend", "http://h/w": "web"}

    def setUp(self) -> None:
        super().setUp()
        self.up, self.running, self.shas = set(), set(), {}
        self.head = "aaa1111"
        self.stopped, self.started = [], []

        def start(name, checkout):
            self.started.append(name)
            self.running.add(name)
            self.up.add(name)
            self.shas[name] = self.head

        def stop(name, checkout):
            self.stopped.append(name)
            self.running.discard(name)
            self.up.discard(name)

        patchers = [
            patch.object(ensure, "pr_branch", return_value="feat/x"),
            patch.object(ensure, "checkout_branch"),
            patch.object(ensure, "current_sha", side_effect=lambda c: self.head),
            patch.object(ensure, "story_accounts", return_value={"admin": {"email": "a@b", "password": "pw"}}),
            patch.object(ensure, "HEALTH_POLL_SECONDS", 0),
            patch.object(ensure, "STOP_TIMEOUT_SECONDS", 0),
            patch.object(services, "services_config", return_value=self.CFG),
            patch.object(services, "prepare_needed", return_value=False),
            patch.object(services, "process_status",
                         side_effect=lambda n: {"running": n in self.running, "exit_code": None}),
            patch.object(services, "health_ok", side_effect=lambda h: self.HEALTH_OWNER[h] in self.up),
            patch.object(services, "recorded_shas", side_effect=lambda c: dict(self.shas)),
            patch.object(services, "start_service", side_effect=start),
            patch.object(services, "stop_service", side_effect=stop),
            patch.object(services, "latest_otp", return_value="123456 (for 0821234567)"),
        ]
        for patcher in patchers:
            patcher.start()
            self.addCleanup(patcher.stop)
        self.checkout = self.tmp / "checkout"

        closing._session.update(pr=None, opened=[], due=None)
        self.addCleanup(closing._session.update, pr=None, opened=[], due=None)

    def run_ensure(self):
        return ensure.ensure(42, self.checkout, 3999)

    CHECKS = {"kind": "pr", "number": 42, "checks": [{"id": "E1"}, {"id": "E2"}]}

    def submit(self, number=42, **results):
        return closing.submitted({**self.CHECKS, "number": number}, {"checks": {k: {"result": v} for k, v in results.items()}})

    def close_when_due(self, after: float, showcase_up: bool = False) -> list[str]:
        with patch.object(closing.time, "time", return_value=closing.time.time() + after), \
                patch.object(showcase, "is_up", return_value=showcase_up):
            return closing.close(self.checkout) if closing.due() else []

    def test_everything_ensure_started_stops_after_the_last_check_is_submitted(self) -> None:
        self.run_ensure()
        self.assertEqual(self.close_when_due(3600), [])
        self.assertTrue(self.submit(E1="pass", E2="fail"))
        self.assertEqual(self.close_when_due(1), [], "the tester still reads the result")
        self.assertEqual(self.close_when_due(closing.GRACE_SECONDS + 1), ["web", "backend", "photo-store", "db"])
        self.assertEqual(self.up, set())
        self.assertFalse(closing.waiting())

    def test_it_closes_without_a_submit_after_the_hours_of_the_setting(self) -> None:
        before = closing.time.time()
        closes_at = self.run_ensure()["closes_at"]
        self.assertAlmostEqual(closes_at - before, 12 * 3600, delta=5)
        self.assertEqual(self.close_when_due(12 * 3600 - 60), [])
        self.assertEqual(len(self.close_when_due(12 * 3600 + 60)), 4)

    def test_a_submit_with_open_checks_or_of_another_pr_closes_nothing(self) -> None:
        self.run_ensure()
        self.assertFalse(self.submit(E1="pass"))
        self.assertFalse(self.submit(E1="pass", E2=None))
        self.assertFalse(self.submit(number=7, E1="pass", E2="pass"))
        self.assertEqual(self.close_when_due(3600), [])

    def test_what_was_up_before_ensure_stays_up(self) -> None:
        self.up |= {"db", "web"}
        self.running.add("web")
        self.shas["web"] = self.head
        self.run_ensure()
        self.run_ensure()  # a second run must not forget what the first one opened
        self.submit(E1="pass", E2="pass")
        self.assertEqual(self.close_when_due(closing.GRACE_SECONDS + 1), ["backend", "photo-store"])
        self.assertEqual(self.up, {"db", "web"})

    def test_the_photo_store_stays_while_a_showcase_uses_it(self) -> None:
        self.run_ensure()
        self.submit(E1="pass", E2="pass")
        self.assertEqual(self.close_when_due(closing.GRACE_SECONDS + 1, showcase_up=True), ["web", "backend", "db"])

    def test_nothing_closes_while_a_submit_runs(self) -> None:
        self.run_ensure()
        eyeball.begin_submit("pr-42")
        self.addCleanup(eyeball.end_submit, "pr-42")
        self.assertEqual(self.close_when_due(13 * 3600), [])

    def test_a_failed_ensure_closes_what_it_had_started(self) -> None:
        with patch.object(ensure, "run_auto", side_effect=gitops.ApiError("broken", 502)):
            with self.assertRaises(gitops.ApiError):
                self.run_ensure()
        self.assertEqual(len(self.close_when_due(closing.GRACE_SECONDS + 1)), 4)

    def test_a_wrong_pr_number_leaves_the_open_check_alone(self) -> None:
        self.run_ensure()
        with patch.object(ensure, "pr_branch", side_effect=gitops.ApiError("cannot read PR #43", 404)):
            with self.assertRaises(gitops.ApiError):
                ensure.ensure(43, self.checkout, 3999)
        self.assertEqual(self.close_when_due(3600), [])

    def test_result_shape(self) -> None:
        result = self.run_ensure()
        self.assertEqual(result["pr"], 42)
        self.assertEqual(result["sha"], "aaa1111")
        self.assertEqual(set(result["services"]), {"db", "photo-store", "backend", "web"})
        self.assertEqual(result["urls"]["web"], "http://192.168.1.42:3000")
        self.assertEqual(result["urls"]["console"], f"http://192.168.1.42:3999/?token={remote.token()}")
        self.assertEqual(result["accounts"]["admin"]["password"], "pw")
        self.assertEqual(result["otp"], "123456 (for 0821234567)")
        self.assertIn("ufw allow from 192.168.1.0/24", result["firewall_command"])

    def test_first_run_starts_everything_without_calling_it_a_restart(self) -> None:
        result = self.run_ensure()
        self.assertEqual(self.started, ["db", "photo-store", "backend", "web"])
        self.assertTrue(all(not s["restarted"] and s["state"] == "up" for s in result["services"].values()))

    def test_the_photo_store_starts_before_the_backend_when_the_database_already_runs(self) -> None:
        self.up.add("db")
        self.run_ensure()
        self.assertEqual(self.started, ["photo-store", "backend", "web"])

    def test_second_run_with_nothing_changed_starts_nothing(self) -> None:
        self.run_ensure()
        self.started.clear()
        result = self.run_ensure()
        self.assertEqual((self.started, self.stopped), ([], []))
        self.assertTrue(all(not s["restarted"] for s in result["services"].values()))

    def test_a_moved_checkout_restarts_the_app_services_but_not_the_database(self) -> None:
        self.run_ensure()
        self.started.clear()
        self.head = "bbb2222"
        result = self.run_ensure()
        self.assertEqual(sorted(self.stopped), ["backend", "web"])
        self.assertTrue(result["services"]["web"]["restarted"])
        self.assertFalse(result["services"]["db"]["restarted"])
        self.assertEqual(self.shas["web"], "bbb2222")

    def test_an_exited_service_is_started_again(self) -> None:
        self.run_ensure()
        self.running.discard("web")
        self.up.discard("web")
        self.started.clear()
        self.run_ensure()
        self.assertEqual(self.started, ["web"])


class ClosingWatchTests(unittest.TestCase):
    """The watcher of a console: when the console itself ends."""

    def setUp(self) -> None:
        self.ended = threading.Event()
        self.runs_here = patch.object(showcase, "runs_here", return_value=False).start()
        patch.object(closing, "POLL_SECONDS", 0.01).start()
        patch.object(closing, "GRACE_SECONDS", 0).start()
        self.addCleanup(patch.stopall)
        self.addCleanup(closing._session.update, pr=None, opened=[], due=None)
        self.addCleanup(self.ended.set)

    def watch(self, end) -> None:
        threading.Thread(target=closing.watch, args=(lambda: Path("."), threading.Lock(), end), daemon=True).start()

    def test_a_console_for_a_check_ends_when_no_check_follows(self) -> None:
        closing.console_started()
        self.watch(self.ended.set)
        self.assertTrue(self.ended.wait(5))

    def test_it_stays_while_it_holds_the_showcase(self) -> None:
        self.runs_here.return_value = True
        closing.console_started()
        self.watch(self.ended.set)
        self.assertFalse(self.ended.wait(0.3))
        self.runs_here.return_value = False
        self.assertTrue(self.ended.wait(5))

    def test_one_failure_does_not_end_the_watch(self) -> None:
        self.runs_here.side_effect = [OSError("once"), False]
        closing.console_started()
        self.watch(self.ended.set)
        self.assertTrue(self.ended.wait(5))


class ClosedToTheNetworkTests(unittest.TestCase):
    def test_every_port_docker_opens_is_on_this_machine_only(self) -> None:
        compose = yaml.safe_load((ROOT / "infrastructure/docker/docker-compose.yml").read_text(encoding="utf-8"))
        ports = [(name, p) for name, s in compose["services"].items() for p in s.get("ports", [])]
        self.assertIn(("postgres", "127.0.0.1:5435:5432"), ports)
        self.assertEqual([p for p in ports if not p[1].startswith("127.0.0.1:")], [])

    def test_stopping_the_database_leaves_the_photo_store_alone(self) -> None:
        self.assertEqual(services.CONFIG.services_config["db"]["stop"], "docker compose stop postgres mailpit")


class EyeballUpScriptTests(unittest.TestCase):
    """scripts/eyeball-up.sh with a fake systemd, curl and python3: how it starts the console."""

    def run_script(self, systemd: bool, up: bool = False) -> str:
        with tempfile.TemporaryDirectory() as d:
            calls, bin_dir = Path(d) / "calls", Path(d) / "bin"
            bin_dir.mkdir()
            (Path(d) / "up").touch() if up else None
            fakes = {
                "systemctl": f'echo "systemctl $*" >>{calls}; ' + ("exit 0" if systemd else "exit 1"),
                "systemd-run": f'echo "systemd-run $*" >>{calls}; touch {d}/up',
                "setsid": f'echo "setsid $*" >>{calls}; touch {d}/up',
                "curl": f"test -e {d}/up",
                "python3": f'echo "python3 $*" >>{calls}',
            }
            for name, body in fakes.items():
                (bin_dir / name).write_text(f"#!/bin/sh\n{body}\n", encoding="utf-8")
                (bin_dir / name).chmod(0o755)
            env = {**os.environ, "PATH": f"{bin_dir}:{os.environ['PATH']}", "TMPDIR": d}
            result = subprocess.run(["bash", str(ROOT / "scripts/eyeball-up.sh"), "42"], env=env, text=True,
                                    capture_output=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stderr)
            return calls.read_text(encoding="utf-8")

    def test_the_console_gets_a_unit_of_its_own_and_ends_with_the_check(self) -> None:
        calls = self.run_script(systemd=True)
        self.assertRegex(calls, r"systemd-run --user .*--unit=munserv-eyeball .*--setenv=PATH=.* "
                                r"python3 -m scripts.console --remote --for-check --port 3999")
        self.assertNotIn("setsid", calls)
        self.assertIn("python3 -m scripts.console --port 3999 ensure 42", calls)

    def test_without_systemd_it_still_ends_with_the_check(self) -> None:
        calls = self.run_script(systemd=False)
        self.assertNotIn("systemd-run", calls)
        self.assertIn("setsid nohup python3 -m scripts.console --remote --for-check --port 3999", calls)

    def test_a_console_that_runs_is_used_as_it_is(self) -> None:
        calls = self.run_script(systemd=True, up=True)
        self.assertEqual(calls, "python3 -m scripts.console --port 3999 ensure 42\n")


class RunningShaTests(unittest.TestCase):
    def test_the_sha_a_service_started_from_is_recorded_per_service(self) -> None:
        with tempfile.TemporaryDirectory() as d, patch.object(services, "current_sha", side_effect=["aaa1111", "bbb2222"]):
            checkout = Path(d)
            self.assertEqual(services.recorded_shas(checkout), {})
            services.record_running_sha(checkout, "web")
            services.record_running_sha(checkout, "backend")
            self.assertEqual(services.recorded_shas(checkout), {"web": "aaa1111", "backend": "bbb2222"})
            self.assertTrue((checkout / ".console" / "running-sha").is_file())


class EnsurePrBranchTests(unittest.TestCase):
    def pr_info(self, state: str) -> str:
        return json.dumps({"headRefName": "feat/x", "baseRefName": "master", "state": state})

    def test_an_open_pr_checks_out_its_head_branch(self) -> None:
        with patch.object(ensure, "gh", return_value=self.pr_info("OPEN")), patch.object(ensure, "repo", return_value="o/r"):
            self.assertEqual(ensure.pr_branch(1), "feat/x")

    def test_a_merged_pr_checks_out_the_branch_it_merged_into(self) -> None:
        with patch.object(ensure, "gh", return_value=self.pr_info("MERGED")), patch.object(ensure, "repo", return_value="o/r"):
            self.assertEqual(ensure.pr_branch(1), "master")


class EnsureFailureTests(unittest.TestCase):
    def test_timeout_reports_the_last_log_line(self) -> None:
        with tempfile.TemporaryDirectory() as d:
            checkout = Path(d)
            services.log_path(checkout, "backend").write_text(
                "starting\nPort 8080 was already in use.\n", encoding="utf-8")
            with patch.object(services, "health_ok", return_value=False), \
                    patch.object(services, "process_status", return_value={"running": True, "exit_code": None}):
                with self.assertRaises(gitops.ApiError) as ctx:
                    ensure._wait_healthy("backend", {"health": "http://h/b"}, checkout, timeout=0)
            self.assertEqual(ctx.exception.status, 504)
            self.assertIn("Port 8080 was already in use.", str(ctx.exception))

    def test_an_exited_process_fails_at_once(self) -> None:
        with tempfile.TemporaryDirectory() as d:
            with patch.object(services, "health_ok", return_value=False), \
                    patch.object(services, "process_status", return_value={"running": False, "exit_code": 1}):
                with self.assertRaises(gitops.ApiError) as ctx:
                    ensure._wait_healthy("web", {"health": "http://h/w"}, Path(d), timeout=60)
            self.assertIn("exited with code 1", str(ctx.exception))


class EnsureReportTests(unittest.TestCase):
    RESULT = {
        "pr": 42, "sha": "aaa1111", "branch": "feat/x",
        "services": {"db": {"state": "up", "restarted": False, "reason": "unchanged"},
                     "web": {"state": "up", "restarted": True, "reason": "checkout moved (a -> b)"}},
        "urls": {"web": "http://h:3000", "swagger": "http://h:8080/swagger-ui.html",
                 "console": "http://h:3999/?token=t"},
        "accounts": {"admin": {"email": "a@b", "password": "pw"}}, "otp": None,
        "firewall_command": "sudo ufw allow from 10.0.0.0/24 to any port 3000,3999,8080 proto tcp",
    }

    def test_report_lists_links_accounts_and_the_firewall_command(self) -> None:
        text = ensure.format_report(self.RESULT)
        for expected in ("PR #42 at aaa1111", "web: up (restarted: checkout moved (a -> b))",
                         "Web:     http://h:3000", "Swagger: http://h:8080/swagger-ui.html",
                         "Console: http://h:3999/?token=t", "admin: a@b / pw", "sudo ufw allow from 10.0.0.0/24"):
            self.assertIn(expected, text)
        self.assertNotIn("OTP", text)

    def test_report_omits_the_firewall_block_in_local_mode(self) -> None:
        self.assertNotIn("First time", ensure.format_report({**self.RESULT, "firewall_command": None}))


class CostAggregateTests(unittest.TestCase):
    @staticmethod
    def _point(value, nanos, **attrs):
        return {"asDouble": value, "timeUnixNano": str(nanos),
                "attributes": [{"key": k, "value": {"stringValue": v}} for k, v in attrs.items()]}

    def _doc(self, metric, points, story=None):
        resource = [{"key": "story.id", "value": {"stringValue": story}}] if story else []
        return json.dumps({"resourceMetrics": [{"resource": {"attributes": resource},
                           "scopeMetrics": [{"metrics": [{"name": metric, "sum": {"dataPoints": points}}]}]}]})

    def _aggregate(self, lines: list[str]) -> dict:
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "metrics.jsonl"
            path.write_bytes("\n".join(lines).encode())
            return cost.aggregate(path)

    def test_groups_cost_and_tokens_by_day_agent_model_and_story(self) -> None:
        day1, day2 = 1_793_293_476_000_000_000, 1_793_293_476_000_000_000 + 2 * 86_400 * 10**9
        result = self._aggregate([
            self._doc(cost.COST_METRIC, [self._point(0.5, day1, model="opus"),
                                         self._point(0.25, day2, model="haiku", **{"agent.name": "clerk"})], story="W1"),
            self._doc(cost.TOKEN_METRIC, [self._point(100, day1, model="opus", type="output"),
                                          self._point(7, day2, model="haiku", type="cacheRead",
                                                      **{"agent.name": "clerk"})], story="W1"),
        ])
        self.assertAlmostEqual(result["total"]["cost"], 0.75)
        by = lambda dim: {r["key"]: r for r in result[dim]}  # noqa: E731
        self.assertEqual(set(by("agent")), {"main", "clerk"})
        self.assertAlmostEqual(by("agent")["clerk"]["cost"], 0.25)
        self.assertEqual(by("agent")["clerk"]["tokens"]["cacheRead"], 7)
        self.assertEqual(by("model")["opus"]["tokens"]["output"], 100)
        self.assertEqual(set(by("story")), {"W1"})
        self.assertEqual(len(result["day"]), 2)
        self.assertGreater(result["day"][0]["key"], result["day"][1]["key"])  # newest day first

    def test_a_run_without_a_story_lands_under_none(self) -> None:
        result = self._aggregate([self._doc(cost.COST_METRIC, [self._point(1.0, 10**18, model="m")])])
        self.assertEqual([r["key"] for r in result["story"]], [cost.NO_STORY])

    def test_ignores_other_metrics_blank_nul_padded_and_truncated_lines(self) -> None:
        good = self._doc(cost.COST_METRIC, [self._point(2.0, 10**18, model="m")])
        result = self._aggregate(["\0\0\0" + good, "", '{"resourceMetrics": [{"trunc',
                                  self._doc("claude_code.session.count", [self._point(1, 10**18)])])
        self.assertAlmostEqual(result["total"]["cost"], 2.0)

    def test_a_missing_file_reports_unavailable_not_an_error(self) -> None:
        with tempfile.TemporaryDirectory() as d, patch.object(cost.CONFIG, "_raw",
                                                              return_value={"telemetry_dir": d + "/none"}):
            cost._cache["key"] = None
            snapshot = cost.get_snapshot()
        self.assertFalse(snapshot["available"])
        self.assertEqual(snapshot["agent"], [])


class ProbeAllTests(unittest.TestCase):
    def test_slow_checks_run_at_the_same_time_and_manual_services_are_not_checked(self) -> None:
        meeting = threading.Barrier(3, timeout=5)  # breaks unless all three checks are under way together

        def check(health: str) -> bool:
            meeting.wait()
            return health == "tcp:2"

        cfg = {"a": {"health": "tcp:1"}, "b": {"health": "tcp:2"}, "c": {"health": "tcp:3"}, "m": {"manual": True}}
        with patch.object(services, "health_ok", side_effect=check):
            self.assertEqual(services.probe_all(cfg), {"a": False, "b": True, "c": False})
        self.assertEqual(services.probe_all({}), {})


class ShowcaseBusyHttpTests(_ServerTestCase):
    def test_nothing_pulls_the_showcase_away_under_a_reset(self) -> None:
        services._jobs.clear()
        self.addCleanup(services._jobs.clear)
        services.claim_job("demo", "reset")
        self.is_loopback.stop()
        with patch("console.remote.is_loopback", return_value=True), \
                patch.object(showcase, "update") as update, patch.object(showcase, "start") as start, \
                patch.object(showcase, "stop") as stop, patch.object(services, "stop_service") as stop_service:
            for path, body in (("/api/showcase/update", "{}"), ("/api/showcase/start", "{}"),
                               ("/api/showcase/stop", "{}"), ("/api/showcase/check", "{}"),
                               ("/api/service/start", '{"name": "demo-backend"}'),
                               ("/api/service/stop", '{"name": "demo-web"}')):
                with self.subTest(path=path):
                    response = self.request(path, {"Content-Type": "application/json"}, "POST", body)
                    self.assertEqual(response.status, 409)
            for call in (update, start, stop, stop_service):
                call.assert_not_called()
        self.is_loopback.start()


class ShowcaseResetTests(unittest.TestCase):
    SETTINGS = {"database": "munserv_demo", "photo_bucket": "munserv-demo", "photo_container": "munserv-photos",
                "db_host": "localhost", "db_port": 5435, "db_user": "munserv", "db_password": "secret",
                "checkout_dir": ROOT.parent / "munserv-demo", "backend_port": 8090, "web_port": 4000}

    def setUp(self) -> None:
        services._jobs.clear()
        self.addCleanup(services._jobs.clear)

    def _run(self, steps_of) -> tuple[dict, str]:
        with tempfile.TemporaryDirectory() as tmp:
            job = services.new_job("demo", "reset")
            showcase_reset._run_steps(job["id"], Path(tmp), "showcase reset", steps_of)
            return job, services.log_path(Path(tmp), showcase_reset.RESET_LOG).read_text(encoding="utf-8")

    def test_the_configured_showcase_passes_the_guard(self):
        showcase_reset.guard(showcase.cfg())

    def test_any_other_database_or_bucket_is_refused(self):
        for change in ({"database": "munserv_dev"}, {"database": "munserv_demo; DROP DATABASE munserv_dev"},
                       {"database": "munserv_demo\n"}, {"photo_bucket": "munserv-dev"},
                       {"photo_bucket": "../munserv-demo"}, {"photo_container": "x; rm -rf /"}):
            with self.subTest(change=change), self.assertRaises(gitops.ApiError):
                showcase_reset.guard({**self.SETTINGS, **change})

    def test_a_folder_that_is_not_a_demo_worktree_is_refused(self):
        with tempfile.TemporaryDirectory() as tmp:
            clone = Path(tmp) / "other-demo"
            (clone / ".git").mkdir(parents=True)
            for folder in (ROOT, Path(tmp) / "munserv", clone, Path(tmp) / "munserv-demo" / ".."):
                with self.subTest(folder=folder), self.assertRaises(gitops.ApiError):
                    showcase_reset.guard({**self.SETTINGS, "checkout_dir": folder})

    def test_a_refused_reset_starts_no_job(self):
        with patch.object(showcase, "cfg", return_value={**self.SETTINGS, "database": "munserv_dev"}), \
                patch.object(showcase_reset, "_start_job") as started, self.assertRaises(gitops.ApiError):
            showcase_reset.start_reset(Path("/w"))
        started.assert_not_called()

    def test_nothing_is_deleted_when_the_showcase_could_not_start_again(self):
        refusal = gitops.ApiError("The photo store is down", 409)
        with patch.object(showcase_reset, "is_worktree", return_value=True), \
                patch.object(showcase, "require_startable", side_effect=refusal), \
                patch.object(showcase_reset, "_start_job") as started, self.assertRaises(gitops.ApiError):
            showcase_reset.start_reset(Path("/w"))
        started.assert_not_called()

    def test_the_commands_name_the_showcase_only(self):
        drop = showcase_reset.drop_database_command(self.SETTINGS)
        self.assertEqual(drop[-1], "DROP DATABASE IF EXISTS munserv_demo WITH (FORCE)")
        self.assertNotIn("secret", " ".join(drop))
        refill = showcase_reset.refill_bucket_command(self.SETTINGS)
        self.assertEqual(refill[:4], ["docker", "exec", "munserv-photos", "sh"])
        self.assertIn("find /data/munserv-demo -mindepth 1 -delete", refill[-1])
        self.assertNotIn("munserv-dev", refill[-1])
        self.assertEqual(showcase_reset.clean_uploads_command(Path("/w/munserv-demo"))[1:3],
                         ["-C", str(Path("/w/munserv-demo"))])

    def test_the_steps_stop_first_and_check_last(self):
        names = [name for name, _ in showcase_reset.reset_steps(Path("/w"), self.SETTINGS, None)]
        self.assertEqual(names[0], "stop the showcase")
        self.assertLess(names.index("empty the photo bucket"), names.index("start the showcase"))
        self.assertLess(names.index("start the showcase"), names.index("seed it"))
        self.assertEqual(names[-1], "check the people")

    def test_a_reset_empties_the_logs_after_the_old_backend_and_before_the_new_one(self):
        steps = showcase_reset.reset_steps(Path("/w"), self.SETTINGS, None)
        names = [name for name, _ in steps]
        self.assertLess(names.index("stop the showcase"), names.index("empty the logs"))
        self.assertEqual(names.index("empty the logs") + 1, names.index("start the showcase"))
        with tempfile.TemporaryDirectory() as tmp:
            for name in (*showcase.SERVICES, "backend"):
                services.log_path(Path(tmp), name).write_text("real.person@gmail.com", encoding="utf-8")
            dict(showcase_reset.reset_steps(Path(tmp), self.SETTINGS, None))["empty the logs"]()
            self.assertEqual([services.tail_log(Path(tmp), name) for name in showcase.SERVICES], ["", ""])
            self.assertEqual(services.tail_log(Path(tmp), "backend"), "real.person@gmail.com")

    def test_the_showcase_does_not_log_the_values_of_a_query(self):
        self.assertIn(" LOGGING_LEVEL_ORG_HIBERNATE_ORM_JDBC_BIND=INFO SPRING_PROFILES_ACTIVE=",
                      showcase.backend_command(Path("/w/app.jar")))

    def test_a_second_reset_joins_the_first_and_every_other_job_is_refused(self):
        with patch.object(showcase_reset.threading, "Thread") as thread:
            first = showcase_reset._start_job("reset", Path("/w"), "t", list)
            self.assertEqual(showcase_reset._start_job("reset", Path("/w"), "t", list)["id"], first["id"])
            self.assertEqual(thread.call_count, 1)
            with self.assertRaises(gitops.ApiError) as raised:
                showcase_reset.start_check(Path("/w"))
            self.assertEqual((raised.exception.status, str(raised.exception)),
                             (409, "The showcase is busy: a reset is running"))
            with patch.object(showcase, "is_worktree", return_value=False), self.assertRaises(gitops.ApiError):
                showcase.start_build(Path("/w"))
            with self.assertRaises(gitops.ApiError):
                showcase.refuse_while_resetting()
            services.finish_job(first["id"], "success", "done")
            showcase.refuse_while_resetting()
            showcase_reset.start_check(Path("/w"))
            with self.assertRaises(gitops.ApiError):
                showcase_reset._start_job("reset", Path("/w"), "t", list)

    def test_requests_at_the_same_moment_make_one_job(self):
        gate, won = threading.Barrier(12), []

        def ask():
            gate.wait()
            won.append(services.claim_job("demo", "reset")[1])

        threads = [threading.Thread(target=ask) for _ in range(12)]
        for thread in threads:
            thread.start()
        for thread in threads:
            thread.join()
        self.assertEqual(sum(won), 1)

    def test_the_reset_waits_for_both_ports(self):
        probed = []
        with patch.object(showcase, "stop"), patch.object(showcase, "cfg", return_value=self.SETTINGS), \
                patch.object(services, "health_ok", side_effect=lambda health: probed.append(health) or False):
            showcase_reset._stop(Path("/w"))
        self.assertEqual(probed, ["tcp:8090", "tcp:4000"])

    def test_a_site_that_does_not_start_fails_the_reset(self):
        steps = dict(showcase_reset.reset_steps(Path("/w"), self.SETTINGS, None))
        with patch.object(services, "health_ok", return_value=False), \
                patch.object(showcase_reset, "PORT_WAIT_SECONDS", -1), \
                self.assertRaisesRegex(showcase_reset.StepFailed, "site did not start"):
            steps["wait for the site"]()

    def test_the_check_reads_every_table_and_cannot_write(self):
        answers = ["SELECT 1", "a@example.com\nb@example.com\n"]
        with patch.object(showcase_reset.subprocess, "run", side_effect=lambda command, **_: SimpleNamespace(
                returncode=0, stdout=answers.pop(0), stderr="")) as run:
            message = showcase_reset.check_people(self.SETTINGS)
        self.assertEqual(message, "all 2 email addresses are invented")
        for call in run.call_args_list:
            command = call.args[0]
            self.assertLess(command.index("SET default_transaction_read_only = on"), len(command) - 1)
            self.assertIn("munserv_demo", command)

    def test_a_database_error_reaches_neither_the_message_nor_the_log(self):
        failed = SimpleNamespace(returncode=1, stdout="", stderr="row: real.person@gmail.com")
        with patch.object(showcase_reset.subprocess, "run", return_value=failed):
            job, log = self._run(lambda _logf: [("check the people", lambda: showcase_reset.check_people(self.SETTINGS))])
        self.assertEqual(job["message"], "check the people: the showcase database could not be read")
        self.assertNotIn("gmail", log)

    def test_a_failing_step_ends_the_reset_under_its_own_name(self):
        ran = []

        def broken():
            raise showcase_reset.StepFailed("exit 2")

        job, log = self._run(lambda _logf: [("one", lambda: ran.append("one")), ("two", broken),
                                            ("three", lambda: ran.append("three"))])
        self.assertEqual((job["status"], job["message"], ran), ("failed", "two: exit 2", ["one"]))
        self.assertIn("FAILED: exit 2", log)

    def test_only_domains_that_nobody_can_own_are_invented(self):
        for address in ("thandi.nkosi@example.com", "admin@ward42.example.com", "Chief@Munserv.LOCAL",
                        "legacy-1@pending-migration.local"):
            self.assertTrue(showcase_reset.is_invented(address), address)
        for address in ("someone@gmail.com", "a@example.com.evil.org", "a@notexample.com", "a@example.co",
                        "example.com@evil.org", "a@com", ""):
            self.assertFalse(showcase_reset.is_invented(address), address)

    def test_the_check_tells_a_number_and_never_an_address(self):
        with patch.object(showcase_reset, "read_addresses", return_value=["a@example.com", "real.person@gmail.com"]):
            job, log = self._run(lambda _logf: [("check the people", lambda: showcase_reset.check_people(self.SETTINGS))])
        self.assertEqual(job["message"], "check the people: 1 of 2 email addresses may belong to a real person")
        self.assertNotIn("gmail", log + job["message"])

    def test_the_check_does_not_pass_on_an_empty_database(self):
        with patch.object(showcase_reset, "read_addresses", return_value=[]), \
                self.assertRaises(showcase_reset.StepFailed):
            showcase_reset.check_people(self.SETTINGS)

    def test_every_dev_account_has_an_invented_address(self):
        text = (ROOT / "scripts" / "console" / "accounts.yaml").read_text(encoding="utf-8")
        addresses = re.findall(r"^\s*email:\s*(\S+)", text, re.MULTILINE)
        self.assertGreater(len(addresses), 5)
        self.assertEqual([a for a in addresses if not showcase_reset.is_invented(a)], [])


class ShowcaseTests(unittest.TestCase):
    def test_config_defaults_place_the_worktree_beside_the_repo(self):
        settings = showcase.cfg()
        self.assertEqual(settings["checkout_dir"], ROOT.parent / "munserv-demo")
        self.assertEqual((settings["backend_port"], settings["web_port"], settings["database"]), (8090, 4000, "munserv_demo"))

    def test_demo_services_exist_with_the_showcase_ports(self):
        cfg = services.services_config()
        self.assertIn(":8090/", cfg["demo-backend"]["health"])
        self.assertTrue(cfg["demo-web"]["health"].endswith(":4000"))
        self.assertTrue(cfg["demo-build"]["manual"])
        self.assertTrue(all(cfg[name].get("showcase") for name in ("demo-backend", "demo-web", "demo-build")))

    def test_database_commands_create_only_the_showcase_database(self):
        probe, create, extensions = showcase.database_commands(showcase.cfg())
        self.assertIn("datname = 'munserv_demo'", probe[-1])
        self.assertEqual(create[-1], "CREATE DATABASE munserv_demo")
        self.assertIn("munserv_demo", extensions)
        self.assertIn("postgis", " ".join(extensions))
        self.assertEqual(extensions[-1], "ALTER DATABASE munserv_demo SET log_min_messages = fatal")

    def test_database_name_is_validated_before_it_reaches_sql(self):
        with self.assertRaises(gitops.ApiError):
            showcase.database_commands({**showcase.cfg(), "database": "x; DROP DATABASE munserv_dev"})

    def test_backend_command_runs_the_jar_under_the_demo_profile(self):
        command = showcase.backend_command(Path("/w/munserv-demo/backend/build/libs/app.jar"))
        self.assertIn("SPRING_PROFILES_ACTIVE=local,mailpit,demo", command)
        self.assertTrue(command.endswith("java -jar /w/munserv-demo/backend/build/libs/app.jar"))

    def test_web_is_served_by_vite_preview_on_4000_and_proxied_to_8090(self):
        command = showcase.web_command()
        self.assertIn("PREVIEW_API_TARGET=http://localhost:8090", command)
        self.assertIn("vite preview", command)
        self.assertIn("--port 4000 --strictPort", command)
        self.assertEqual(showcase.web_build_env()["VITE_API_URL"], "/api/v1")

    def test_web_build_env_carries_the_demo_accounts(self):
        self.assertEqual(demo_input.count(showcase.web_build_env()["VITE_DEMO_ACCOUNTS"]), 6)

    def test_built_jar_skips_the_plain_jar(self):
        with tempfile.TemporaryDirectory() as tmp:
            libs = Path(tmp) / "backend" / "build" / "libs"
            libs.mkdir(parents=True)
            (libs / "app-plain.jar").write_text("")
            (libs / "app.jar").write_text("")
            with patch.object(showcase, "checkout", return_value=Path(tmp)):
                self.assertEqual(showcase.built_jar(), libs / "app.jar")

    def test_start_is_refused_when_its_stores_do_not_come_up(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(showcase, "checkout", return_value=Path(tmp)), \
                patch.object(showcase, "built_jar", return_value=Path(tmp) / "app.jar"), \
                patch.object(showcase, "run_captured", side_effect=gitops.CommandError("no docker")) as run, \
                patch.object(services, "start_tracked_process") as started:
            (Path(tmp) / "web" / "dist").mkdir(parents=True)
            with self.assertRaises(gitops.ApiError) as raised:
                showcase.start(Path(tmp))
        self.assertEqual(raised.exception.status, 409)
        self.assertIn("no docker", str(raised.exception))
        run.assert_called_once()
        started.assert_not_called()

    def test_a_running_photo_store_of_development_stays_as_it_is(self):
        with patch.object(showcase, "run_captured") as run:
            showcase.ensure_stores()
        database, photos = (call.args[0] for call in run.call_args_list)
        self.assertEqual((database[-1], "--no-recreate" in database), ("showcase-db", False))
        self.assertEqual((photos[-1], "--no-recreate" in photos), ("photo-store", True))

    def test_in_local_mode_nothing_of_the_showcase_listens_on_the_network(self):
        self.addCleanup(remote.set_mode, None)
        remote.set_mode(False)
        self.assertTrue(showcase.backend_command(Path("/a.jar")).startswith("SERVER_ADDRESS=127.0.0.1 "))
        self.assertIn("--host 127.0.0.1 ", showcase.web_command())
        self.assertEqual(showcase.remote_block()["firewall"], {"command": ""})
        remote.set_mode(True)
        self.assertNotIn("SERVER_ADDRESS", showcase.backend_command(Path("/a.jar")))
        self.assertIn("--host 0.0.0.0 ", showcase.web_command())

    def test_start_without_a_build_is_refused(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(showcase, "checkout", return_value=Path(tmp)):
            with self.assertRaises(gitops.ApiError) as raised:
                showcase.start(Path(tmp))
        self.assertEqual(raised.exception.status, 409)

    @staticmethod
    def _origin_fixture(tmp_path: Path):
        origin, repo, demo = tmp_path / "origin.git", tmp_path / "repo", tmp_path / "demo"

        def git(*args, cwd=repo):
            return subprocess.check_output(["git", "-C", str(cwd), *args], text=True).strip()

        subprocess.check_call(["git", "init", "-q", "--bare", "-b", "master", str(origin)])
        subprocess.check_call(["git", "clone", "-q", str(origin), str(repo)], stderr=subprocess.DEVNULL)
        git("config", "user.email", "t@example.com")
        git("config", "user.name", "t")
        (repo / "a.txt").write_text("1")
        git("add", ".")
        git("commit", "-qm", "one")
        git("push", "-q", "origin", "HEAD:master")
        return repo, demo, git

    def test_update_creates_a_detached_worktree_then_follows_origin_master(self):
        with tempfile.TemporaryDirectory() as tmp:
            repo, demo, git = self._origin_fixture(Path(tmp))
            with patch.object(showcase, "ROOT", repo), patch.object(showcase, "checkout", return_value=demo), \
                    patch.object(showcase, "copy_local_files"):
                first = showcase.update()
                self.assertEqual(first, git("rev-parse", "--short", "HEAD"))
                self.assertEqual(git("rev-parse", "--abbrev-ref", "HEAD", cwd=demo), "HEAD")  # detached
                (repo / "a.txt").write_text("2")
                git("commit", "-qam", "two")
                git("push", "-q", "origin", "HEAD:master")
                second = showcase.update()
            self.assertEqual(second, git("rev-parse", "--short", "HEAD"))
            self.assertNotEqual(first, second)
            self.assertEqual((demo / "a.txt").read_text(), "2")

    def _start_build(self, repo: Path, demo: Path, running=None):
        with patch.object(showcase, "ROOT", repo), patch.object(showcase, "checkout", return_value=demo), \
                patch.object(services, "running_job", return_value=running), \
                patch.object(services, "claim_job", return_value=({"id": "j1"}, True)), \
                patch.object(showcase.threading, "Thread"):
            return showcase.start_build(repo)

    def test_build_is_refused_when_origin_master_moved_on(self):
        with tempfile.TemporaryDirectory() as tmp:
            repo, demo, git = self._origin_fixture(Path(tmp))
            with patch.object(showcase, "ROOT", repo), patch.object(showcase, "checkout", return_value=demo), \
                    patch.object(showcase, "copy_local_files"):
                showcase.update()
            other = Path(tmp) / "other"
            subprocess.check_call(["git", "clone", "-q", str(Path(tmp) / "origin.git"), str(other)],
                                  stderr=subprocess.DEVNULL)
            git("config", "user.email", "t@example.com", cwd=other)
            git("config", "user.name", "t", cwd=other)
            (other / "a.txt").write_text("3")
            git("commit", "-qam", "three", cwd=other)
            git("push", "-q", "origin", "HEAD:master", cwd=other)
            with self.assertRaises(gitops.ApiError) as raised:
                self._start_build(repo, demo)
        self.assertEqual((raised.exception.status, str(raised.exception)), (409, showcase.BEHIND_MESSAGE))

    def test_build_starts_when_the_worktree_is_current(self):
        with tempfile.TemporaryDirectory() as tmp:
            repo, demo, _ = self._origin_fixture(Path(tmp))
            with patch.object(showcase, "ROOT", repo), patch.object(showcase, "checkout", return_value=demo), \
                    patch.object(showcase, "copy_local_files"):
                showcase.update()
            self.assertEqual(self._start_build(repo, demo), {"id": "j1"})

    def test_build_without_a_worktree_skips_the_check(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(showcase, "behind_master") as behind:
            self.assertEqual(self._start_build(Path(tmp), Path(tmp) / "missing"), {"id": "j1"})
        behind.assert_not_called()

    def test_running_build_is_returned_without_a_fetch(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(showcase, "behind_master") as behind:
            self.assertEqual(self._start_build(Path(tmp), Path(tmp), running={"id": "j0"}), {"id": "j0"})
        behind.assert_not_called()

    def test_failed_fetch_answers_409(self):
        with tempfile.TemporaryDirectory() as tmp, \
                patch.object(showcase, "is_worktree", return_value=True), \
                patch.object(showcase, "behind_master", side_effect=gitops.CommandError("git fetch: no route")):
            with self.assertRaises(gitops.ApiError) as raised:
                self._start_build(Path(tmp), Path(tmp))
        self.assertEqual((raised.exception.status, str(raised.exception)), (409, "git fetch: no route"))


class AutoCheckTests(unittest.TestCase):
    """Probe checks against a stub HTTP server; the runner must pre-tick with evidence and keep the
    token out of it."""

    @classmethod
    def setUpClass(cls):
        import http.server
        seen = cls.seen = []

        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def _reply(self, status, body):
                raw = json.dumps(body).encode()
                self.send_response(status)
                self.send_header("Content-Length", str(len(raw)))
                self.end_headers()
                self.wfile.write(raw)

            def do_POST(self):
                self.rfile.read(int(self.headers.get("Content-Length", 0)))
                self._reply(200, {"accessToken": "SECRET", "refreshToken": "R"})

            def do_GET(self):
                seen.append(self.headers.get("Authorization"))
                if self.path == "/api/v1/items":
                    self._reply(200, {"items": [{"id": "abc"}]})
                elif self.path == "/api/v1/items/abc":
                    self._reply(200, {"id": "abc"})
                else:
                    self._reply(401, {"error": {"code": "UNAUTHENTICATED"}})

            do_DELETE = do_GET

        cls.server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()

    def setUp(self):
        self.autocheck = autocheck
        port = self.server.server_address[1]
        self.patches = [
            patch.object(autocheck, "backend_base", return_value=f"http://127.0.0.1:{port}"),
            patch.object(autocheck.CONFIG.__class__, "accounts_config", new_callable=PropertyMock,
                         return_value={"member": {"role": "member", "platform": "mobile",
                                                  "email": "m@x", "password": "p"}}),
        ]
        for p in self.patches:
            p.start()
        self.seen.clear()

    def tearDown(self):
        for p in self.patches:
            p.stop()

    def run_candidate(self, check):
        candidate = {"id": "pr-1", "checks": [check]}
        with tempfile.TemporaryDirectory() as d:
            data = {"candidate": "pr-1", "checks": {}, "observations": []}
            return self.autocheck.run_auto_checks(candidate, data, Path(d))["checks"][check["id"]]

    def test_anonymous_probe_passes_and_sends_no_token(self):
        entry = self.run_candidate({"id": "E1", "auto": True, "as": "none", "probe": {
            "method": "DELETE", "path": "/api/v1/photos/x", "expect_status": 401, "expect_body": "UNAUTHENTICATED"}})
        self.assertEqual(entry["result"], "pass")
        self.assertEqual(entry["auto"]["requests"][0]["status"], 401)
        self.assertEqual(self.seen, [None])

    def test_wrong_status_is_a_fail_with_the_problem_recorded(self):
        entry = self.run_candidate({"id": "E1", "auto": True, "as": "none", "probe": {
            "method": "GET", "path": "/api/v1/items", "expect_status": 401}})
        self.assertEqual(entry["result"], "fail")
        self.assertIn("status 200, expected 401", entry["auto"]["requests"][0]["problems"][0])

    def test_missing_body_text_is_a_fail(self):
        entry = self.run_candidate({"id": "E1", "auto": True, "as": "none", "probe": {
            "method": "GET", "path": "/api/v1/items", "expect_status": 200, "expect_body": ["abc", "nope"]}})
        self.assertEqual(entry["result"], "fail")
        self.assertEqual(entry["auto"]["requests"][0]["problems"], ["body lacks 'nope'"])

    def test_chain_saves_a_value_and_sends_the_account_token_without_recording_it(self):
        entry = self.run_candidate({"id": "E2", "auto": True, "as": "member", "probe": [
            {"path": "/api/v1/items", "expect_status": 200, "save": {"item": "items.0.id"}},
            {"path": "/api/v1/items/{item}", "expect_status": 200, "expect_body": "abc"}]})
        self.assertEqual(entry["result"], "pass")
        self.assertEqual(entry["auto"]["requests"][1]["path"], "/api/v1/items/abc")
        self.assertEqual(self.seen, ["Bearer SECRET", "Bearer SECRET"])
        self.assertNotIn("SECRET", json.dumps(entry))

    def test_manual_check_is_left_alone(self):
        candidate = {"id": "pr-1", "checks": [{"id": "E9", "title": "t"}]}
        with tempfile.TemporaryDirectory() as d:
            data = self.autocheck.run_auto_checks(candidate, {"checks": {}}, Path(d))
        self.assertEqual(data["checks"], {})

    def test_auto_without_probe_or_page_fails(self):
        entry = self.run_candidate({"id": "E1", "auto": True})
        self.assertEqual(entry["result"], "fail")

    def test_public_url_replaces_localhost_with_the_public_host(self):
        with patch.object(self.autocheck.remote, "host", return_value="192.168.1.9"):
            self.assertEqual(self.autocheck.public_url("http://localhost:3000/issues"), "http://192.168.1.9:3000/issues")


class SmokeRunTests(unittest.TestCase):
    """Collecting probes from completed handoffs and smoke.yaml, and the issue text of a failure."""

    HANDOFF = "---\nstory: X1\n---\n## Eyeball\n\n```yaml\n{checks}\n```\n"

    def features(self, root: Path, handoffs: dict[str, str]) -> Path:
        features = root / "specs" / "features"
        for name, checks in handoffs.items():
            path = features / "feat" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(self.HANDOFF.format(checks=checks), encoding="utf-8")
        return features

    def test_collects_probes_only_from_completed_handoffs_and_smoke_yaml(self):
        checks = ("- {id: E1, title: a, auto: true, probe: {path: /x, expect_status: 200}}\n"
                  "- {id: E2, title: b}\n"
                  "- {id: E3, title: c, auto: true, page: {expect_text: [x]}}")
        with tempfile.TemporaryDirectory() as d:
            features = self.features(Path(d), {"completed/1-done.md": checks, "2-open.md": checks})
            found, unparsed = smoke_run.collect(features, [
                {"id": "S1", "title": "s", "auto": True, "probe": {"path": "/y", "expect_status": 200}},
                {"id": "S2", "title": "manual"}])
        self.assertEqual([(e["source"], e["check"]["id"]) for e in found],
                         [("1-done", "E1"), ("smoke.yaml", "S1")])
        self.assertEqual(unparsed, [])

    def test_a_handoff_that_does_not_parse_is_reported_and_skipped(self):
        with tempfile.TemporaryDirectory() as d:
            features = self.features(Path(d), {"completed/1-bad.md": "not: [a list"})
            found, unparsed = smoke_run.collect(features, [])
        self.assertEqual(found, [])
        self.assertEqual(len(unparsed), 1)

    def test_issue_text_names_the_commit_and_the_failing_request(self):
        entry = {"source": "163-x", "check": {"id": "E1", "title": "Anonymous delete is refused"}}
        evidence = {"ok": False, "requests": [{"method": "DELETE", "path": "/p", "status": 404,
                                               "response": "nope", "problems": ["status 404, expected 401"]}]}
        body = smoke_run.issue_body(entry, evidence, "abc123", "https://run")
        self.assertEqual(smoke_run.issue_prefix(entry), "[Smoke] 163-x E1:")
        for text in ("abc123", "https://run", "DELETE /p: status 404, expected 401", "nope"):
            self.assertIn(text, body)

    def test_run_all_uses_localhost_and_fails_when_nothing_answers(self):
        entry = {"source": "s", "check": {"id": "E1", "title": "t", "auto": True, "as": "none",
                                          "probe": {"path": "/x", "expect_status": 200}}}
        with patch.object(autocheck, "backend_base", return_value="http://127.0.0.1:9"):
            results = smoke_run.run_all([entry])
        self.assertFalse(results[0]["evidence"]["ok"])


class InboxTests(unittest.TestCase):
    NOW = 1_000_000.0
    LINKS = {"web": "http://h:4000", "swagger": "http://h:8080/swagger-ui.html", "console": "http://h:3999"}

    def build(self, **overrides):
        args = {"triage_issues": [], "canvases": [], "prs": [], "blocked_issues": [], "links": self.LINKS, "now": self.NOW}
        return inbox.build(**{**args, **overrides})

    def test_oldest_first_across_every_kind(self):
        items = self.build(
            triage_issues=[{"number": 1, "title": "t", "url": "u1", "since": self.NOW - 100}],
            canvases=[{"story": "W9", "title": "c", "url": "u2", "path": "p", "since": self.NOW - 500}],
            prs=[{"number": 7, "title": "e", "url": "u3", "stage": "awaiting_eyeball", "since": self.NOW - 300},
                 {"number": 8, "title": "m", "url": "u4", "stage": "ready_to_merge", "since": self.NOW - 50}],
            blocked_issues=[{"number": 2, "title": "b", "url": "u5", "since": self.NOW - 900, "reason": "CI red twice"}])
        self.assertEqual([i["kind"] for i in items], ["blocked", "canvas", "eyeball", "story", "merge"])

    def test_pipeline_stages_that_wait_on_nobody_are_left_out(self):
        prs = [{"number": n, "title": "x", "url": "u", "stage": stage, "since": self.NOW}
               for n, stage in enumerate(("in_progress", "in_review"), 1)]
        self.assertEqual(self.build(prs=prs), [])

    def test_eyeball_item_carries_the_links_and_the_command_but_no_token(self):
        [item] = self.build(prs=[{"number": 12, "title": "e", "url": "u", "stage": "awaiting_eyeball", "since": self.NOW}])
        self.assertEqual(item["links"], self.LINKS)
        self.assertEqual(item["command"], "scripts/eyeball-up.sh 12")
        self.assertNotIn("token=", inbox.render_markdown([item]))

    def test_no_links_in_wsl_where_no_services_run(self):
        with patch.dict(os.environ, {"WSL_DISTRO_NAME": "Ubuntu"}):
            self.assertEqual(inbox.eyeball_links(3999), {})
        with patch.dict(os.environ):
            os.environ.pop("WSL_DISTRO_NAME", None)
            self.assertIn(":3000", inbox.eyeball_links(3999)["web"])
        [item] = self.build(prs=[{"number": 12, "title": "e", "url": "u", "stage": "awaiting_eyeball", "since": self.NOW}])
        body = inbox.render_markdown([{**item, "links": {}}])
        self.assertIn("scripts/eyeball-up.sh 12", body)
        self.assertNotIn("http://", body)
        self.assertNotIn("  - \n", body)

    def test_blocked_item_names_its_reason_and_falls_back_when_there_is_none(self):
        items = self.build(blocked_issues=[{"number": 2, "title": "b", "url": "u", "since": 1, "reason": "CI red twice"},
                                           {"number": 3, "title": "b", "url": "u", "since": 2}])
        self.assertEqual([i["detail"] for i in items], ["CI red twice", "no reason commented"])

    def test_an_unknown_start_time_sorts_last_instead_of_vanishing(self):
        items = self.build(triage_issues=[{"number": 1, "title": "t", "url": "u", "since": None},
                                          {"number": 2, "title": "t", "url": "u", "since": self.NOW - 60}])
        self.assertEqual([i["number"] for i in items], [2, 1])

    def test_format_age(self):
        self.assertEqual([inbox.format_age(s) for s in (59, 600, 3 * 3600 + 120, 2 * 86400 + 5 * 3600)],
                         ["0m", "10m", "3h 2m", "2d 5h"])

    def test_markdown_round_trips_the_item_keys_and_new_items_are_the_difference(self):
        first = self.build(triage_issues=[{"number": 1, "title": "t", "url": "u", "since": 1}])
        body = inbox.render_markdown(first)
        both = self.build(triage_issues=[{"number": 1, "title": "t", "url": "u", "since": 1},
                                         {"number": 2, "title": "t", "url": "u", "since": 2}])
        self.assertEqual([i["number"] for i in inbox.new_items(both, inbox.previous_keys(body))], [2])
        self.assertEqual(inbox.previous_keys("no marker here"), set())

    def test_empty_inbox_says_so(self):
        self.assertTrue(inbox.render_markdown([]).startswith(inbox.EMPTY_MESSAGE))

    def test_parse_time_accepts_github_timestamps_and_rejects_junk(self):
        self.assertEqual(inbox.parse_time("2026-01-01T00:00:00Z"), 1767225600.0)
        self.assertIsNone(inbox.parse_time("soon"))
        self.assertIsNone(inbox.parse_time(None))



class ShowcaseCommandTests(unittest.TestCase):
    """scripts/showcase.py: one command starts the showcase, one stops it."""

    def setUp(self) -> None:
        self.state = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.state, True)
        self.pid_file = self.state / "pid"
        self.enterContext(patch.object(showcase_cli, "state_dir", return_value=self.state))
        self.enterContext(patch.object(showcase_cli, "config_dir", return_value=self.state / "config"))
        self.enterContext(patch.object(showcase_cli, "POLL_SECONDS", 0))
        self.enterContext(patch.object(showcase_cli.signal, "signal"))
        self.listening = self.enterContext(patch.object(showcase_cli.ConsoleApi, "is_listening", return_value=False))
        self.compose = self.enterContext(patch.object(
            showcase_cli, "compose", return_value=SimpleNamespace(returncode=0, stderr="")))
        self.console = SimpleNamespace(wait=lambda *_: 0, pid=999999999)
        self.ended = []
        self.end_console = showcase_cli.end_console
        self.enterContext(patch.object(
            showcase_cli, "end_console", side_effect=lambda console: self.ended.append(console) or True))

    def start(self, bring_up) -> int:
        with patch.object(showcase_cli.subprocess, "Popen", return_value=self.console) as self.popen, \
                patch.object(showcase_cli, "print_links"), \
                patch.object(showcase_cli, "bring_up", side_effect=bring_up):
            return showcase_cli.start(update=False, phones=False, port=3999)

    def assert_all_stopped(self) -> None:
        self.assertEqual(self.ended, [self.console])
        self.compose.assert_called_once_with("stop", *showcase_cli.CONTAINERS)
        self.assertFalse(self.pid_file.exists())

    def test_a_failed_step_leaves_nothing_running(self) -> None:
        self.assertEqual(self.start(showcase_cli.StepFailed("build: no")), 1)
        self.assertIn("--local", self.popen.call_args.args[0])
        self.assert_all_stopped()

    def test_ctrl_c_and_stop_end_everything_but_the_photo_store(self) -> None:
        self.assertEqual(self.start(KeyboardInterrupt()), 0)
        self.assert_all_stopped()

    def test_a_build_that_still_runs_ends_with_the_console(self) -> None:
        script = "import subprocess, sys; print(subprocess.Popen(['sleep', '60']).pid, flush=True); sys.stdin.read()"
        console = subprocess.Popen([sys.executable, "-c", script], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                   text=True, start_new_session=True)
        self.addCleanup(console.stdin.close)
        self.addCleanup(console.stdout.close)
        console.stdout.readline()
        self.end_console(console)
        self.assertEqual(console.stdout.read(), "")  # ends only when the sleep has closed its copy too

    def test_only_the_owner_may_read_the_log_with_the_token(self) -> None:
        self.start(KeyboardInterrupt())
        self.assertEqual((self.state / "console.log").stat().st_mode & 0o777, 0o600)

    def test_a_second_start_changes_nothing(self) -> None:
        def bring_up(*_):
            self.assertEqual(showcase_cli.start(update=False, phones=False, port=3999), 1)
            self.assertEqual(self.ended, [])
            self.compose.assert_not_called()
            self.assertTrue(self.pid_file.exists())
            raise KeyboardInterrupt

        self.assertEqual(self.start(bring_up), 0)
        self.popen.assert_called_once()
        self.assert_all_stopped()

    def test_a_console_that_runs_already_is_left_alone(self) -> None:
        self.listening.return_value = True
        with patch.object(showcase_cli.subprocess, "Popen") as popen:
            self.assertEqual(showcase_cli.start(update=False, phones=False, port=3999), 1)
        popen.assert_not_called()
        self.compose.assert_not_called()

    def test_a_pid_of_another_program_does_not_count(self) -> None:
        self.assertIsNone(showcase_cli.running_pid(self.pid_file, b"showcase.py"))
        for text in ("", "x", str(os.getpid()), "999999999"):
            with self.subTest(text=text):
                self.pid_file.write_text(text, encoding="utf-8")
                self.assertIsNone(showcase_cli.running_pid(self.pid_file, b"showcase.py"))

    def test_an_update_always_builds_and_a_start_builds_what_is_not_built(self) -> None:
        everything = ["update", "build", "start"]
        for update, exists, built_sha, calls in ((True, True, "aaa", everything), (False, True, "aaa", ["start"]),
                                                 (False, True, "old", everything), (False, False, "aaa", everything)):
            made = []
            showcase_now = SimpleNamespace(exists=exists, sha="aaa", built_sha=built_sha)
            api = SimpleNamespace(state=lambda: SimpleNamespace(showcase=showcase_now),
                                  showcase_update=lambda: made.append("update"),
                                  showcase_start=lambda: made.append("start"))
            with self.subTest(update=update, exists=exists, built=built_sha), patch.object(showcase_cli, "is_up", return_value=True), \
                    patch.object(showcase_cli, "build", side_effect=lambda *_: made.append("build")):
                showcase_cli.bring_up(api, None, update, phones=False)
                self.assertEqual(made, calls)

    def test_stop_without_a_start_or_a_console_stops_the_containers_only(self) -> None:
        with patch.object(showcase_cli.os, "kill") as kill:
            self.assertEqual(showcase_cli.stop(3999), 0)
        kill.assert_not_called()
        self.compose.assert_called_once_with("stop", *showcase_cli.CONTAINERS)

    def test_stop_ends_a_showcase_that_the_tui_started(self) -> None:
        self.listening.return_value = True
        with patch.object(showcase_cli.ConsoleApi, "showcase_stop", return_value="demo-backend stopped") as stop:
            self.assertEqual(showcase_cli.stop(3999), 0)
        stop.assert_called_once_with()
        self.compose.assert_called_once()

    def test_stop_ends_the_console_of_a_start_that_was_killed(self) -> None:
        console = subprocess.Popen([sys.executable, "-c", "import time; time.sleep(60)", "scripts.console"],
                                   start_new_session=True)
        threading.Thread(target=console.wait, daemon=True).start()  # as init does for an orphan
        (self.state / "console-pid").write_text(str(console.pid), encoding="utf-8")
        self.assertEqual(showcase_cli.stop(3999), 0)
        self.assertIsNotNone(console.wait(5))
        self.compose.assert_called_once()

    def test_start_and_stop_say_so_when_the_containers_still_run(self) -> None:
        self.compose.return_value = SimpleNamespace(returncode=1, stderr="no docker")
        self.assertEqual(showcase_cli.stop(3999), 1)
        self.assertEqual(self.start(KeyboardInterrupt()), 1)

    def test_stop_closes_the_tunnel_whatever_went_wrong_before(self) -> None:
        self.listening.return_value = True
        for error, raised in ((showcase_cli.ConsoleError("a reset runs"), None),
                              (showcase_cli.StepFailed("stop: not done"), None), (KeyboardInterrupt(), KeyboardInterrupt)):
            self.compose.reset_mock()
            with self.subTest(error=error), patch.object(showcase_cli.ConsoleApi, "showcase_stop", side_effect=error):
                if raised:
                    self.assertRaises(raised, showcase_cli.stop, 3999)
                else:
                    self.assertEqual(showcase_cli.stop(3999), 1)
                self.compose.assert_called_once()

    def test_stop_checks_the_containers_after_a_live_start_too(self) -> None:
        self.compose.return_value = SimpleNamespace(returncode=1, stderr="no docker")
        with patch.object(showcase_cli, "running_pid", side_effect=[4242, None, None]), \
                patch.object(showcase_cli.os, "kill") as kill:
            self.assertEqual(showcase_cli.stop(3999), 1)
        kill.assert_called_once_with(4242, showcase_cli.signal.SIGTERM)

    def test_a_console_that_hangs_is_killed_and_reported(self) -> None:
        console = subprocess.Popen([sys.executable, "-c", "import signal, time; signal.signal(signal.SIGTERM, "
                                    "signal.SIG_IGN); print(flush=True); time.sleep(60)"],
                                   stdout=subprocess.PIPE, start_new_session=True)
        self.addCleanup(console.stdout.close)
        console.stdout.readline()
        with patch.object(showcase_cli, "STOP_WAIT_SECONDS", 0.2):
            self.assertFalse(self.end_console(console))
        self.assertIsNotNone(console.wait(5))

    def test_phones_need_a_token_first(self) -> None:
        with self.assertRaisesRegex(showcase_cli.StepFailed, "no tunnel yet"):
            showcase_cli.open_tunnel()
        self.compose.assert_not_called()

    def test_phones_get_the_relay_on_linux_only(self) -> None:
        folder = Path(self.enterContext(tempfile.TemporaryDirectory()))
        (folder / "tunnel-token").touch()
        self.compose.return_value = SimpleNamespace(returncode=0)
        for wsl, services_up in ((False, ["tunnel", "tunnel-relay"]), (True, ["tunnel"])):
            with self.subTest(wsl=wsl), patch.object(showcase_cli, "on_wsl", return_value=wsl), \
                    patch.object(showcase_cli, "config_dir", return_value=folder):
                self.compose.reset_mock()
                showcase_cli.open_tunnel()
                self.compose.assert_called_once_with("up", "-d", *services_up)
        self.assertIn("tunnel-relay", showcase_cli.CONTAINERS)

    def test_a_service_that_ends_fails_the_start_with_its_log(self) -> None:
        service = lambda name, up, code: SimpleNamespace(name=name, up=up, exit_code=code)  # noqa: E731
        api = SimpleNamespace(log=lambda _: "first\nport in use",
                              state=lambda: SimpleNamespace(services=[service("demo-backend", False, 1),
                                                                      service("demo-web", True, None)]))
        with self.assertRaisesRegex(showcase_cli.StepFailed, "(?s)demo-backend ended.*port in use"):
            showcase_cli.is_up(api)


if __name__ == "__main__":
    unittest.main(verbosity=2)
