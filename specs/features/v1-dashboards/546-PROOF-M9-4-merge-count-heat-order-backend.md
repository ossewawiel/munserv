---
issue: 546
story: PROOF-M9-4
title: "Prove exit M9-4: a merge raises count and heat and reorders the hottest list"
platform: backend
status: pending
depends_on: [531, 532, 533, 542]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M9-4"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M9-4 · Prove exit M9-4: a merge raises count and heat and reorders the hottest list (Backend)

Read `domain/README.md`, `domain/issue.md` (Merging a duplicate), `domain/heat.md` and `domain/dashboard.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M9-4 is proven on master: "A sector admin merges a duplicate report: `reportCount` rises, heat adds 5 up to the cap of 100, and the hottest list reorders."

## Acceptance criteria
- [ ] AC1 After a merge through the API, the main issue has one more in `reportCount` and 5 more heat, and at 98 and at 100 it ends at exactly 100.
- [ ] AC2 An issue that was second in the hottest list of the dashboard and in the heat report is first after the merge, and the merged report is in neither.
- [ ] AC3 In the portal, a sector admin gets from the page of a report to the merged main issue, and the page then shows the new count and heat.
- [ ] AC4 `python3 scripts/check-exits.py --prove M9-4` says `proven`.

## Contract
None changes. `POST /issues/{id}/merge` with `{"mainIssueId": "…"}` answers the main issue; `hottestIssues` is in `GET /admin/dashboard`.

## Steps
What the tests must show; how is yours to decide.
1. **Count and heat** (server): report as two members through the API, merge as a sector admin, and read the main issue through `GET /issues/{id}`. Do it again with a main issue at heat 95, 98 and 100. Merge a second report of the same member too: nothing rises.
2. **The order** (server): two issues with heat 20 and 25. Merge two reports into the colder one. Ask `GET /admin/dashboard` and `GET /admin/reports/heat` before and after, and compare the whole order of ids.
3. **The way there** (portal): draw the page of a report with a server that keeps state, go through the dialog with clicks, and read the new count and heat from the page. The numbers come from the answer of the merge and not from the test's own sum.
4. **Faults**, at least one per test: heat rises by 10, the cap is missing, the merged report stays in the hottest list, the list is ordered by date, the page keeps the old heat.
5. In the row `M9-4` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not set heat or `reportCount` with SQL after a merge. Before it, to get to 98, you may.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M9-4
```
The last command must print `M9-4: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
