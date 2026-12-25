#!/usr/bin/env python3
"""Copy web visual baselines out of CI's `visual-web-report` artifact, by name.

The artifact is a Playwright HTML report. Its images sit under `data/<sha1>.png`,
and only the zip embedded in `index.html` says which story and theme each one is.
Mapping them by hand swapped two baselines in #352 and cost the #97 run 16 denied
commands. This script reads the embedded index and maps each image itself.

Usage:
  python3 scripts/visual-baselines-from-ci.py --run <run-id>          # list
  python3 scripts/visual-baselines-from-ci.py --run <run-id> --apply  # copy
  python3 scripts/visual-baselines-from-ci.py --report <dir> [--apply]

`--run` downloads the artifact with `gh` into `web/test-results/visual-web-report/`
(gitignored). The script refuses, and copies nothing, when:
- the report has no embedded index;
- a failed test has no `-actual.png`, because it failed before the screenshot
  (it prints the error, such as a networkidle timeout);
- an image's name does not match its test's story id and theme.
When the two CI attempts of one test rendered different images, it takes the
retry's and warns: a story that fails again after that is unstable.

Exit codes: 0 listed or copied, 1 refused, 2 bad arguments or download failed.
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import io
import json
import re
import shutil
import subprocess
import sys
import zipfile
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASELINE_DIR = ROOT / "web" / "e2e" / "visual" / "__screenshots__" / "stories.spec"
DOWNLOAD_DIR = ROOT / "web" / "test-results" / "visual-web-report"
ARTIFACT = "visual-web-report"
REPORT_NAME_LIMIT = 60
ACTUAL_SUFFIX = "-actual.png"
TITLE = re.compile(r"^(?P<story>[a-z0-9][a-z0-9-]*--[a-z0-9-]+) \[(?P<theme>light|dark)\]$")
EMBEDDED_ZIP = re.compile(r"data:application/zip;base64,([A-Za-z0-9+/=]+)")


@dataclass(frozen=True)
class Baseline:
    name: str
    source: Path


class Refusal(Exception):
    pass


def read_report_index(report_dir: Path) -> list[dict]:
    """Every test entry from the zip that the HTML report embeds in index.html."""
    index_html = report_dir / "index.html"
    if not index_html.is_file():
        raise Refusal(f"{index_html} does not exist")
    match = EMBEDDED_ZIP.search(index_html.read_text(encoding="utf-8"))
    if match is None:
        raise Refusal(f"{index_html} has no embedded report index")
    try:
        archive = zipfile.ZipFile(io.BytesIO(base64.b64decode(match.group(1))))
    except (ValueError, zipfile.BadZipFile) as error:
        raise Refusal(f"{index_html}: the embedded report index does not unpack ({error})") from error
    tests: list[dict] = []
    for member in archive.namelist():
        if member == "report.json" or not member.endswith(".json"):
            continue
        tests.extend(json.loads(archive.read(member)).get("tests", []))
    return tests


ANSI = re.compile(r"\x1b\[[0-9;]*m")
NETWORKIDLE_HINT = (
    " (a story that holds a request open never reaches networkidle;"
    " add it to SKIPPED_STORY_IDS in web/e2e/visual/stories.spec.ts)"
)


def first_error(results: list[dict]) -> str:
    lines = [
        line.strip()
        for result in results
        for error in result.get("errors", [])
        for line in ANSI.sub("", error.get("message", "")).splitlines()
        if line.strip()
    ]
    if not lines:
        return "no error message in the report"
    text = next((line for line in lines if line.startswith("Error:")), lines[0])
    return text + (NETWORKIDLE_HINT if "waitForLoadState" in text else "")


def last_actual(results: list[dict]) -> str:
    paths = [
        attachment["path"]
        for result in results
        for attachment in result.get("attachments", [])
        if attachment.get("name", "").endswith(ACTUAL_SUFFIX)
    ]
    return paths[-1]


def report_name(name: str) -> str:
    """The name Playwright gives an image in its report: over the limit, its middle becomes a hash."""
    file = f"{name}.png"
    if len(file) <= REPORT_NAME_LIMIT:
        return name
    middle = f"-{hashlib.sha1(file.encode()).hexdigest()[:5]}-"
    start = (REPORT_NAME_LIMIT - len(middle)) // 2
    end = REPORT_NAME_LIMIT - len(middle) - start
    return (file[:start] + middle + file[-end:]).removesuffix(".png")


def baselines_from_report(report_dir: Path) -> list[Baseline]:
    found: list[Baseline] = []
    problems: list[str] = []
    warnings: list[str] = []
    for test in read_report_index(report_dir):
        results = test.get("results", [])
        if all(result.get("status") in ("passed", "skipped") for result in results):
            continue
        title = test.get("title", "")
        parsed = TITLE.match(title)
        if parsed is None:
            problems.append(f"{title!r}: not a story screenshot title (<story id> [light|dark])")
            continue
        expected = f"{parsed['story']}--{parsed['theme']}"
        actuals = {
            attachment.get("path")
            for result in results
            for attachment in result.get("attachments", [])
            if attachment.get("name", "").endswith(ACTUAL_SUFFIX)
        }
        names = {
            attachment["name"][: -len(ACTUAL_SUFFIX)]
            for result in results
            for attachment in result.get("attachments", [])
            if attachment.get("name", "").endswith(ACTUAL_SUFFIX)
        }
        if not actuals or None in actuals:
            problems.append(f"{title}: failed before the screenshot, so CI has no image: {first_error(results)}")
        elif names != {report_name(expected)}:
            problems.append(f"{title}: image named {sorted(names)} does not match {expected}")
        else:
            # Both attempts are kept by name order; the last one is the retry's.
            last = last_actual(results)
            if len(actuals) > 1:
                warnings.append(f"{title}: the CI attempts rendered different images; took the retry's")
            source = report_dir / last
            if not source.is_file():
                problems.append(f"{title}: {source} is missing from the report")
            else:
                found.append(Baseline(name=f"{expected}.png", source=source))
    for warning in warnings:
        print(f"warning: {warning}", file=sys.stderr)
    if problems:
        raise Refusal("\n".join(problems))
    return sorted(found, key=lambda baseline: baseline.name)


def download(run_id: str) -> Path:
    if DOWNLOAD_DIR.exists():
        shutil.rmtree(DOWNLOAD_DIR)
    DOWNLOAD_DIR.parent.mkdir(parents=True, exist_ok=True)
    command = ["gh", "run", "download", run_id, "-n", ARTIFACT, "-D", str(DOWNLOAD_DIR)]
    completed = subprocess.run(command, capture_output=True, text=True, check=False)
    if completed.returncode != 0:
        sys.stderr.write(completed.stderr)
        raise SystemExit(f"could not download {ARTIFACT} from run {run_id}")
    return DOWNLOAD_DIR


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--run", help="CI run id whose visual-web-report artifact to download")
    source.add_argument("--report", type=Path, help="an already unpacked visual-web-report folder")
    parser.add_argument("--apply", action="store_true", help="copy the images into the baseline folder")
    parser.add_argument("--baselines", type=Path, default=BASELINE_DIR, help=argparse.SUPPRESS)
    args = parser.parse_args(argv)

    report_dir = download(args.run) if args.run else args.report
    try:
        baselines = baselines_from_report(report_dir)
    except Refusal as refusal:
        print(f"refused, nothing copied:\n{refusal}", file=sys.stderr)
        return 1
    if not baselines:
        print("no failed screenshot in the report; nothing to copy")
        return 0
    for baseline in baselines:
        target = args.baselines / baseline.name
        state = "update" if target.exists() else "new"
        print(f"{state:6} {baseline.name}")
        if args.apply:
            args.baselines.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(baseline.source, target)
    if not args.apply:
        print(f"{len(baselines)} baselines listed; run again with --apply to copy them")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
