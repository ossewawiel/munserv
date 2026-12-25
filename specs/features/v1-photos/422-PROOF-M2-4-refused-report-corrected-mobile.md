---
issue: 422
story: PROOF-M2-4
title: "Prove exit M2-4: the member sees the refusal and corrects the report"
platform: mobile
status: pending
depends_on: [257, 419, 425]
touches: [specs/requirements/exits.yaml, mobile/test/features/report_queue]
ui: false
user_facing: false
proves: "M2-4"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M2-4 · The member sees the refusal and corrects the report (Mobile)

Read `domain/README.md` and `domain/queued-report.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M2-4 is proven on master: "When the server refuses a queued report (#257), the member sees the reason and can correct the report."

## Acceptance criteria
- [ ] AC1 A report that waited without signal and is then refused with the answer of #257 shows the server's reason in My Reports.
- [ ] AC2 The member corrects it on the page and sends it, the server accepts it, and it shows as an issue.
- [ ] AC3 `python3 scripts/check-exits.py --prove M2-4` says `proven`.

## Contract
The refusal of #257: `403` with `{"error": {"code": "FORBIDDEN", "message": "You can only report issues in your own sector"}}`. Check it against `CreateIssueSectorTest` on master before you copy it into the fake server.

## Steps
What the tests must show; how is yours to decide.
1. With a fake server that is off, submit a report through the form. Turn the server on; it answers `403` for the member's old sector.
2. My Reports shows the exact message of the server. The report is still on the phone with all its photos.
3. Open the report through the page, correct it and send it. The fake server gets the corrected values and accepts them. The report leaves the queue and shows in the list.
4. A report that is only without signal never shows as refused.
5. **Faults**, at least one per test, each a mistake a person could make. For example: a `403` counts as "try later", the page shows a fixed text and not the reason, the correction is not saved, a refused report is deleted.
6. In the row `M2-4`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M2-4
```
The last command must print `M2-4: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
