---
issue: 443
story: PROOF-M4-2
title: "Prove exit M4-2: a ward admin gets 403 for every sector outside the ward"
platform: backend
status: pending
depends_on: [254, 379, 429, 430, 433]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/shared/security]
ui: false
user_facing: false
proves: "M4-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M4-2 · Prove exit M4-2: a ward admin gets 403 for every sector outside the ward (Backend)

Read `domain/README.md`, `domain/admin-role.md` and `domain/ward.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M4-2 is proven on master: "A ward admin acting on a sector outside the ward gets 403 (#56)."

## Acceptance criteria
- [ ] AC1 A ward admin and a ward chief get `403` on every administrator route that acts on or reads one sector, for a sector in another ward and for a sector in no ward. Nothing changes.
- [ ] AC2 The same callers get a success answer on the same routes for a sector in their own ward.
- [ ] AC3 A new administrator route that takes a sector, and that the test does not know, fails the test.
- [ ] AC4 `python3 scripts/check-exits.py --prove M4-2` says `proven`.

## Contract
None changes. The test reads `specs/contracts/openapi.json`. `OpenApiContractTest` keeps that file equal to the code, so the test sees every route.

## Steps
What the tests must show; how is yours to decide.
1. **Every route.** Walk the operations of the contract. Sort each into one of three lists that stand in the test, one line per route: it acts on or reads one sector; a ward role may not call it at all, because of the role; it has nothing to do with one sector. Give the reason for the last kind. An operation on no list fails the test, and so does a line for a route that is gone.
2. **Outside the ward.** For every route on the first list, the ward admin and the ward chief get `403`, once for a sector in another ward and once for a sector in no ward. Use real rows in those sectors: an issue, a photo, a member, a pending member, a ground admin, an application, an administrator and the settings. A `404` proves nothing. Compare the rows before and after: nothing changed, and no answer holds data of that sector.
3. **Not for the wrong reason.** The same callers get a success answer on the same routes for a sector in their own ward. Without this, a route that refuses every ward admin would pass.
4. **After a move.** When a pod admin moves a sector into the ward through `PUT /pod/sectors/{id}`, the ward admin may act in it, and may not any more when it moves out.
5. The routes on the first list are at least those for issue state, verifications, photos, members, settings, ground admins, administrators, the dashboard and the heat report. `GET /issues` is on the third list: every signed-in person may read issues.
6. **Faults**, at least one per test. For example: `mayActIn` that says yes when the sector has no ward, one that compares the ward of the wrong side, a check that is missing from one route, a check that runs after the change.
7. In the row `M4-2`, name the tests and faults, and remove `missing` and `waits_on`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not write a number of routes into the test, and do not leave out a route that is awkward to call.
- Do not reuse the matrix of PROOF-M1-1 (#403). It covers strangers and sector roles; this one covers ward roles.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M4-2
```
The last command must print `M4-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
