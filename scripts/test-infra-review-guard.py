#!/usr/bin/env python3
"""Tests for .github/workflows/infra-review-guard.yml: run its step against a stub `gh`.

The workflow must stay inline, because it may not check out anything from the PR. This test reads
the script out of the YAML, so it tests the same text that GitHub runs.

Usage: python3 scripts/test-infra-review-guard.py
"""
from __future__ import annotations

import json
import os
import stat
import subprocess
import tempfile
import unittest
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parent.parent
WORKFLOW = yaml.safe_load((ROOT / ".github" / "workflows" / "infra-review-guard.yml").read_text())
JOB = WORKFLOW["jobs"]["guard"]
SCRIPT = JOB["steps"][0]["run"]
LABEL = JOB["env"]["LABEL"]
MAX_REFUSALS = JOB["env"]["MAX_REFUSALS"]
SHA = "a" * 40
OLD_SHA = "b" * 40
WATCHER = ("scripts/watch-ci.sh", "")

STUB_GH = """#!/usr/bin/env bash
# Stub gh: answers from the fixture files in $STUB_DIR and logs every call.
printf '%s\\n' "$*" >> "$STUB_DIR/calls"
case "$*" in
  *"-X DELETE"*) exit 0 ;;
  *"/pulls/7/files"*) [ -f "$STUB_DIR/files_fail" ] && exit 1; cat "$STUB_DIR/files" ;;
  *"/pulls/7/reviews"*) jq -r "${@: -1}" "$STUB_DIR/reviews" ;;
  *"/pulls/7 "*) cat "$STUB_DIR/total" ;;
  *"/compare/master..."*) f="$STUB_DIR/compare-${2##*...}"; [ -f "$f" ] || exit 1; jq -r "${@: -1}" "$f" ;;
  *"/issues/7/labels"*) cat "$STUB_DIR/labels" ;;
  *) echo "unexpected gh call: $*" >&2; exit 9 ;;
esac
"""


def approve(sha: str = SHA) -> str:
    return f"Findings go here.\nReviewer verdict: APPROVE {sha}\n"


def changes(sha: str = SHA) -> str:
    return f"Reviewer verdict: REQUEST CHANGES {sha}\n"


def stranger(body: str) -> dict:
    """On a public repo, any GitHub account can post a comment review."""
    return {"body": body, "author_association": "NONE"}


def review_json(review: str | dict) -> dict:
    return review if isinstance(review, dict) else {"body": review, "author_association": "OWNER"}


def run_guard(files: list[tuple[str, str]], reviews: tuple[str | dict, ...] = (), labels: tuple[str, ...] = (),
              action: str = "opened", total: int | None = None, files_fail: bool = False,
              compare: dict[str, list[dict]] | None = None) -> tuple[int, str, str]:
    with tempfile.TemporaryDirectory() as tmp:
        d = Path(tmp)
        (d / "files").write_text("".join(f"{a}\t{b}\n" for a, b in files))
        (d / "total").write_text(f"{len(files) if total is None else total}\n")
        (d / "labels").write_text("".join(f"{x}\n" for x in labels))
        (d / "reviews").write_text(json.dumps([review_json(r) for r in reviews]))
        (d / "calls").write_text("")
        for sha, changed in (compare or {}).items():
            (d / f"compare-{sha}").write_text(json.dumps({"files": changed}))
        if files_fail:
            (d / "files_fail").write_text("")
        gh = d / "gh"
        gh.write_text(STUB_GH)
        gh.chmod(gh.stat().st_mode | stat.S_IEXEC)
        env = {
            **os.environ,
            "PATH": f"{d}{os.pathsep}{os.environ['PATH']}",
            "STUB_DIR": str(d),
            "GITHUB_REPOSITORY": "o/r",
            "PR": "7",
            "EVENT_ACTION": action,
            "HEAD_SHA": SHA,
            "LABEL": LABEL,
            "MAX_REFUSALS": str(MAX_REFUSALS),
        }
        r = subprocess.run(["bash", "-c", SCRIPT], capture_output=True, text=True, env=env, cwd=d)
        return r.returncode, r.stdout + r.stderr, (d / "calls").read_text()


class Paths(unittest.TestCase):
    def test_a_pr_without_guarded_edits_passes(self):
        code, out, _ = run_guard([("backend/CLAUDE.md", ""), ("scripts/console/x.py", ""), ("specs/a.md", "")])
        self.assertEqual(code, 0, out)

    def test_a_pr_with_no_files_passes(self):
        code, out, _ = run_guard([])
        self.assertEqual(code, 0, out)

    def test_each_listed_path_is_held(self):
        for path in ("scripts/watch-ci.sh", "scripts/factory-tick.sh", ".claude/hooks/guard-git.sh",
                     ".claude/hooks/tests/guard-git-cases.txt", ".github/workflows/ci.yml",
                     "backend/src/main/kotlin/com/munserv/A.kt", "backend/src/main/resources/db/migration/V9__a.sql",
                     "web/src/App.tsx", "mobile/lib/main.dart", "backend/src/test/kotlin/ATest.kt",
                     "mobile/test/a_test.dart", "mobile/android/build.gradle.kts", "web/package.json", "specs/requirements/exits.yaml",
                     "scripts/check-exits.py", "scripts/test-showcase-data.py"):
            with self.subTest(path):
                code, out, _ = run_guard([(path, "")])
                self.assertEqual(code, 1, out)
                self.assertIn("Dispatch the reviewer agent", out)

    def test_a_rename_out_of_the_list_is_held(self):
        code, out, _ = run_guard([("scripts/old.sh", "scripts/watch-ci.sh")])
        self.assertEqual(code, 1, out)

    def test_names_that_only_look_alike_pass(self):
        code, out, _ = run_guard([("scripts/test-watch-ci.py", ""), ("docs/.github/workflows/x.yml", ""),
                                  ("scripts/watch-ci.sh.bak", ""), ("docs/scripts/watch-ci.sh", ""),
                                  ("docs/web/src/a.md", ""), ("specs/requirements/exits-yaml", "")])
        self.assertEqual(code, 0, out)

    def test_a_truncated_file_list_fails_closed(self):
        code, out, _ = run_guard([("docs/a.md", "")], total=3500)
        self.assertEqual(code, 1, out)

    def test_an_api_failure_fails_closed(self):
        code, out, _ = run_guard([("docs/a.md", "")], files_fail=True)
        self.assertNotEqual(code, 0, out)


class Verdicts(unittest.TestCase):
    def test_an_approve_on_the_head_commit_releases(self):
        code, out, _ = run_guard([WATCHER], reviews=(approve(),), labels=(LABEL,), action="labeled")
        self.assertEqual(code, 0, out)

    def test_the_verdict_releases_on_any_event(self):
        code, out, _ = run_guard([WATCHER], reviews=(approve(),), action="reopened")
        self.assertEqual(code, 0, out)

    def test_the_label_alone_releases_nothing(self):
        code, out, _ = run_guard([WATCHER], labels=(LABEL,), action="labeled")
        self.assertEqual(code, 1, out)

    def test_an_approve_on_an_older_commit_does_not_release(self):
        code, out, _ = run_guard([WATCHER], reviews=(approve(OLD_SHA),), labels=(LABEL,), action="labeled")
        self.assertEqual(code, 1, out)

    def test_request_changes_does_not_release(self):
        code, out, _ = run_guard([WATCHER], reviews=(changes(),))
        self.assertEqual(code, 1, out)

    def test_a_later_request_changes_withdraws_an_approve(self):
        code, out, _ = run_guard([WATCHER], reviews=(approve(), changes()))
        self.assertEqual(code, 1, out)

    def test_a_later_approve_replaces_request_changes(self):
        code, out, _ = run_guard([WATCHER], reviews=(changes(), approve()))
        self.assertEqual(code, 0, out)

    def test_the_verdict_must_be_alone_on_its_line(self):
        code, out, _ = run_guard([WATCHER], reviews=(f"Not a {approve().strip()} yet\n",))
        self.assertEqual(code, 1, out)

    def test_a_sha_with_more_text_does_not_release(self):
        code, out, _ = run_guard([WATCHER], reviews=(f"Reviewer verdict: APPROVE {SHA}0\n",))
        self.assertEqual(code, 1, out)

    def test_a_stranger_cannot_release_a_pr(self):
        for association in ("NONE", "CONTRIBUTOR", "FIRST_TIME_CONTRIBUTOR", "MEMBER", "COLLABORATOR"):
            with self.subTest(association):
                review = {"body": approve(), "author_association": association}
                code, out, _ = run_guard([WATCHER], reviews=(review,), action="reopened")
                self.assertEqual(code, 1, out)

    def test_a_stranger_cannot_withdraw_an_approve(self):
        code, out, _ = run_guard([WATCHER], reviews=(approve(), stranger(changes())))
        self.assertEqual(code, 0, out)

    def test_a_review_with_no_body_changes_nothing(self):
        code, out, _ = run_guard([WATCHER], reviews=(approve(), {"body": None, "author_association": "OWNER"}))
        self.assertEqual(code, 0, out)

    def test_windows_line_ends_still_match(self):
        # GitHub can store a review body with CRLF line ends.
        code, out, _ = run_guard([WATCHER], reviews=(f"Done.\r\nReviewer verdict: APPROVE {SHA}\r\n",))
        self.assertEqual(code, 0, out)


def changed(patch: str | None = "@@ -1,2 +1,2 @@ fun a\n-old\n+new", name: str = "web/src/App.tsx", **more) -> dict:
    return {"filename": name, "status": "modified", "sha": "c1", **({"patch": patch} if patch else {}), **more}


class SameChange(unittest.TestCase):
    """An APPROVE on an older commit stands only while the PR's change against master is the same."""

    def guard(self, before: list[dict], now: list[dict], **more) -> tuple[int, str]:
        code, out, _ = run_guard([("web/src/App.tsx", "")], reviews=more.pop("reviews", (approve(OLD_SHA),)),
                                 action="synchronize", compare={OLD_SHA: before, SHA: now}, **more)
        return code, out

    def test_catching_up_with_master_keeps_the_approve(self):
        code, out = self.guard([changed()], [changed("@@ -1,2 +1,2 @@ fun renamed\n-old\n+new", sha="c2")])
        self.assertEqual(code, 0, out)

    def test_the_same_lines_in_another_place_need_a_new_verdict(self):
        code, out = self.guard([changed()], [changed("@@ -41,2 +41,2 @@ fun a\n-old\n+new")])
        self.assertEqual(code, 1, out)

    def test_another_line_needs_a_new_verdict(self):
        code, out = self.guard([changed()], [changed("@@ -1,2 +1,2 @@ fun a\n-old\n+worse")])
        self.assertEqual(code, 1, out)

    def test_one_more_file_needs_a_new_verdict(self):
        code, out = self.guard([changed()], [changed(), changed(name="web/src/B.tsx")])
        self.assertEqual(code, 1, out)

    def test_an_image_with_other_content_needs_a_new_verdict(self):
        code, out = self.guard([changed(None)], [changed(None, sha="c2")])
        self.assertEqual(code, 1, out)

    def test_request_changes_on_the_same_change_still_holds(self):
        code, out = self.guard([changed()], [changed()], reviews=(approve(OLD_SHA), changes(OLD_SHA)))
        self.assertEqual(code, 1, out)

    def test_a_list_the_api_cut_off_proves_nothing(self):
        many = [changed(name=f"web/src/{i}.tsx") for i in range(300)]
        code, out = self.guard(many, many)
        self.assertEqual(code, 1, out)

    def test_an_empty_or_missing_answer_proves_nothing(self):
        self.assertEqual(self.guard([], [])[0], 1)
        code, out, _ = run_guard([WATCHER], reviews=(approve(OLD_SHA),))
        self.assertEqual(code, 1, out)
        self.assertIn("no reviewer APPROVE", out)


class ThreeRounds(unittest.TestCase):
    def test_a_third_request_changes_stops_the_pr_for_good(self):
        rounds = tuple(changes(c * 40) for c in "123")
        code, out, _ = run_guard([WATCHER], reviews=(*rounds, approve()))
        self.assertEqual(code, 1, out)
        self.assertIn("Stopped", out)

    def test_two_rounds_and_an_approve_release(self):
        code, out, _ = run_guard([WATCHER], reviews=(changes("1" * 40), changes("2" * 40), approve()))
        self.assertEqual(code, 0, out)

    def test_the_same_verdict_posted_twice_counts_once(self):
        code, out, _ = run_guard([WATCHER], reviews=(changes(OLD_SHA),) * 3 + (approve(),))
        self.assertEqual(code, 0, out)


class PushAfterReview(unittest.TestCase):
    def test_a_push_removes_the_label_so_the_next_review_can_add_it(self):
        code, out, calls = run_guard([WATCHER], reviews=(approve(OLD_SHA),), labels=(LABEL,), action="synchronize")
        self.assertEqual(code, 1, out)
        self.assertIn(f"-X DELETE repos/o/r/issues/7/labels/{LABEL}", calls)

    def test_a_push_with_no_label_deletes_nothing(self):
        code, out, calls = run_guard([WATCHER], action="synchronize")
        self.assertEqual(code, 1, out)
        self.assertNotIn("DELETE", calls)

    def test_a_push_that_drops_the_guarded_edit_passes(self):
        code, out, _ = run_guard([("docs/a.md", "")], labels=(LABEL,), action="synchronize")
        self.assertEqual(code, 0, out)


class WorkflowShape(unittest.TestCase):
    """The rules that keep the guard honest; each one has a way to fail silently."""

    def test_runs_from_masters_copy_on_every_pr_change(self):
        # PyYAML reads the bare key `on` as the boolean True.
        trigger = WORKFLOW[True]
        self.assertEqual(list(trigger), ["pull_request_target"])
        self.assertEqual(trigger["pull_request_target"]["branches"], ["master"])
        self.assertEqual(set(trigger["pull_request_target"]["types"]),
                         {"opened", "synchronize", "reopened", "labeled", "unlabeled"})

    def test_no_path_filter(self):
        target = WORKFLOW[True]["pull_request_target"]
        self.assertFalse({"paths", "paths-ignore"} & set(target), "a required check that does not run blocks the merge")

    def test_job_cannot_be_skipped(self):
        self.assertNotIn("if", JOB, "a skipped job counts as passed")

    def test_runs_no_pr_code(self):
        steps = json.dumps(JOB["steps"])
        self.assertNotIn("checkout", steps)
        self.assertNotIn("uses", steps)
        self.assertNotIn("${{", SCRIPT, "PR text in an expression runs as shell")

    def test_job_name_matches_what_the_watcher_reads(self):
        self.assertEqual(JOB["name"], "Infra review guard")
        self.assertIn(JOB["name"], (ROOT / "scripts" / "watch-ci.sh").read_text())


if __name__ == "__main__":
    unittest.main()
