---
issue: 544
story: PROOF-M9-1
title: "Prove exit M9-1: each role lands on a full dashboard of its own area"
platform: backend
status: pending
depends_on: [529, 530, 531, 536, 539, 540, 543, 136]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M9-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M9-1 · Prove exit M9-1: each role lands on a full dashboard of its own area (Backend)

Read `domain/README.md`, `domain/dashboard.md`, `domain/admin-role.md` and `domain/issue-state.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M9-1 is proven on master: "Each of the six admin roles lands on a non-empty dashboard for its own area (#136), holding every panel d01 to d12 for its level, with issues fixed this month on top."

## Acceptance criteria
- [ ] AC1 For each of the six roles, the server's answer for the own area holds every panel that the table in `specs/requirements/v1.md` gives the level, and each number agrees with a count made by hand.
- [ ] AC2 For each of the six roles, the first page of the portal shows every one of those panels, none that belongs to another level, and fixed this month before every other figure.
- [ ] AC3 The test fails when a panel is missing on a level, for each pair of panel and level.
- [ ] AC4 `python3 scripts/check-exits.py --prove M9-1` says `proven`.

## Contract
None changes. Routes: `GET /admin/dashboard`, `GET /issues/map`.

## Steps
What the tests must show; how is yours to decide.
1. **The table**: write the twelve panels and their levels once in each test, copied from `specs/requirements/v1.md`, not taken from the code. The tests walk that table.
2. **The data** (server): one pod with two wards, three sectors in them and one sector without a ward. Make the issues, fixes, verifications, members, ground admins and messages through the API, with a clock that the test moves. Choose them so that each figure differs between the pod, each ward and each sector, and write the numbers down before the code counts them.
3. **The answers** (server): log in as each role the way the portal does, ask without a parameter, and compare every figure and list. An issue fixed twice this month, one fixed last month, a rejected one and a merged one are among the data. d11 is the answer of `GET /issues/map?sectorId=…&open=true`.
4. **The page** (portal): draw the first page as each role with an answer that has the shape of `openapi.json`, and find each panel by what a person reads. Find the panels that the level does not have, and expect none. Compare the position of fixed this month in the page with that of every other figure.
5. **Faults**, at least one per test: the ward chief gets the area of the pod, a panel is left out for the ward, fixed this month counts rejections, the pod admin's page asks for a sector, fixed this month moves below the charts, the map shows fixed issues.
6. In the row `M9-1` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing` and `waits_on`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not call a panel full because its title is there. The test reads the number or the rows.
- Do not reuse the mock answers of the portal without a check. Compare their fields with `specs/contracts/openapi.json` in the test.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M9-1
```
The last command must print `M9-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
