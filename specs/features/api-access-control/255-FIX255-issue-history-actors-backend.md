---
issue: 255
story: FIX255
title: "Verification outcomes and support grants are named in the issue's state history"
platform: backend
status: completed
depends_on: [254, 257, FIX255B]
touches: [backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/verification, backend/src/main/resources/db/migration, domain/issue.md, domain/verification.md]
ui: false
user_facing: true
eyeball_exempt: [AC2, AC3, AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/issues/domain/IssueStateHistoryEntry.kt
  - backend/src/main/kotlin/com/munserv/issues/repository/IssueStateHistoryEntity.kt
  - backend/src/main/kotlin/com/munserv/issues/service/IssueService.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/main/resources/db/migration/V041__add_history_actor_columns.sql
  - backend/src/test/kotlin/com/munserv/issues/api/IssueAdminEndpointsAccessTest.kt
  - backend/src/test/kotlin/com/munserv/issues/repository/IssueStateHistoryRepositoryTest.kt
  - backend/src/test/kotlin/com/munserv/issues/service/IssueServiceTest.kt
  - backend/src/test/kotlin/com/munserv/verification/api/VerificationHistoryTest.kt
  - backend/src/test/kotlin/com/munserv/verification/service/VerificationServiceTest.kt
  - domain/issue.md
  - domain/verification.md
tests_added:
  - VerificationHistoryTest
  - IssueStateHistoryRepositoryTest.SaveActor
  - IssueServiceTest.ApplyVerificationOutcome
---

# #255 · Verification outcomes and support grants in the state history (Backend)

Read `domain/README.md`, `domain/issue.md`, `domain/issue-state.md` and `domain/verification.md` first. This handoff is complete on its own. The evidence is in `254-issue-actors-and-records-investigation.md`; read it only if a step surprises you.

It uses `AdminActor` from #254 and edits the same services as #257. `FIX255B` is the other half of #255, and it merges first so that this PR can write `Closes #255`.

## Outcome
When a ground admin's answer moves an issue, the state history shows the move and the database names who made it; today the issue changes state and its history does not.

## Acceptance criteria
- [ ] AC1 A `confirmed` existence outcome, a `not_found` existence outcome and a `not_fixed` fix outcome each write one `issue_state_history` row with the new state, in the same transaction as the state change. `GET /issues/{id}` shows it in `stateHistory`.
- [ ] AC2 That row has `changed_by_member_id` set to the ground admin and `changed_by` null. A `PATCH …/state` under a support grant writes `changed_by_grant_id` and leaves `changed_by` null. An admin's row is as before. No row names two actors.
- [ ] AC3 `GET /issues/{id}` does not carry the ground admin's id or the grant id. `changedBy` stays an admin id, or absent.
- [ ] AC4 When the outcome's transition is no longer legal, for example because an admin rejected the issue in the meantime, the answer is stored as `completed` with `200`, the issue's state stays, and no history row is written. Today the answer revives a rejected issue.
- [ ] AC5 A refused answer (`403` or `409` from `POST …/verify`) writes no history row and leaves the state. A `confirmed` fix outcome and `cannot_verify` write none either, because the state does not change.

## Contract
None. No route or DTO changes; `openapi.json` stays as it is.

## Steps
Write step 1 first. Run it and see AC1, AC2 and AC4 fail: no row, null actors, and `rejected` turned into `confirmed`.
1. `backend/src/test/kotlin/com/munserv/verification/api/VerificationHistoryTest.kt` (new; same class annotations and ground admin set-up as `VerificationFlowIntegrationTest`, but on fresh issues, not seed `…0103`). Read rows with JDBC.
   - `` `should write one history row naming the ground admin when an outcome changes the state` ``: parameterised over the three outcomes. For `not_fixed`, take the issue to `fixed` with admin `PATCH` calls first.
   - `` `should write no history row when the outcome does not change the state` ``: `cannot_verify` with a reason, and `confirmed` on a fix.
   - `` `should keep the answer and leave the state when the issue has moved on` ``: request, admin `PATCH` to `rejected`, then `confirmed`. Expect `200`, state `rejected`, verification `completed`, no new row.
   - `` `should write nothing when the answer is refused` ``: a plain member, `403`, and a second answer to a completed verification, `409`; compare state, history and verification with a snapshot.
   - `` `should not show the ground admin's id in the issue detail` ``.
   In `IssueAdminEndpointsAccessTest`, extend `` `should answer 200 with no changed_by when a support grant calls PATCH state` `` to assert `changed_by_grant_id`.
2. `backend/src/main/resources/db/migration/V040__add_history_actor_columns.sql` (take the next free number if `V040` is used). Add to `issue_state_history`: `changed_by_member_id UUID NULL REFERENCES members(id) ON DELETE SET NULL` and `changed_by_grant_id UUID NULL REFERENCES support_grants(id) ON DELETE SET NULL`, as `changed_by` does. Add `CONSTRAINT ck_issue_state_history_one_actor CHECK (num_nonnulls(changed_by, changed_by_member_id, changed_by_grant_id) <= 1)`. Add a `COMMENT ON COLUMN` for each that says why it is nullable, and the rollback as a comment. Do not backfill: the old rows do not say who acted.
3. `issues/domain/IssueStateHistoryEntry.kt`: add `changedByMember: MemberId? = null` and `changedByGrant: SupportGrantId? = null` as the last two properties. Map both in `IssueStateHistoryEntity`. Test: `IssueStateHistoryRepositoryTest` `` `should save entry with a ground admin actor` `` and `` `should save entry with a support grant actor` ``.
4. `issues/service/IssueService.kt`:
   - `updateState` also writes `changedByGrant` when the actor is `AdminActor.SupportGrant`.
   - Move the lock, transition check, save and history write into one private function that both callers use.
   - Add `applyVerificationOutcome(id: IssueId, newState: IssueState, verifiedBy: MemberId): IssueResult`. It has no area check, because `submitVerification` has already decided who may answer.
   Test: `IssueServiceTest`, a nested `ApplyVerificationOutcome` with a legal move, an illegal move (`InvalidTransition`, nothing saved) and a missing issue.
5. `verification/service/VerificationService.kt`: inject `IssueService`. `updateIssueState` maps the outcome to a target state (`Confirmed`, `Rejected`, `Reopened` or none) and calls `applyVerificationOutcome`. It no longer writes through `issueRepository`. `InvalidTransition` is not an error here: the answer stays stored. Update the three `SubmitVerification` state tests to verify that call.
6. `domain/issue.md`, second invariant: "with the actor (an admin, a ground admin or a support grant) and an optional note". `domain/verification.md`, Invariants: add "An outcome that changes the issue's state writes an `issue_state_history` row that names the ground admin. When the issue has already moved on and the change is not legal, the answer is kept and the state stays."

## Do not
- Do not write verification outcomes to `audit_logs`. `domain/audit.md` keeps that log for super user and support access, and says that state history is a different record.
- Do not copy the ground admin's note into the history row; `GET …/verifications` already shows it.
- Do not change which outcome leads to which state. `not_found` still rejects.
- Do not touch `adminOverrideState`; #258 rewrites it.
- Do not add the new actors to the API or to web and mobile.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A ground admin's answer appears in the issue's history
  as: ground_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification
  probe:
    - {method: GET, path: /api/v1/members/me/pending-verifications, expect_status: 200, save: {verification: items.0.verificationId, issue: items.0.issueId}}
    - {method: POST, path: "/api/v1/issues/{issue}/verify", body: {verificationId: "{verification}", result: confirmed}, expect_status: 200, expect_body: completed}
    - {method: GET, path: "/api/v1/issues/{issue}", expect_status: 200, expect_body: ['"stateHistory":[{"state":"reported"', '{"state":"confirmed"']}
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Run the automatic check again if it ran before the command above.
  expect: The last answer shows a history with a reported entry and a confirmed entry.
  covers: [AC1]
- id: E2
  title: The portal timeline shows the confirmed step
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin.
    - Open the issue that the first check confirmed.
  expect: The timeline shows Reported and then Confirmed with a date.
  covers: [AC1]
```
