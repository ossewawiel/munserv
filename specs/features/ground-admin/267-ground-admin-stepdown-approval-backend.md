---
issue: 267
story: FIX267B
title: "Approving a step-down request ends the ground admin role"
platform: backend
status: completed
depends_on: [265]
touches: [backend/src/main/kotlin/com/munserv/groundadmin, backend/src/main/kotlin/com/munserv/messages, domain/ground-admin.md, specs/contracts/openapi.json]
ui: false
user_facing: true
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt
  - backend/src/main/kotlin/com/munserv/messages/api/MessageController.kt
  - backend/src/main/kotlin/com/munserv/messages/service/MessageResult.kt
  - backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt
  - backend/src/test/kotlin/com/munserv/messages/service/MessageServiceTest.kt
  - domain/ground-admin.md
  - specs/contracts/openapi.json
tests_added:
  - GroundAdminMessageFlowTest (step-down approve, reject, second admin, member holder over both types, earlier term)
  - GroundAdminServiceTest.ApproveStepDown
  - MessageServiceTest.PerformAction (step-down approve, conflict, reject, missing member id, member holder)
---

# #267 · Approving a step-down request ends the ground admin role (Backend)

Read `domain/README.md`, `domain/ground-admin.md` and `domain/message.md` first. This handoff is complete on its own. The evidence and the readings of the domain are in `267-ground-admin-stepdown-approval-investigation.md`. #265 must be merged: without it no admin holds the message.

## Outcome
When a sector admin approves a step-down request, the member stops being a ground admin with status `inactive`.

## Acceptance criteria
- [ ] AC1 `POST /messages/{id}/action` with `approve` on a `ground_admin_stepdown_request` answers `200`. The member row keeps `is_ground_admin = true` and `ground_admin_since`, has status `inactive`, and `GET /members/me/ground-admin` is empty.
- [ ] AC2 `reject` answers `200`, marks the message `actioned`, and the member stays a ground admin with the same status.
- [ ] AC3 When the role has already ended, `approve` on another admin's copy answers `409` and changes nothing, and `reject` on it still answers `200`.
- [ ] AC4 `approve` on a request older than `ground_admin_since` answers `409`, and the new term stays `active`.
- [ ] AC5 A member who holds a `ground_admin_stepdown_request` or `ground_admin_application` message gets `403` `FORBIDDEN` for `approve` and `reject`, and nothing changes. Before #265 the backend sent these messages to members, and the rows are still in the database.

## Contract
No path or DTO change. `performMessageAction` gains a `403` response with the usual error body; regenerate `openapi.json`. `performMessageAction` keeps its body `{"action": "approve" | "reject", "note"?}`, and answers `409` `CONFLICT` as it does for an invitation that is already processed. No new message type, enum value or migration.

## Steps
Write step 1 first and see AC1, AC3, AC4 and AC5 fail: `approve` answers `200` and the row stays `active`. The reject case passes today and guards AC2.
1. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt` (from #265). Make a member an active ground admin, call `POST /members/me/ground-admin/stepdown`, then find the message in the admin's own `GET /messages?type=ground_admin_stepdown_request`. Never read the message id from the table: going through the inbox makes these tests fail if the recipient query goes back to `members`.
   - `` `should end the role with status inactive when an admin approves the step-down` ``
   - `` `should keep the role when an admin rejects the step-down` ``
   - `` `should answer 409 when another admin approves after the role ended` ``: approve as `…0020`, then approve and reject the copy of `…0021`.
   - `` `should answer 403 and change nothing when a member holds the message` ``, over both types: insert the row with JDBC, `recipient_type` `member`, addressed to a neighbour.
   - `` `should answer 409 and keep the new term when the request is older than the role` ``: set `ground_admin_since` to one second after now, then approve.
2. `backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt`: add `@Transactional fun approveStepDown(memberId: MemberId, requestedAt: Instant): GroundAdminResult` below `requestStepDown`. In this order:
   - no member: `NotFound(ERROR_MEMBER_NOT_FOUND)`;
   - not `isCurrentGroundAdmin`: `Conflict("Member is not a Ground Admin")`;
   - `groundAdminSince` after `requestedAt`: `Conflict("Step-down request is from an earlier term")`;
   - otherwise end the role and return `Success(mapOf("status" to GroundAdminStatus.INACTIVE.toApiString()))`.
   Put the write in one private `endRole(member: Member)`, which saves `member.demoteFromGroundAdmin()`, and call it from `revoke` too. If #270 is already on master, move its `verificationService.expireAssignedTo(…)` call from `revoke` into `endRole`, and assert it in the success test. If not, #270 adds it there later.
   Tests in `GroundAdminServiceTest`, new nested class `ApproveStepDown`: one per outcome. The three refusals assert that nothing is saved. The success also asserts that no message is created. Cover `on_hold` as a starting status too.
3. `backend/src/main/kotlin/com/munserv/messages/service/MessageResult.kt`: add `Forbidden(reason)`. `messages/api/MessageController.kt`: map it to `403` `FORBIDDEN` in `performAction`, add the `ApiResponse`, and add it to the unreachable branches of the other two `when` blocks. Then `messages/service/MessageService.kt`, `performAction`:
   - After `isValidAction` and before the first ground admin branch: when the type is `GROUND_ADMIN_APPLICATION` or `GROUND_ADMIN_STEPDOWN_REQUEST` and `recipientType` is not `admin`, return `Forbidden("Only an admin can answer this message")`.
   - Move the mapping of a failed `GroundAdminResult` to `MessageResult` into a private extension, `GroundAdminResult.toFailure()`, and use it for the invitation branch.
   - After the invitation branch, when the type is `GROUND_ADMIN_STEPDOWN_REQUEST` and the action is `approve`, call `groundAdminService.approveStepDown(MemberId(relatedEntityId), message.createdAt)`. A null `relatedEntityId` is a `ValidationError`. On a failure return before `markAsActioned`, so the message keeps its status.
   - `reject` needs no branch.
   Tests in `MessageServiceTest`, `PerformAction`: approve calls the service and marks the message; a `Conflict` leaves it unsaved; `reject` never calls the service; a null `relatedEntityId` is refused.
4. `domain/ground-admin.md`, Invariants, add: "A sector admin's approval of a step-down request ends the role with status `inactive`; a rejection leaves the role unchanged. A request from before the current term has no effect."

## Do not
- Do not end the role when the member asks. The request waits for an admin.
- Do not send the member a message about the answer, and do not reuse `ground_admin_revocation`. That is an open question.
- Do not make approve or reject work on `ground_admin_application`; #381 owns it.
- Do not close the other admins' copies. Do not write the expiry of assigned verifications here; #270 owns it.
- Do not accept `decline` for `approve_reject`. The web handoff makes the portal send `reject`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` before the checks and again after E2. It makes Sipho Dlamini an active ground admin. Do E1 before E2. For a token, use http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin or `/adminLogin`, and paste it in Authorize.

```yaml
- id: E1
  title: A rejected step-down keeps the role
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:8080/swagger-ui/index.html#/Messages/performMessageAction
  steps:
    - 'With the ground_admin token, execute http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/stepDownAsGroundAdmin with {"reason": "First"}.'
    - With the sector_admin token, execute listMessages and copy the id of the newest step-down request.
    - 'Execute performMessageAction for that id with {"action": "reject", "note": "Please stay"}.'
    - Open http://localhost:3000/ground-admins as the sector admin.
  expect: The action answers 200 and Sipho Dlamini still shows as Active.
  covers: [AC2]
- id: E2
  title: An approved step-down ends the role once
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Send a second step-down request as in E1, with the reason "Second".
    - Log in to the portal as the sector admin, open the newest message and click Approve.
    - Open Ground Admins.
    - 'As sector_chief in Swagger, find the "Second" copy with listMessages and send {"action": "approve"}, then {"action": "reject"}.'
  expect: Sipho shows as Inactive with no actions; the chief's approve answers 409 and the reject answers 200.
  covers: [AC1, AC3]
```
