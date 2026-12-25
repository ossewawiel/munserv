#!/usr/bin/env python3
"""Refuse a Storybook story the visual gate cannot screenshot.

`web/e2e/visual/stories.spec.ts` waits for `networkidle` before each screenshot.
A story whose MSW handler never answers (`new Promise(() => {})`,
`delay('infinite')`) keeps a request in flight, so that wait never ends and the
test times out in CI, twice per theme. #97's `LogoUploading` story went red six
runs in a row this way, although `IdentitySaving` was already skipped for the
same reason.

This check finds every story whose block holds a never-answering handler and
requires its id in `SKIPPED_STORY_IDS` in the spec. It runs in the bob-react stop
gate (`.bob/factory.json`), before the implementer may finish.

Usage: python3 scripts/check-story-screenshots.py [--web <dir>]
Exit codes: 0 every such story is skipped, 1 a story is not, 2 the check cannot
judge (no spec, no skip list, or a story file with no `title`).
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SPEC = Path("e2e/visual/stories.spec.ts")
NEVER_ANSWERS = re.compile(
    r"new\s+Promise\s*(?:<[^>]*>)?\s*\(\s*\(\s*\)\s*=>\s*(?:\{\s*\}|undefined)\s*\)"
    r"|delay\s*\(\s*['\"]infinite['\"]\s*\)"
)
SKIP_BLOCK = re.compile(r"SKIPPED_STORY_IDS[^=]*=\s*\{(?P<body>.*?)\n\};", re.S)
SKIP_KEY = re.compile(r"^\s*['\"]([a-z0-9-]+--[a-z0-9-]+)['\"]\s*:", re.M)
META_TITLE = re.compile(r"\btitle:\s*['\"]([^'\"]+)['\"]")
EXPORT = re.compile(r"^export const (\w+)\b", re.M)


def start_case(export_name: str) -> str:
    """Storybook's storyNameFromExport (toStartCaseStr in @storybook/csf)."""
    text = re.sub(r"[_\-.]", " ", export_name)
    text = re.sub(r"(.)([A-Z])([a-z])", r"\1 \2\3", text)
    text = re.sub(r"([a-z])([A-Z])", r"\1 \2", text)
    text = re.sub(r"([a-z])([0-9])", r"\1 \2", text, flags=re.I)
    text = re.sub(r"([0-9])([a-z])", r"\1 \2", text, flags=re.I)
    return re.sub(r" +", " ", text).strip()


def sanitize(text: str) -> str:
    """Storybook's sanitize: lower case, every run of other characters becomes one dash."""
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


def story_id(title: str, export_name: str) -> str:
    return f"{sanitize(title)}--{sanitize(start_case(export_name))}"


class CannotJudge(Exception):
    pass


def skipped_ids(spec_text: str) -> set[str]:
    block = SKIP_BLOCK.search(spec_text)
    if block is None:
        raise CannotJudge(f"{SPEC} has no SKIPPED_STORY_IDS object")
    return set(SKIP_KEY.findall(block.group("body")))


def never_answering_stories(path: Path, text: str) -> list[str]:
    """Ids of the stories in one file whose own block holds a never-answering handler."""
    if not NEVER_ANSWERS.search(text):
        return []
    title = META_TITLE.search(text)
    if title is None:
        raise CannotJudge(f"{path}: a handler never answers, and the meta has no title to build the story id from")
    exports = list(EXPORT.finditer(text))
    found = []
    for index, export in enumerate(exports):
        end = exports[index + 1].start() if index + 1 < len(exports) else len(text)
        if NEVER_ANSWERS.search(text, export.start(), end):
            found.append(story_id(title.group(1), export.group(1)))
    if not found:
        raise CannotJudge(f"{path}: a handler never answers outside any exported story; move it into the story")
    return found


def check(web: Path) -> list[str]:
    spec = web / SPEC
    if not spec.is_file():
        raise CannotJudge(f"{spec} does not exist")
    skipped = skipped_ids(spec.read_text(encoding="utf-8"))
    stories = sorted((web / "src").rglob("*.stories.tsx"))
    if not stories:
        raise CannotJudge(f"no *.stories.tsx under {web / 'src'}")
    problems = []
    for path in stories:
        for sid in never_answering_stories(path, path.read_text(encoding="utf-8")):
            if sid not in skipped:
                problems.append(f"{path.relative_to(web)}: story {sid}")
    return problems


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--web", type=Path, default=ROOT / "web")
    args = parser.parse_args(argv)
    try:
        problems = check(args.web)
    except CannotJudge as reason:
        print(f"check-story-screenshots: cannot judge: {reason}", file=sys.stderr)
        return 2
    if problems:
        print(
            "check-story-screenshots: these stories hold a request open, so the visual gate's "
            "networkidle wait times out on them:",
            file=sys.stderr,
        )
        for problem in problems:
            print(f"  {problem}", file=sys.stderr)
        print(
            f"Add each id to SKIPPED_STORY_IDS in web/{SPEC} with the reason, or show the pending "
            "state without a request in flight.",
            file=sys.stderr,
        )
        return 1
    print("check-story-screenshots: ok")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
