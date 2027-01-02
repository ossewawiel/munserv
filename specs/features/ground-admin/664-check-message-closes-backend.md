---
issue: 664
story: FIX664B
title: "A message about a check closes when the check is answered or expires"
platform: backend
status: completed
depends_on: [270]
touches: [backend/src/main/kotlin/com/munserv/messages, backend/src/main/kotlin/com/munserv/verification, specs/contracts/openapi.json, domain/message.md]
ui: false
user_facing: true
eyeball_exempt: [AC3, AC4, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-26"
files_changed:
  - backend/src/main/kotlin/com/munserv/messages/api/MessageDto.kt
  - backend/src/main/kotlin/com/munserv/messages/domain/MessageRepository.kt
  - backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt
  - backend/src/main/kotlin/com/munserv/verification/repository/DefaultIssueVerificationRepository.kt
  - backend/src/main/kotlin/com/munserv/verification/repository/IssueVerificationRepository.kt
  - backend/src/main/kotlin/com/munserv/verification/repository/JpaIssueVerificationRepository.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/test/kotlin/com/munserv/messages/service/MessageServiceTest.kt
  - backend/src/test/kotlin/com/munserv/verification/service/VerificationServiceTest.kt
  - backend/src/test/kotlin/com/munserv/verification/api/VerificationMessagesTest.kt
  - domain/message.md
  - specs/contracts/openapi.json
tests_added:
  - backend/src/test/kotlin/com/munserv/verification/api/VerificationMessagesTest.kt
  - "MessageServiceTest: CloseVerificationMessages, should refuse 'confirm' and 'cannot_verify' on a check"
  - "VerificationServiceTest: message closing verified on each success, refusal and expiry"
---

# #664 · A message about a check closes with the check (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/verification.md` first. This handoff is complete on its own. The evidence is in `663-verification-answers-investigation.md`; read it only if a step surprises you.

`depends_on` 270 brings #255, #258 and #256 with it. They edit the same methods, and #258 and #270 settle where checks expire. #265, #267 and #381 edit other lines of `MessageService`: the order is free, but not at the same time. A trial of steps 2 to 4 with the override ran on master, and only the tests that step 3 changes failed because of it.

## Outcome
Once a check has its answer, no message asks for it any more, and an answer goes in by one way only.

## Acceptance criteria
- [ ] AC1 After an accepted `POST /issues/{issueId}/verify`, the message of the ground admin who answered is `actioned`, and `actionResult` is the outcome: `confirmed`, `not_found`, `not_fixed` or `cannot_verify`.
- [ ] AC2 The messages of the other ground admins about the same verification are `dismissed`, without an `actionResult`, and no longer count as unread.
- [ ] AC3 A refused answer (`400`, `403`, `404`, `409`) changes no message. Messages about another verification of the same issue stay as they are, and so does a message that is already `actioned` or `dismissed`.
- [ ] AC4 When a verification expires, through an override or the revocation of its ground admin, its open messages become `dismissed`.
- [ ] AC5 `POST /messages/{id}/action` with `confirm` or `cannot_verify` on a `verify_new_issue` or `verify_fix` message answers `400` `VALIDATION_ERROR`. The message and the verification stay as they are.
- [ ] AC6 An accepted answer is never lost. When an answer and an expiry of the same verification, or two answers, come at the same moment, the second one sees the first. Either the answer stays `completed` and the state of the issue follows it, or it gets `409` and the issue stays as it was.

## Contract
No path changes. `MessageActionRequest.action` loses the allowed values `confirm` and `cannot_verify`. `actionResult` stays a string; for a check it now holds an outcome. `actionType` of these messages stays `confirm_verify`, because the app and the count of action messages read it. No client sends the two actions for a check: the app opens the check page, and an admin never gets these messages.

## Steps
Write step 1 first. Run it and see AC1, AC2, AC4, AC5 and AC6 fail: the messages stay `unread`, and `confirm` answers `200`.
1. `backend/src/test/kotlin/com/munserv/verification/api/VerificationMessagesTest.kt` (new; class annotations of `VerificationFlowIntegrationTest`, not `@Transactional`). Use fresh issues in sector `…0001`, admin `…0020`, chief `…0021` and two new active ground admins. Clean up in `@AfterEach`. Read the messages through `GET /messages` with each ground admin's own token.
   - `` `should close the answerer's message with the outcome and dismiss the others` ``, over the three outcomes that fit a type, and `cannot_verify`.
   - `` `should lower the unread count of a ground admin who did not answer` ``.
   - `` `should change no message when the answer is refused` ``: a plain member, and a second answer. Compare with a snapshot.
   - `` `should leave the message of another verification open` ``: a check of the issue as new, then one of its fix.
   - `` `should dismiss the messages when the verification expires` ``: an override by the chief, and a revoke of the assigned ground admin.
   - `` `should answer 400 and change nothing when a check is answered on its message` ``, over both types and both actions.
   - `` `should keep an accepted answer when the verification expires at that moment` ``, for a revoke and an override, and `` `should accept one of two answers at the same moment` ``. A `TransactionTemplate` in the test holds the row of the verification with `SELECT … FOR UPDATE`, the call starts in another thread and waits, the test sets the row to the outcome of the other call and commits.
2. `backend/src/main/kotlin/com/munserv/messages/domain/MessageRepository.kt`: a native query `findOpenByVerification(issueId: UUID, verificationId: UUID): List<MessageEntity>`:
   ```sql
   SELECT * FROM messages m
   WHERE m.related_entity_id = :issueId AND m.related_entity_type = 'issue'
   AND m.metadata->>'verificationId' = CAST(:verificationId AS text)
   AND m.status IN ('unread', 'read')
   ```
   `idx_messages_related_entity` serves it. No migration.
3. `backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt`:
   - `@Transactional fun closeVerificationMessages(verification: IssueVerification)`. The message whose recipient is `verifiedBy` gets `markAsActioned(outcome.toDbValue())`. Each other one gets `dismiss()`, which exists and has no caller. For an expired verification, `outcome` and `verifiedBy` are null, so all are dismissed.
   - `isValidAction`: take out the line `confirm_verify`. The `else` branch then refuses both actions.
   - Tests in `MessageServiceTest`: a nested `CloseVerificationMessages` with an answer, an expiry and no open message. Turn `` `should accept 'confirm' for confirm_verify action type` `` into `` `should refuse 'confirm' and 'cannot_verify' on a check` ``. Give `` `should not call GroundAdminService for non-GA invitation messages` `` the action type `acknowledge` and the action `dismiss`.
4. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`:
   - `submitVerification`: call `closeVerificationMessages(completed)` after the state of the issue.
   - AC6, a fault seen on a running system after #270: in 4 of 24 tries, a revoke in the same moment put `expired` over an answer that got `200`. `submitVerification` loads the issue with `issueRepository.findByIdForUpdate` first and then the verification with a new `verificationRepository.findByIdForUpdate`; it keeps its refusals in the order of today. `findByIssueIdAndStatus` and `findByAssignedToAndStatus` serve only expiry: give their JPA queries `@Lock(LockModeType.PESSIMISTIC_WRITE)`, so that a row that was answered meanwhile falls out. Always the issue before the verification, or two calls block each other.
   - Put the expiry in one private `expireAll(verifications)`, which saves them and closes the messages of each. Use it in every place that calls `expire()`: `adminOverrideState`, `expireAssignedTo` from #270, and `expirePendingFor` from #532 when it is there.
   - Tests in `VerificationServiceTest`: each success verifies the call, each refusal verifies `exactly = 0`.
5. `backend/src/main/kotlin/com/munserv/messages/api/MessageDto.kt`: take the two values out of `allowableValues`. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
6. `domain/message.md`, Invariants, add: "A `verify_new_issue` or `verify_fix` message is answered by answering its [verification](verification.md), never on the message. The message of the ground admin who answered becomes `actioned` with the outcome. The other messages about that verification become `dismissed`, and so do all of them when it expires."

## Do not
- Do not complete a verification from `performAction`. A message cannot carry an outcome, a reason or a photo.
- Do not mark the others' messages `actioned`. They gave no answer.
- Do not close messages of applications or step-downs. That is an open question of #267.
- Do not write state history or check transitions. #255 does.
- Do not add a migration for old messages. No production pod exists.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` before each check. For a token, use http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.

```yaml
- id: E1
  title: The message closes with the answer
  as: ground_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification
  steps:
    - Execute http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications and copy both ids of the first item.
    - 'Execute the address above for that issue with {"verificationId": "<id>", "result": "confirmed"}.'
    - Execute http://localhost:8080/swagger-ui/index.html#/Messages/listMessages and find the message about that issue.
  expect: The message has the status actioned and the result confirmed, and no other message about that check is unread.
  covers: [AC1, AC2]
- id: E2
  title: A check is not answered on its message
  as: ground_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Messages/performMessageAction
  steps:
    - Execute http://localhost:8080/swagger-ui/index.html#/Messages/listMessages and copy the id of an unread message about a new issue.
    - 'Execute the address above for that id with {"action": "confirm"}.'
    - Execute listMessages again.
  expect: The answer is 400, and the message is still unread.
  covers: [AC5]
```
