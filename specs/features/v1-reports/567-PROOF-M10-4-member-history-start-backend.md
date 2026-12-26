---
issue: 567
story: PROOF-M10-4
title: "Prove exit M10-4: months before the record are blank"
platform: backend
status: pending
depends_on: [553, 554, 555, 560, 453, 499]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M10-4"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M10-4 · Prove exit M10-4: months before the record are blank (Backend)

Read `domain/README.md`, `domain/area-report.md`, `domain/member.md` and `domain/personal-data.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M10-4 is proven on master: "Member status history starts recording at the migration, and r03 leaves earlier months blank."

## Acceptance criteria
- [ ] AC1 A database that had members before the migration has a record that begins at the migration, with the status of each member at that moment and nothing earlier.
- [ ] AC2 From then on every way to change a status through the API is recorded: registering, approving, rejecting, suspending, reinstating and erasing.
- [ ] AC3 In r03 a month that ended before the record has no figure in the answer, and is blank and not 0 on the page. The month in which it began has figures, and the members who were there already do not count as joined.
- [ ] AC4 `python3 scripts/check-exits.py --prove M10-4` says `proven`.

## Contract
None changes. `GET /admin/reports/summary`: `membersSince`, and `members` in a month.

## Steps
What the tests must show; how is yours to decide.
1. **The start** (a database of its own): run Flyway up to the version before the table, add members of each status with dates over the last year, and run the rest. Read the table and the moment in `pods`.
2. **The record**: go through each way with the route that a person uses, and read the table after each. A changed profile writes nothing.
3. **The months** (server): put the beginning into the middle of a month, with a fixed `Clock` four months later. Ask `GET /admin/reports/summary` for the three levels, and look at the raw answer: the key `members` is absent, not null and not 0.
4. **The page** (portal): draw that answer. In a blank month a person reads no digit under members, and the sentence with the date is there. A month with real zeros shows 0, so that the two can be told apart.
5. **Faults**, at least one per test: the migration writes `created_at` as the beginning of a status, the trigger does not see a delete, a blank month gets zeros on the server, the page writes 0 for a missing figure, opening rows count as joined.
6. In the row `M10-4` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not test the table alone for the third point. The exit is about the row in the report.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M10-4
```
The last command must print `M10-4: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
