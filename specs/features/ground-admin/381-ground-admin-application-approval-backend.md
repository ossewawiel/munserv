---
issue: 381
story: FIX381
title: "Answering a ground admin application in the inbox decides the application"
platform: backend
status: completed
depends_on: [267, FIX379]
touches: [backend/src/main/kotlin/com/munserv/messages, specs/contracts/openapi.json, domain/message.md]
ui: false
user_facing: true
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/messages/api/MessageController.kt
  - backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt
  - backend/src/test/kotlin/com/munserv/messages/service/MessageServiceTest.kt
  - domain/message.md
  - specs/contracts/openapi.json
tests_added:
  - "GroundAdminMessageFlowTest: should approve the application when an admin approves the message"
  - "GroundAdminMessageFlowTest: should decline the application with the note as reason when an admin rejects the message"
  - "GroundAdminMessageFlowTest: should answer 409 and change nothing when another admin has decided"
  - "GroundAdminMessageFlowTest: should answer 400 and keep the application pending when the reject has no reason"
  - "GroundAdminMessageFlowTest: should answer 403 when the admin's area no longer holds the sector"
  - "MessageServiceTest: should approve the application and mark the message when an admin approves"
  - "MessageServiceTest: should decline the application with the note when an admin rejects"
  - "MessageServiceTest: should refuse a rejection of an application without a reason"
  - "MessageServiceTest: should refuse an answer when the application message names no application"
  - "MessageServiceTest: should refuse an answer when the application message names no applicant"
  - "MessageServiceTest: should leave the message unsaved when the application is already decided"
  - "MessageServiceTest: should return Forbidden when the admin's area does not hold the application"
  - "MessageServiceTest: should return Forbidden when a member holds an application message"
---

# #381 · Answering a ground admin application in the inbox decides the application (Backend)

Read `domain/README.md`, `domain/ground-admin.md` and `domain/message.md` first. This handoff is complete on its own. The evidence is in `specs/features/api-access-control/379-sector-scope-reporter-and-inbox-investigation.md`; read it only if a step surprises you.

Both halves of #267 must be merged: the backend half shapes `performAction`, and the web half makes the Reject button send `reject`. `FIX379` gives `approveApplication` and `declineApplication` their `AdminActor` parameter and their area check.

## Outcome
An admin who presses Approve or Reject on an application message decides that application; today the message closes, the application stays `pending` and the member cannot apply again.

## Acceptance criteria
- [ ] AC1 `approve` on a `ground_admin_application` message answers `200` and has the effect of `POST /members/{id}/ground-admin/approve`: application `approved` with `processed_by` the admin, member an `active` ground admin, one `ground_admin_approved` message to the member. The admin's message becomes `actioned`.
- [ ] AC2 `reject` with a note has the effect of `POST /members/{id}/ground-admin/decline` with that note as the reason: application `declined`, one `ground_admin_declined` message that holds the reason, and the member can apply again.
- [ ] AC3 When the application is already decided, `approve` and `reject` on another admin's copy answer `409`, and nothing changes, the message included.
- [ ] AC4 `reject` with no note, or a blank one, answers `400` `VALIDATION_ERROR`, and nothing changes. An admin outside the area gets `403`, and nothing changes.
- [ ] AC5 A member who holds a `ground_admin_application` or `ground_admin_stepdown_request` message gets `403` `FORBIDDEN` for `approve` and `reject`, and nothing changes.

## Contract
`performMessageAction` gains a `403` response with the usual `{ error: { code, message } }` body. The path and the bodies do not change. `note` stays optional in the schema; it is required only to reject an application, as `reason` is on the decline route.

## Steps
Write step 1 first. Run it and see AC1 to AC4 fail with `200` and an application that is still `pending`, and see the step-down case of AC5 end the role.
1. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt` (from #265 and #267). A member applies over HTTP. Find the message in the admin's own `GET /messages?type=ground_admin_application`, by `senderId`.
   - `` `should approve the application when an admin approves the message` `` and `` `should decline the application with the note as reason when an admin rejects the message` ``. Read the application row, the member row and the member's messages. In the second, apply again and expect `200`.
   - `` `should answer 409 and change nothing when another admin has decided` ``: approve as `…0020`, then `approve` and `reject` the copy of `…0021`.
   - `` `should answer 400 and keep the application pending when the reject has no reason` ``, over a missing and a blank note.
   - `` `should answer 403 and change nothing when a member holds the message` ``, over both types. Insert the row with JDBC and `recipient_type` `member`, addressed to a neighbour. Before #265 the backend wrote such rows, and they are still in the database.
   - `` `should answer 403 when the admin's area no longer holds the sector` ``: address the row to an admin of sector `…0002`.
2. #267 adds the `Forbidden` result, its `403` mapping and the guard on the recipient type, and it is merged before this story. Check that they are there, and add only what is missing. `backend/src/main/kotlin/com/munserv/messages/service/MessageResult.kt`: `Forbidden(reason)`. `messages/api/MessageController.kt`: map it to `403` `FORBIDDEN` in `performAction`, add the `ApiResponse`, and add it to the unreachable branches of the other two `when` blocks.
3. `backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt`:
   - `performAction`, after `isValidAction` and before the first ground admin branch: when the type is `GROUND_ADMIN_APPLICATION` or `GROUND_ADMIN_STEPDOWN_REQUEST` and `recipientType` is not `admin`, return `Forbidden("Only an admin can answer this message")`.
   - Add a branch for `GROUND_ADMIN_APPLICATION` that calls one private `decideApplication(message, request): GroundAdminResult`. On a failure, return `toFailure()` before `markAsActioned`, so the message keeps its status.
   - `decideApplication`: `relatedEntityId` is the application, `senderId` is the applicant, and the actor is `AdminActor.Administrator(AdminId(message.recipientId))`. A null id is a `ValidationError`. `approve` calls `approveApplication`. `reject` needs a note that is not blank and calls `declineApplication` with it.
   - `toFailure()`: map `GroundAdminResult.Forbidden` to `MessageResult.Forbidden`. Today it becomes a `400`.
4. `backend/src/test/kotlin/com/munserv/messages/service/MessageServiceTest.kt`, `PerformAction`: one test per outcome of step 3. Each failure asserts that the message is not saved. `` `should accept 'approve' for approve_reject action type` `` uses an application message held by a member: give it recipient type `admin`, a `senderId`, a `relatedEntityId` and a stub for `approveApplication`. Do the same for any step-down test from #267 that uses the member default.
5. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
6. `domain/message.md`, Invariants, add: "Approving or rejecting a `ground_admin_application` decides the application, with the rejection note as the reason. Only an admin can answer a `ground_admin_application` or a `ground_admin_stepdown_request`."

## Do not
- Do not write to the application or the member from `MessageService`, and do not send the member a message there. The ground admin service does both.
- Do not invent a default reason. The member reads it.
- Do not close the other admins' copies. That is an open question for the owner.
- Do not add a migration that deletes old messages. AC5 makes them harmless.
- Do not change the web portal. Its Approve button already sends `approve`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` once before the checks, and do them in order. "Thandi applies" means: get the `other_member` token at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin, paste it in Authorize, and execute http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/applyForGroundAdmin with no body.

```yaml
- id: E1
  title: Approve in the inbox makes the member a ground admin
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Thandi applies.
    - Log in to the portal as the sector admin and open the newest message.
    - Click Approve.
    - Open Ground Admins.
  expect: Thandi Nkosi is in the list as Active.
  covers: [AC1]
- id: E2
  title: A second admin cannot decide the same application
  as: sector_chief
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Messages/performMessageAction
  steps:
    - Do E1 first. Get the sector chief's token at http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and paste it in Authorize.
    - Execute http://localhost:8080/swagger-ui/index.html#/Messages/listMessages and copy the id of Thandi's application message.
    - 'Execute performMessageAction for that id with {"action": "approve"}.'
  expect: The answer is 409 with the code CONFLICT.
  covers: [AC3]
- id: E3
  title: Reject in the inbox declines with the reason
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Open Ground Admins in the portal and revoke Thandi Nkosi.
    - Thandi applies.
    - Open the newest message in the portal, click Reject, type "Too few reports" and click Confirm.
    - Execute http://localhost:8080/swagger-ui/index.html#/Messages/listMessages with Thandi's token.
  expect: Thandi's newest message says the application was declined and shows "Too few reports".
  covers: [AC2]
```
