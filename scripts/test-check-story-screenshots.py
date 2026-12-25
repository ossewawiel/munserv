#!/usr/bin/env python3
"""Unit tests for scripts/check-story-screenshots.py.

Usage: python3 scripts/test-check-story-screenshots.py
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def _load_module():
    spec = importlib.util.spec_from_file_location("check_story_screenshots", ROOT / "scripts" / "check-story-screenshots.py")
    module = importlib.util.module_from_spec(spec)
    sys.modules["check_story_screenshots"] = module
    spec.loader.exec_module(module)
    return module


css = _load_module()

SPEC = """\
const SKIPPED_STORY_IDS: Record<string, string> = {{
{entries}
}};
"""

# The shape of #97's PodIdentitySection stories: IdentitySaving was skipped,
# LogoUploading was added with the same never-answering handler.
STORIES = textwrap.dedent(
    """\
    const meta = {
      title: 'Features/PodSettings/PodIdentitySection',
      component: PodIdentitySection,
    } satisfies Meta<typeof PodIdentitySection>;

    export default meta;

    export const Main: Story = {
      decorators: [withQueryData(podWithLogo)],
    };

    export const IdentitySaving: Story = {
      beforeEach: () => {
        worker.use(http.patch('*/pod/settings', () => new Promise(() => {})));
      },
    };

    export const LogoUpload: Story = {
      beforeEach: () => {
        worker.use(http.post('*/pod/logo', () => HttpResponse.json({ logoUrl: '/a.png' })));
      },
    };

    export const LogoUploading: Story = {
      beforeEach: () => {
        worker.use(http.post('*/pod/logo', () => new Promise(() => {})));
      },
    };
    """
)
SAVING = "features-podsettings-podidentitysection--identity-saving"
UPLOADING = "features-podsettings-podidentitysection--logo-uploading"


class CheckStoryScreenshotsTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.web = Path(self.tmp.name) / "web"
        (self.web / "e2e" / "visual").mkdir(parents=True)
        (self.web / "src" / "features").mkdir(parents=True)

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def write_spec(self, *skipped: str) -> None:
        entries = "\n".join(f"  '{sid}':\n    'Holds a request open.'," for sid in skipped)
        (self.web / "e2e" / "visual" / "stories.spec.ts").write_text(SPEC.format(entries=entries), encoding="utf-8")

    def write_story(self, text: str, name: str = "PodIdentitySection.stories.tsx") -> None:
        (self.web / "src" / "features" / name).write_text(text, encoding="utf-8")

    def run_check(self) -> tuple[int, str]:
        err = io.StringIO()
        with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(err):
            code = css.main(["--web", str(self.web)])
        return code, err.getvalue()

    def test_story_ids_follow_storybook(self) -> None:
        self.assertEqual(css.story_id("Features/PodSettings/PodIdentitySection", "IdentityNoLogo"),
                         "features-podsettings-podidentitysection--identity-no-logo")
        self.assertEqual(css.story_id("Molecules/IssueStateBadge", "Closed"), "molecules-issuestatebadge--closed")
        self.assertEqual(css.story_id("Atoms/Button", "Step2Done"), "atoms-button--step-2-done")
        self.assertEqual(css.story_id("Pages/Login", "HTMLForm"), "pages-login--html-form")

    def test_an_unskipped_never_answering_story_is_refused(self) -> None:
        self.write_spec(SAVING)
        self.write_story(STORIES)
        code, err = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn(UPLOADING, err)
        self.assertNotIn(SAVING, err)
        self.assertIn("SKIPPED_STORY_IDS", err)

    def test_every_never_answering_story_skipped_passes(self) -> None:
        self.write_spec(SAVING, UPLOADING)
        self.write_story(STORIES)
        self.assertEqual(self.run_check()[0], 0)

    def test_delay_infinite_counts_as_never_answering(self) -> None:
        self.write_spec()
        self.write_story(textwrap.dedent(
            """\
            const meta = { title: 'Pages/Issues' };
            export const Loading: Story = {
              parameters: { msw: { handlers: [http.get('*/issues', async () => { await delay("infinite"); })] } },
            };
            """
        ), name="IssuesPage.stories.tsx")
        code, err = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("pages-issues--loading", err)

    def test_a_typed_never_resolving_promise_counts(self) -> None:
        self.write_spec()
        self.write_story("const meta = { title: 'A/B' };\nexport const Waiting = { x: () => new Promise<never>(() => undefined) };\n")
        code, err = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("a-b--waiting", err)

    def test_stories_that_answer_pass(self) -> None:
        self.write_spec()
        self.write_story("const meta = { title: 'A/B' };\nexport const Main = { x: () => new Promise((resolve) => resolve(1)) };\n")
        self.assertEqual(self.run_check()[0], 0)

    def test_a_missing_spec_cannot_be_judged(self) -> None:
        self.write_story(STORIES)
        code, err = self.run_check()
        self.assertEqual(code, 2)
        self.assertIn("does not exist", err)

    def test_a_spec_without_the_skip_list_cannot_be_judged(self) -> None:
        (self.web / "e2e" / "visual" / "stories.spec.ts").write_text("const THEMES = ['light'];\n", encoding="utf-8")
        self.write_story(STORIES)
        code, err = self.run_check()
        self.assertEqual(code, 2)
        self.assertIn("no SKIPPED_STORY_IDS", err)

    def test_no_story_files_cannot_be_judged(self) -> None:
        self.write_spec()
        code, err = self.run_check()
        self.assertEqual(code, 2)
        self.assertIn("no *.stories.tsx", err)

    def test_a_never_answering_story_without_a_title_cannot_be_judged(self) -> None:
        self.write_spec()
        self.write_story("const meta = { component: X };\nexport const Waiting = { x: () => new Promise(() => {}) };\n")
        code, err = self.run_check()
        self.assertEqual(code, 2)
        self.assertIn("no title", err)

    def test_a_never_answering_helper_outside_any_story_cannot_be_judged(self) -> None:
        self.write_spec()
        self.write_story("const hang = () => new Promise(() => {});\nconst meta = { title: 'A/B' };\n")
        code, err = self.run_check()
        self.assertEqual(code, 2)
        self.assertIn("outside any exported story", err)

    def test_the_real_web_folder_passes(self) -> None:
        err = io.StringIO()
        with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(err):
            code = css.main(["--web", str(ROOT / "web")])
        self.assertEqual(code, 0, err.getvalue())


if __name__ == "__main__":
    unittest.main()
