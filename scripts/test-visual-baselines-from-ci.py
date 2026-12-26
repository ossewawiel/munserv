#!/usr/bin/env python3
"""Unit tests for scripts/visual-baselines-from-ci.py.

Usage: python3 scripts/test-visual-baselines-from-ci.py
"""
from __future__ import annotations

import base64
import contextlib
import importlib.util
import io
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def _load_module():
    spec = importlib.util.spec_from_file_location("visual_baselines", ROOT / "scripts" / "visual-baselines-from-ci.py")
    module = importlib.util.module_from_spec(spec)
    sys.modules["visual_baselines"] = module
    spec.loader.exec_module(module)
    return module


vb = _load_module()


def screenshot_failure(story: str, theme: str, actual: str, retry_actual: str | None = None, name: str | None = None) -> dict:
    image = name or f"{story}--{theme}"

    def attempt(path: str) -> dict:
        return {
            "status": "failed",
            "attachments": [
                {"name": f"{image}-expected.png", "path": "data/expected.png"},
                {"name": f"{image}-actual.png", "path": path},
                {"name": f"{image}-diff.png", "path": "data/diff.png"},
            ],
            "errors": [{"message": "Error: expect(page).toHaveScreenshot(expected) failed"}],
        }

    return {"title": f"{story} [{theme}]", "results": [attempt(actual), attempt(retry_actual or actual)]}


def timeout_failure(story: str, theme: str) -> dict:
    attempt = {
        "status": "timedOut",
        "attachments": [{"name": "error-context", "path": "data/ctx.md"}],
        "errors": [
            {"message": "\x1b[31mTest timeout of 30000ms exceeded.\x1b[39m"},
            {"message": "Error: page.waitForLoadState: Test timeout of 30000ms exceeded.\n\n  67 | await page.goto"},
        ],
    }
    return {"title": f"{story} [{theme}]", "results": [attempt, attempt]}


def passed(story: str, theme: str) -> dict:
    return {"title": f"{story} [{theme}]", "results": [{"status": "passed", "attachments": []}]}


class Report:
    """A Playwright HTML report folder: index.html with the embedded zip, and data/."""

    def __init__(self, root: Path, tests: list[dict], images: dict[str, bytes], embed: bool = True) -> None:
        self.dir = root / "report"
        (self.dir / "data").mkdir(parents=True)
        for path, content in images.items():
            (self.dir / path).write_bytes(content)
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w") as archive:
            archive.writestr("report.json", json.dumps({"files": []}))
            archive.writestr("abc123.json", json.dumps({"fileId": "abc123", "tests": tests}))
        payload = base64.b64encode(buffer.getvalue()).decode()
        script = f'window.playwrightReportBase64 = "data:application/zip;base64,{payload}";' if embed else ""
        (self.dir / "index.html").write_text(f"<html><script>{script}</script></html>", encoding="utf-8")


def run(argv: list[str]) -> tuple[int, str, str]:
    out, err = io.StringIO(), io.StringIO()
    with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
        code = vb.main(argv)
    return code, out.getvalue(), err.getvalue()


class VisualBaselinesTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.baselines = self.root / "baselines"

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def args(self, report: Report, *extra: str) -> list[str]:
        return ["--report", str(report.dir), "--baselines", str(self.baselines), *extra]

    def test_each_image_lands_under_its_own_story_and_theme(self) -> None:
        # The #352 pair: two stories whose images differ by a few hundred pixels.
        report = Report(
            self.root,
            [
                screenshot_failure("molecules-issuestatebadge--closed", "light", "data/closed.png"),
                screenshot_failure("molecules-issuestatebadge--reopened", "light", "data/reopened.png"),
                passed("molecules-issuestatebadge--closed", "dark"),
            ],
            {"data/closed.png": b"closed", "data/reopened.png": b"reopened"},
        )
        code, out, _ = run(self.args(report, "--apply"))
        self.assertEqual(code, 0)
        self.assertEqual((self.baselines / "molecules-issuestatebadge--closed--light.png").read_bytes(), b"closed")
        self.assertEqual((self.baselines / "molecules-issuestatebadge--reopened--light.png").read_bytes(), b"reopened")
        self.assertFalse((self.baselines / "molecules-issuestatebadge--closed--dark.png").exists())
        self.assertIn("new    molecules-issuestatebadge--closed--light.png", out)

    def test_without_apply_it_lists_and_copies_nothing(self) -> None:
        report = Report(self.root, [screenshot_failure("atoms-button--main", "dark", "data/a.png")], {"data/a.png": b"a"})
        code, out, _ = run(self.args(report))
        self.assertEqual(code, 0)
        self.assertIn("atoms-button--main--dark.png", out)
        self.assertIn("--apply", out)
        self.assertFalse(self.baselines.exists())

    def test_an_existing_baseline_is_marked_update(self) -> None:
        self.baselines.mkdir()
        (self.baselines / "atoms-button--main--dark.png").write_bytes(b"old")
        report = Report(self.root, [screenshot_failure("atoms-button--main", "dark", "data/a.png")], {"data/a.png": b"new"})
        code, out, _ = run(self.args(report, "--apply"))
        self.assertEqual(code, 0)
        self.assertIn("update atoms-button--main--dark.png", out)
        self.assertEqual((self.baselines / "atoms-button--main--dark.png").read_bytes(), b"new")

    def test_an_image_named_for_another_story_is_refused_and_nothing_is_copied(self) -> None:
        report = Report(
            self.root,
            [
                screenshot_failure("atoms-button--main", "light", "data/a.png"),
                screenshot_failure("atoms-chip--main", "light", "data/b.png", name="atoms-button--main--light"),
            ],
            {"data/a.png": b"a", "data/b.png": b"b"},
        )
        code, _, err = run(self.args(report, "--apply"))
        self.assertEqual(code, 1)
        self.assertIn("does not match atoms-chip--main--light", err)
        self.assertFalse(self.baselines.exists())

    def test_a_long_name_matches_the_form_playwright_shortens_it_to(self) -> None:
        # Both names come from CI run 51788242193.
        long = "features-podsettings-podidentitysection--identity-no-logo"
        self.assertEqual("features-podsettings-podid-10ad0-identity-no-logo--light", vb.report_name(f"{long}--light"))
        self.assertEqual("features-podsettings-podid-cb2d9--identity-no-logo--dark", vb.report_name(f"{long}--dark"))
        self.assertEqual("atoms-chip--main--light", vb.report_name("atoms-chip--main--light"))

    def test_a_networkidle_timeout_is_refused_with_the_skip_list_hint(self) -> None:
        report = Report(
            self.root,
            [
                timeout_failure("features-podsettings-podidentitysection--logo-uploading", "light"),
                screenshot_failure("atoms-button--main", "light", "data/a.png"),
            ],
            {"data/a.png": b"a"},
        )
        code, _, err = run(self.args(report, "--apply"))
        self.assertEqual(code, 1)
        self.assertIn("logo-uploading [light]: failed before the screenshot", err)
        self.assertIn("page.waitForLoadState", err)
        self.assertIn("SKIPPED_STORY_IDS", err)
        self.assertFalse(self.baselines.exists())

    def test_attempts_that_differ_take_the_retry_and_warn(self) -> None:
        report = Report(
            self.root,
            [screenshot_failure("pages-podsettings-podsettingspage--main", "dark", "data/first.png", "data/retry.png")],
            {"data/first.png": b"first", "data/retry.png": b"retry"},
        )
        code, _, err = run(self.args(report, "--apply"))
        self.assertEqual(code, 0)
        self.assertIn("warning: pages-podsettings-podsettingspage--main [dark]", err)
        self.assertEqual((self.baselines / "pages-podsettings-podsettingspage--main--dark.png").read_bytes(), b"retry")

    def test_a_missing_image_file_is_refused(self) -> None:
        report = Report(self.root, [screenshot_failure("atoms-button--main", "dark", "data/gone.png")], {})
        code, _, err = run(self.args(report, "--apply"))
        self.assertEqual(code, 1)
        self.assertIn("missing from the report", err)

    def test_a_report_with_no_embedded_index_is_refused(self) -> None:
        report = Report(self.root, [], {}, embed=False)
        code, _, err = run(self.args(report))
        self.assertEqual(code, 1)
        self.assertIn("no embedded report index", err)

    def test_a_folder_with_no_index_html_is_refused(self) -> None:
        code, _, err = run(["--report", str(self.root / "nothing"), "--baselines", str(self.baselines)])
        self.assertEqual(code, 1)
        self.assertIn("does not exist", err)

    def test_a_report_with_only_passes_copies_nothing(self) -> None:
        report = Report(self.root, [passed("atoms-button--main", "light")], {})
        code, out, _ = run(self.args(report, "--apply"))
        self.assertEqual(code, 0)
        self.assertIn("nothing to copy", out)
        self.assertFalse(self.baselines.exists())

    def test_a_title_that_is_not_a_story_screenshot_is_refused(self) -> None:
        test = screenshot_failure("atoms-button--main", "light", "data/a.png")
        test["title"] = "something else"
        report = Report(self.root, [test], {"data/a.png": b"a"})
        code, _, err = run(self.args(report, "--apply"))
        self.assertEqual(code, 1)
        self.assertIn("not a story screenshot title", err)


if __name__ == "__main__":
    unittest.main()
