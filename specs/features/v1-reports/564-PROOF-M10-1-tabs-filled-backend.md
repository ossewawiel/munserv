---
issue: 564
story: PROOF-M10-1
title: "Prove exit M10-1: every scope has filled tabs"
platform: backend
status: pending
depends_on: [551, 552, 555, 556, 557, 558, 560, 561, 562, 563, 440, 543, 109]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M10-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M10-1 · Prove exit M10-1: every scope has filled tabs (Backend)

Read `domain/README.md`, `domain/area-report.md` and `domain/dashboard.md` (Area) first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M10-1 is proven on master: "All three scopes show non-empty tabs from seed data, with issues fixed a month (r01) built first, and #109 is closed."

## Acceptance criteria
- [ ] AC1 With the seed data, the three routes answer the pod, Test Ward North and Northcliff with rows in every part that the table in `specs/requirements/v1.md` gives the level.
- [ ] AC2 In the portal, each of the three tabs shows its rows for a pod, a ward and a sector, and for each of the six roles on their own area.
- [ ] AC3 The test fails when a row r01 to r08 is missing on a level that has it, for each pair of row and level.
- [ ] AC4 `python3 scripts/check-exits.py --prove M10-1` says `proven`.

## Contract
None changes. Routes: `GET /admin/reports/summary`, `/admin/reports/issues`, `/admin/reports/performance`.

## Steps
What the tests must show; how is yours to decide.
1. **The table**: write r01 to r08 and their levels once in each test, copied from `specs/requirements/v1.md`, not taken from the code.
2. **The seed** (server): the rows that Flyway puts into the test database. Northcliff has no ward there; put it into Test Ward North through `PUT /pod/sectors/{id}`, as `scripts/dev-seed.py` does. Ask as a pod, a ward and a sector admin. Non-empty means: some month has a number above 0, the table has issues, a median has issues behind it. Where the seed of a sector has no fix, make one through the API.
3. **The page** (portal): draw the route as each role with answers that have the shape of `openapi.json`, open each tab with a click, and find each row by what a person reads. The comparison of sectors is absent on a sector.
4. **Faults**, at least one per test: a tab draws the empty state, r02 is left out for a ward, the comparison is left out for a ward, the sector admin gets no General in the menu.
5. #109 is not a matter of a test: say in the summary that it is closed. Run `python3 scripts/dev-seed.py` on a running stack, ask the three routes for the three areas, and put the answers there too.
6. In the row `M10-1` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing` and `waits_on`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not check a number here. The seed's dates move with the day. PROOF-M10-3 checks numbers.
- Do not call a tab full because its title is there.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M10-1
```
The last command must print `M10-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
