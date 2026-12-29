---
issue: 405
story: PROOF-M1-3
title: "Prove exit M1-3: other sectors are refused, and verification outcomes leave a record"
platform: backend
status: completed
depends_on: [254, 255, 257, 379]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/integration]
ui: false
user_facing: false
proves: "M1-3"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/integration/SectorScopeAndHistoryExitTest.kt]
tests_added: [backend/src/test/kotlin/com/munserv/integration/SectorScopeAndHistoryExitTest.kt]
---

# PROOF-M1-3 · Other sectors are refused, and verification outcomes leave a record (Backend)

Read `domain/README.md`, `domain/admin-role.md`, `domain/verification.md`, `domain/issue.md` and `domain/audit.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M1-3 is proven on master: "An admin outside the sector gets 403 (#254), a member cannot create an issue in another sector (#257), and verification outcomes write audit rows (#255)."

## Acceptance criteria
- [ ] AC1 An administrator outside the sector gets `403` on every route that changes an issue, a verification, a photo, a member, a ground admin or the sector settings, and nothing changes.
- [ ] AC2 A member who reports an issue in another sector gets `403`, and no issue is created.
- [ ] AC3 Each verification outcome that changes the issue's state writes one history row that names the ground admin.
- [ ] AC4 `python3 scripts/check-exits.py --prove M1-3` says `proven`.

## Contract
None changes.

"Audit rows" in the exit means rows in `issue_state_history`. That is how #255 was planned: `domain/audit.md` keeps `audit_logs` for the super user and support access. If the owner has changed the exit's text by the time you start, follow the text.

## Steps
What the tests must show; how is yours to decide.
1. **Administrator outside the sector.** A sector administrator and a ward administrator, each on real rows outside their area. The routes are the five of #254 (`PATCH /issues/{id}/state`, `request-verification`, `override-state`, photo upload, photo delete), the member and settings routes of #379 and its seven ground admin routes. Each answers `403`, and every row that the route could change is the same as before the call. The same call by an administrator of that sector works, so the refusal comes from the area. For a verification, give the sector an active ground admin who did not report the issue: B127 (#672) refuses the other cases, and may not change your test.
2. **Member in another sector.** `POST /issues` with another sector's id answers `403` and adds no issue and no history row. The same call for the member's own sector answers `201`.
3. **Outcomes.** `confirmed` and `not_found` on an existence verification, and `not_fixed` on a fix verification, each write one row in `issue_state_history` with the new state and `changed_by_member_id` set to the ground admin. `cannot_verify` and a `confirmed` fix leave the state alone and write no row there.
4. **Faults**, at least one per test. For example: `mayActIn` that always says yes, a comparison of the member's sector that is left out, an outcome that changes the state without its history row.
5. In the row `M1-3`, name the tests and faults and remove `missing`. Take a number out of `waits_on` only when its issue is closed.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not count a `404` or a `409` as a refusal.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M1-3
```
The last command must print `M1-3: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
