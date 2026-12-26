---
issue: 468
story: PROOF-M6-2
title: "Prove exit M6-2: the processor list is complete and marked open"
platform: web
status: pending
depends_on: [465]
touches: [specs/requirements/exits.yaml, web/src/test]
ui: false
user_facing: false
proves: "M6-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M6-2 · Prove exit M6-2: the processor list is complete and marked open (Web)

Read `domain/README.md`, `domain/processor.md` and `specs/privacy/processors.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M6-2 is proven on master: "Code part: the processor checklist names the host, the mail provider, Google Play's tester lists, FCM, OSM tiles, Nominatim, Google Fonts and Anthropic. Each has a status and a s72 ground column, marked open until the lawyer reads it."

## Acceptance criteria
- [ ] AC1 The eight processors of the exit stand in the table, each with a status that `domain/processor.md` knows and an s72 ground that says `open`.
- [ ] AC2 Every outside host that the portal and the app call stands in the table.
- [ ] AC3 `python3 scripts/check-exits.py --prove M6-2` says `proven`.

## Contract
The table in `specs/privacy/processors.md` has the columns `Processor`, `What it gets`, `When`, `Hosts the code calls`, `Status` and `s72 ground`. The names in the first column are `Host`, `Mail provider`, `Google Play tester lists`, `FCM`, `OSM tiles`, `Nominatim`, `Google Fonts` and `Anthropic`, and more.

## Steps
What the test must show; how is yours to decide.
1. One Vitest test under `web/src/test/` reads the document from the disk, finds the table by its header, and checks AC1 for each row of the exit. A missing row, an empty cell and an unknown status fail with the name of the row.
2. The same test collects the hosts in `web/src` and `mobile/lib`, without tests, stories, mocks and generated files, and leaves out local addresses, example addresses, XML names and links that a person clicks (`www.openstreetmap.org`). Each host that is left must stand in the column `Hosts the code calls`. Print the host and the file when one does not.
3. **It must be one test.** `check-exits.py` accepts a fault only in the code of the backend, the portal or the app, and not in a document. So the fault changes a host in the code, and the test that checks the table must be the one that fails.
4. **Fault**: for example, `nominatim.openstreetmap.org` in `web/src/components/molecules/LocationPickerDialog.tsx` becomes another service. A person who changes the map service and forgets the list makes exactly this mistake. The text to find must occur once in the file.
5. In the row `M6-2`, name the test and the fault and remove `missing`.

## Do not
- Do not change app code or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not test the ground of a row that the lawyer has read by then. When the document says that the lawyer read it, end with `BLOCKED: the lawyer has read the list, the exit's text must change first`.
- Do not copy the list of hosts into the test. It must come from the code.
- Do not correct the document. A missing host is a bug: see below.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M6-2
```
The last command must print `M6-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
