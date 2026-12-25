---
issue: 519
story: PROOF-M8-6
title: "Prove exit M8-6: each chief gets the number of issues fixed in their area"
platform: backend
status: pending
depends_on: [492, 255, 258]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-6"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-6 · Prove exit M8-6: each chief gets the number of issues fixed in their area (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/admin-role.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-6 is proven on master: "A monthly job sends `monthly_report` in-app to each chief for their level, carrying issues fixed that month."

## Acceptance criteria
- [ ] AC1 In a new month, each pod chief, ward chief and sector chief finds one report with the number of issues that were fixed in their own area in the month before.
- [ ] AC2 The numbers agree with a count made by hand from what happened through the API.
- [ ] AC3 Nobody else gets one, and nobody gets two for the same month.
- [ ] AC4 `python3 scripts/check-exits.py --prove M8-6` says `proven`.

## Contract
None changes. The message stands in `domain/message.md`, and its metadata is `{"month": "2026-12", "fixedIssues": 7}`.

## Steps
What the tests must show; how is yours to decide.
1. **A month of work.** Move the clock of the app in the test. In one month fix issues in three sectors of two wards, through the state route, the override and a ground admin's answer that reopens one, which is fixed again. Close one of them after that, and archive one of the sectors.
2. **The first days of the next month**: let the job itself run, not only its service, on day 1, on day 2, and for the first time on day 3 in a second case. Ask the inbox of every administrator through the API.
3. **The numbers**: write them down in the test before the code counts them. Sector, ward and pod differ. An issue that was fixed twice counts once. A fix in the last minute of the month, in the pod's time zone, counts, and one a minute later does not.
4. **Faults**, at least one per test: the count takes the issues that are `fixed` today, the month is cut in UTC, the ward chief gets the number of the pod, the job sends again on day 2.
5. In the row `M8-6` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not wait for a real cron time. Call the job's own function with a clock that you set, and prove the schedule by its setting.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-6
```
The last command must print `M8-6: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
