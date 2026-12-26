#!/usr/bin/env python3
"""Read from GitHub what the project site shows as numbers, and write it as files for its store.

The site is specs/site/; how to keep it current is in the operation-plan skill. For each milestone of
version 1 this writes `milestones-<id>.json` with the counts and the pieces of work, and prints the path.
With --since it also lists what merged from that day on, as a reminder for the diary.

    python3 scripts/site-facts.py --out <scratch folder> --since 2026-12-25
"""
import argparse
import json
import re
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path

MILESTONES = {
    "M1": "v1-security", "M2": "v1-photos", "M3": "v1-performance", "M4": "v1-wards-sectors", "M5": "v1-demo-stack",
    "M6": "v1-privacy", "M8": "v1-notifications", "M9": "v1-dashboards", "M10": "v1-reports", "M11": "v1-ai-helpers",
    "LOOK": "v1-look",
}
BUILDING = {"status:in-progress", "status:review"}


def gh(*args: str) -> list[dict]:
    return json.loads(subprocess.run(["gh", *args], capture_output=True, text=True, encoding="utf-8", check=True).stdout)


def plain(title: str) -> str:
    """The title without its story id; a proof says so in words."""
    title = re.sub(r"^\[[^\]]*\]\s*", "", title)
    return re.sub(r"^Prove exit \S+: (.)", lambda m: "Proof: " + m[1], title)


def stage(issue: dict) -> str:
    labels = {label["name"] for label in issue["labels"]}
    if issue["state"] == "CLOSED":
        return "done"
    if labels & BUILDING:
        return "building"
    return "ready" if "status:ready" in labels else "waiting"


def facts(issues: list[dict], now: str) -> dict:
    """The document of one milestone. An issue that was closed as not planned does not count."""
    kept = sorted((i for i in issues if i["stateReason"] != "NOT_PLANNED"), key=lambda i: i["number"])
    stories = [{"n": i["number"], "t": plain(i["title"]), "s": stage(i)} for i in kept]
    return {"total": len(stories), "done": sum(s["s"] == "done" for s in stories), "stories": stories, "updatedAt": now}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--since", help="a day, such as 2026-12-25")
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    def read(item: tuple[str, str]) -> tuple[str, list[dict]]:
        return item[0], gh("issue", "list", "--milestone", item[1], "--state", "all", "--limit", "200",
                           "--json", "number,title,state,stateReason,labels")

    with ThreadPoolExecutor(5) as pool:
        results = list(pool.map(read, MILESTONES.items()))
    for key, issues in results:
        if not issues:
            print(f"{key}: GitHub returned no issues for {MILESTONES[key]}; nothing written", file=sys.stderr)
            return 1
        doc, path = facts(issues, now), args.out / f"milestones-{key}.json"
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        print(f"milestones/{key}  {doc['done']} of {doc['total']}  {path.resolve()}")
    if args.since:
        merged = gh("pr", "list", "--state", "merged", "--search", f"merged:>={args.since}", "--limit", "100",
                    "--json", "number,title,mergedAt")
        for pr in sorted(merged, key=lambda p: p["mergedAt"]):
            print(f"{pr['mergedAt'][:16]}  #{pr['number']}  {pr['title']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
