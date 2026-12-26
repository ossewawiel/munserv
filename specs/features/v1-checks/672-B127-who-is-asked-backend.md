---
issue: 672
story: B127
title: "Only people who can answer a check are asked, and it ends when the issue moves on"
platform: backend
status: pending
depends_on: [FIX664B]
touches: [backend/src/main/kotlin/com/munserv/verification, backend/src/main/kotlin/com/munserv/issues, specs/contracts/openapi.json, domain/verification.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# B127 · Only people who can answer a check are asked, and it ends when the issue moves on (Backend)

Read `domain/README.md`, `domain/verification.md` and `domain/issue-state.md` first. This handoff is complete on its own.

`FIX664B` (`specs/features/ground-admin/664-check-message-closes-backend.md`) brings `expireAll(verifications)` in `VerificationService`, which also closes the messages, and with it #270, #256, #258 and #255. #255 brings one private function in `IssueService` through which every state change goes. B128 (#673) then starts verifications for every report, so these rules must hold first.

## Outcome
Nobody checks their own report, nobody is asked about an issue that has moved on, and an administrator can always ask again.

## Acceptance criteria
- [ ] AC1 A ground admin who reported the issue is not asked to check it, as new or as fixed. They get no message, it is not among their pending verifications or in their count, `assignTo` with their id gets `400`, and their answer gets `403`.
- [ ] AC2 When nobody can be asked, `request-verification` answers `409` and stores nothing. A person can be asked when they are an active ground admin of the issue's sector and did not report it.
- [ ] AC3 When an issue leaves `reported`, its pending `existence` verification expires, and when it leaves `fixed`, its pending `fix` verification. That happens with the change or not at all, on every route that changes the state, and the open messages about it become `dismissed`.
- [ ] AC4 A request takes the place of a pending one of the same type: the old one becomes `expired`, its open messages `dismissed`, and the answer is `200`. Two requests at the same moment leave one pending.
- [ ] AC5 A refused request and a refused state change expire nothing and send nothing.

## Contract
`requestVerification`: same request, same `200`. `409` has the new description "Nobody can check this issue". The body is `{"error": {"code": "CONFLICT", "message": "No ground admin can check this issue"}}`. A pending verification is no longer a reason for `409`. The `403` of `submitVerification` gains the message `You reported this issue, so somebody else checks it`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/verification/api/VerificationRulesTest.kt` (new; class annotations and clean-up of `VerificationMessagesTest` from FIX664B, not `@Transactional`). Fresh ground admins and fresh issues in sector `…0001`. One group of tests per criterion, through the API, and a snapshot of issue, history, verifications and messages for each refusal.
   - AC1: the reporter is an active ground admin, beside a second one. Cover both types.
   - AC3: `PATCH …/state` by an administrator and by a support grant, and an override by the chief. An answer that arrives after the change gets `409`.
   - AC4: an assigned and an unassigned one that wait, and two threads behind a `CountDownLatch`.
2. `backend/src/main/kotlin/com/munserv/issues/domain/IssueStateChanged.kt` (new): `data class IssueStateChanged(val issueId: IssueId, val from: IssueState, val to: IssueState)`. `issues/service/IssueService.kt`: inject `ApplicationEventPublisher`, and publish it in the private function of #255, directly after the history row. Test: `IssueServiceTest`: one event for a legal move, none for an illegal one.
3. `backend/src/main/kotlin/com/munserv/verification/service/VerificationExpiryListener.kt` (new): a plain `@EventListener`, which runs inside the transaction of the change. It calls `verificationService.expireOutdated(issueId, to)`. A class of its own, because `VerificationService` already needs `IssueService`.
4. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`:
   - `private fun candidatesFor(issue: Issue): List<Member>`: the active ground admins of the sector without the reporter. `notifyAllGroundAdmins` sends to them, and the check of `assignTo` from #256 looks the person up in them.
   - `requestVerification`: load the issue with `findByIdForUpdate`. After the checks of area, state and `assignTo`: no candidates gives `Conflict`; then `expireAll` on the pending ones of this type; then save and send.
   - `submitVerification`: `Forbidden` for the reporter, after the sector check of #256.
   - `expireOutdated(issueId, state)`: `expireAll` on the pending ones, except `existence` in `reported` and `fix` in `fixed`. `adminOverrideState` loses its own expiry, because the listener does it.
   - Test: `VerificationServiceTest`. The case `` `should return Conflict when pending verification exists` `` becomes one that expects the old one `expired`.
5. `backend/src/main/kotlin/com/munserv/verification/repository/JpaIssueVerificationRepository.kt`: `findPendingForGroundAdmin` leaves out issues with `i.reporterId = :memberId`; a reporter that is null stays in. A second query counts the unassigned pending ones of the sector per reporter. `verification/domain/SectorPendingCounts.kt`: `unassignedByReporter: Map<MemberId, Long>`, which `forGroundAdmin` takes off. Tests: `IssueVerificationRepositoryTest`, `SectorPendingCountsTest`.
6. `VerificationController.kt`: the two texts. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
7. Older tests. All seed issues belong to member `…0010`, whom some tests also make a ground admin (`VerificationFlowIntegrationTest`, `VerificationHistoryTest`): give them another ground admin. Tests that expect `200` from a request in a sector without a ground admin need one (`IssueAdminEndpointsAccessTest`, `IssueSectorScopeAccessTest`). In `VerificationHistoryTest`, the answer after the administrator's `rejected` now gets `409`, and the verification is `expired`. Do not change what a test proves about a refusal.

## Do not
- Do not start a verification by itself. B128 (#673) does, and it uses `candidatesFor`.
- Do not leave out members of merged reports. `domain/issue.md` keeps one reporter per issue.
- Do not remove the legal check of #255. It still guards an answer that races with a change.
- Do not add a route to move a verification to another person. A new request does that.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin or http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin, copy the `accessToken` and paste it under Authorize.

```yaml
- id: E1
  title: Sipho is not asked about his own report
  as: ground_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'Log in as a member with {"email": "sipho.dlamini@example.com", "password": "Ground456"}.'
    - 'At http://localhost:8080/swagger-ui/index.html#/Issues/createIssue send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1392, "longitude": 27.9851}. Copy the id.'
    - 'Log in as an administrator with {"email": "admin@ward42.example.com", "password": "admin123"}.'
    - 'Open the address above with that id and send {"type": "existence"}.'
  expect: The answer is 409 and says that no ground admin can check this issue, because Sipho is the only one.
  covers: [AC1, AC2]
- id: E2
  title: Asking again replaces the first request, and a decision ends it
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/listIssueVerifications
  steps:
    - Stay logged in as the administrator of E1.
    - 'At http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification send {"type": "existence"} twice for issue 550e8400-e29b-41d4-a716-446655440103.'
    - Open the address above for that issue, and note the status of each entry.
    - 'At http://localhost:8080/swagger-ui/index.html#/Issues/updateIssueState send {"state": "confirmed"} for that issue.'
    - Open the address above again.
  expect: Both requests answer 200. First one entry is pending and the others are expired, and after the decision none is pending.
  covers: [AC3, AC4]
```
