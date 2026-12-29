---
issue: 256
story: FIX256
title: "Verifications stay with ground admins of the issue's sector, and the admin's message reaches them"
platform: backend
status: completed
depends_on: [258]
touches: [backend/src/main/kotlin/com/munserv/verification, backend/src/main/kotlin/com/munserv/messages, specs/contracts/openapi.json, domain/verification.md]
ui: false
user_facing: true
eyeball_exempt: [AC3, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/messages/service/MessageFactory.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/main/kotlin/com/munserv/verification/api/VerificationController.kt
  - specs/contracts/openapi.json
  - domain/verification.md
tests_added:
  - backend/src/test/kotlin/com/munserv/verification/api/VerificationSectorScopeTest.kt
  - backend/src/test/kotlin/com/munserv/verification/service/VerificationServiceTest.kt
  - backend/src/test/kotlin/com/munserv/messages/service/MessageFactoryTest.kt
---

# #256 · Verifications stay in the issue's sector (Backend)

Read `domain/README.md`, `domain/verification.md`, `domain/ground-admin.md` and `domain/message.md` first. This handoff is complete on its own. The evidence is in `254-issue-actors-and-records-investigation.md`; read it only if a step surprises you.

`depends_on` 258 is a file overlap: both stories edit `VerificationService` and `VerificationController`.

## Outcome
An admin can assign a verification only to someone who can answer it, and the text they add reaches the ground admin; today any member id is accepted, which leaves the issue stuck, and the text is dropped.

## Acceptance criteria
- [ ] AC1 `POST /issues/{issueId}/request-verification` with an `assignTo` that is not an active ground admin of the issue's sector gets `400` `VALIDATION_ERROR` with the message `assignTo must be an active ground admin in the issue's sector`. This holds for a ground admin of another sector, a plain member, a ground admin who is `on_hold` or `inactive`, and an unknown id. No verification and no message is created.
- [ ] AC2 With an active ground admin of the issue's sector, the answer is `200` and only that ground admin gets the message.
- [ ] AC3 An active ground admin of another sector gets `403` `FORBIDDEN` from `POST /issues/{issueId}/verify`, also when the verification is unassigned. The verification stays `pending` and the issue keeps its state and history.
- [ ] AC4 A non-blank `message` is in the body of every `verify_new_issue` or `verify_fix` message that the request sends, assigned or not. A blank or missing one leaves the body as it is today.
- [ ] AC5 `specs/contracts/openapi.json` lists `400` on `requestVerification`.

## Contract
`RequestVerificationRequest` already publishes `assignTo` and `message`, both `string | null`, and `web/src/shared/types/verification.ts` sends both. The contract stands, so the backend delivers `message` rather than dropping the field. `requestVerification` gains a documented `400`, which it already answers for a wrong type or state. No DTO changes.

## Steps
Write step 1 first. Run it and see the refusal cases fail: `200` for the known members, `500` for the unknown id.
1. `backend/src/test/kotlin/com/munserv/verification/api/VerificationSectorScopeTest.kt` (new; same class annotations as `VerificationFlowIntegrationTest`, not `@Transactional`). Copy `newTarget` and `makeActiveGroundAdmin` from `GroundAdminEndpointsAccessTest`, with a sector parameter. Use fresh issues of member `…0010` in sector `…0001` and admin `…0020`. Clean up messages, verifications, issues and members in `@AfterEach`.
   - `` `should answer 400 and create nothing when assignTo is not an active ground admin of the sector` ``, parameterised over the five cases of AC1. Assert the message text, and that the issue has no verification row and no message row.
   - `` `should message only the assignee when the assignee is an active ground admin of the sector` ``, with a second active ground admin in the sector who gets nothing.
   - `` `should answer 403 and change nothing when a ground admin of another sector answers` `` on an unassigned verification. Compare verification, state and history with a snapshot.
   - `` `should answer 200 when a ground admin of the sector answers` ``.
   - `` `should put the admin's text in every message when the request is unassigned` `` and the same for an assigned request.
2. `backend/src/main/kotlin/com/munserv/messages/service/MessageFactory.kt`: give `verifyNewIssue` and `verifyFix` a last parameter `adminMessage: String? = null`. When it is not blank, append `"\n\nMessage from your administrator: $adminMessage"` to the body. Test: `MessageFactoryTest`, one case with text and one with blank text for each function.
3. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`:
   - `requestVerification`: after the state check and before the pending check, load the `assignTo` member. Return `ValidationError` with the AC1 text unless the member exists, `member.sectorId == issue.sectorId`, `isGroundAdmin` is true and the status is `ACTIVE`. One text for all cases: do not say which part failed.
   - Pass `request.message` through `sendVerificationMessages` and `notifyAllGroundAdmins` to the factory. Remove `@Suppress("UNUSED_PARAMETER")`. `triggerAutoVerification` passes null.
   - `submitVerification`: after the active ground admin check, load the issue and return `Forbidden("This issue is outside your sector")` when `member.sectorId != issue.sectorId`.
   Test: `VerificationServiceTest`: one refusal case for each rule that asserts no save and no message, and one allowed case with an assignee. Existing `SubmitVerification` cases need `issueRepository.findById` to return the test issue.
4. `backend/src/main/kotlin/com/munserv/verification/api/VerificationController.kt`: add `ApiResponse(responseCode = "400", description = "Invalid type, wrong issue state, or assignTo is not an active ground admin in the issue's sector")` to `requestVerification`. Then run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
5. `domain/verification.md`, Invariants: add "Only an active ground admin of the issue's sector can be assigned a verification or answer one."

## Do not
- Do not silently drop a bad `assignTo` and message everyone. The admin asked for one person and must know it failed.
- Do not remove `message` from the DTO.
- Do not add an endpoint to reassign a verification, and do not touch revoke (#270).
- Do not change web. `RequestVerificationDialog` has no caller today.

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
  title: A plain member cannot be assigned a verification
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification
  probe:
    - {method: GET, path: "/api/v1/issues?sectorId=550e8400-e29b-41d4-a716-446655440001&state=reported&limit=1", expect_status: 200, save: {issue: items.0.id}}
    - {method: POST, path: "/api/v1/issues/{issue}/request-verification", body: {type: existence, assignTo: 550e8400-e29b-41d4-a716-446655440010}, expect_status: 400, expect_body: assignTo must be an active ground admin}
  steps:
    - Read the last answer in the automatic evidence.
  expect: The answer is 400 and says assignTo must be an active ground admin in the issue's sector.
  covers: [AC1]
- id: E2
  title: The administrator's text reaches the ground admin
  as: ground_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Messages/listMessages
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "admin@ward42.example.com", "password": "admin123"}, copy the accessToken and paste it under Authorize.'
    - Open listGroundAdmins, enter sector 550e8400-e29b-41d4-a716-446655440001 and copy the memberId of Sipho Dlamini.
    - Open listIssues with state reported, and copy the id of the newest issue.
    - 'Open requestVerification for that issue and send {"type": "existence", "assignTo": "<memberId>", "message": "The gate code is 1234"}.'
    - Open memberLogin, log in as sipho.dlamini@example.com with Ground456, and paste the new token under Authorize.
    - Open listMessages and press Execute.
  expect: The request answers 200, and the newest message to Sipho ends with the gate code text.
  covers: [AC2, AC4]
```
