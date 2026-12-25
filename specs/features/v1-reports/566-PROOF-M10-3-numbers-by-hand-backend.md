---
issue: 566
story: PROOF-M10-3
title: "Prove exit M10-3: each number matches a count by hand"
platform: backend
status: pending
depends_on: [551, 552, 554, 555, 556, 557, 560, 561, 562, 532, 533]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M10-3"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M10-3 · Prove exit M10-3: each number matches a count by hand (Backend)

Read `domain/README.md`, `domain/area-report.md`, `domain/issue-state.md`, `domain/member.md` and `domain/issue.md` (Merging a duplicate) first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M10-3 is proven on master: "Rows r01 to r08 appear, each number checked against a hand-counted seed."

## Acceptance criteria
- [ ] AC1 Each number of r01 to r08, for the pod, two wards and four sectors, is the one that a person counted from a list of issues and members that stands in the test.
- [ ] AC2 The portal shows each of these numbers beside the right month, state, type or sector.
- [ ] AC3 The test gives the same result on every day of every year.
- [ ] AC4 `python3 scripts/check-exits.py --prove M10-3` says `proven`.

## Contract
None changes. Routes: `GET /admin/reports/summary`, `/admin/reports/issues`, `/admin/reports/performance`.

## Steps
What the tests must show; how is yours to decide.
**The seed is one that the test makes itself**, not Flyway's rows and not the demo data of I30 (#543). Those are dated from the moment they are made, so a month's number changes when the month does. This one cannot drift: every row has a fixed date in 2026, the `Clock` stands at noon on 15 December 2026, and the test puts both there itself.
1. **The list**: about 30 issues and 12 members as a table at the top of the test, one line each with sector, type and the date of each move. In a second table the expected numbers, written from the first one by hand before the code runs, with the sum shown in a comment. No line of the test computes an expected number.
2. **What must be in it**: moves one second on both sides of midnight in `Africa/Johannesburg` at a month's end, and over a new year; fixed twice in a month; fixed in two months; reopened; closed; rejected at each stage; a merged report; an issue of an archived sector; an odd and an even number for each median; an issue of thirteen months ago; a member who joined, was suspended and reinstated; one rejected; one erased.
3. **Server**: insert with JDBC. Take away the rows that the trigger of the member status history wrote, and put in dated ones. Compare the whole answer of the three routes for each area, not single fields.
4. **Portal**: draw the three tabs with the answer from the server test, kept as a file beside the test. The server test fails when the file differs from its answer.
5. **Faults**, at least one per row r01 to r08: the month in UTC, `COUNT(*)` for `COUNT(DISTINCT …)`, the state of today at a month's end, a merged report that counts, a reinstated member who joins again, the age that runs on after a fix, the average for the median, the first fix for the last, the archived sector in the comparison, two columns swapped on the page.
6. In the row `M10-3` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not take an expected number from a run. When your count and the code differ, count again, then open a bug.
- Do not use `now()` or today's date anywhere in the test.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M10-3
```
The last command must print `M10-3: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
