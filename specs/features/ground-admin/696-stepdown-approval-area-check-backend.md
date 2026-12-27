---
issue: 696
story: FIX696
title: "Only an admin of the member's area can approve a step-down"
platform: backend
status: completed
depends_on: [267, 379, 381]
touches: [backend/src/main/kotlin/com/munserv/groundadmin/service, backend/src/main/kotlin/com/munserv/messages/service, domain/ground-admin.md]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-27"
files_changed:
  - backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt
  - backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt
  - backend/src/test/kotlin/com/munserv/messages/service/MessageServiceTest.kt
  - domain/ground-admin.md
tests_added:
  - "GroundAdminMessageFlowTest: should answer 403 and keep the role when a step-down is approved from outside the area"
  - "GroundAdminMessageFlowTest: should answer 403 when the role has already ended and the approver is outside the area"
  - "GroundAdminServiceTest: should return Forbidden and save nothing when the sector is outside the admin's area"
  - "MessageServiceTest: should leave the message unsaved when the holder may not end the role"
---

# #696 · Only an admin of the member's area can approve a step-down (Backend)

Read `domain/README.md`, `domain/ground-admin.md`, `domain/admin-role.md` and `domain/message.md` first. This handoff is complete on its own.

## Cause
`GroundAdminService.approveStepDown(memberId, requestedAt)` takes no actor, so it cannot check the area. `MessageService.performAction` calls it for the holder of the message. An admin who moved to another sector still holds the old message, and approving it ends the role. #379 gave every other ground admin action an `AdminActor`, and #381 did the same for applications in the inbox.

## Outcome
An admin who no longer looks after the member's sector cannot end that member's ground admin role.

## Acceptance criteria
- [ ] AC1 `approve` on a `ground_admin_stepdown_request` message by an admin whose area does not hold the member's sector answers `403` `FORBIDDEN`. The member's role, the member's messages and the admin's message do not change.
- [ ] AC2 An admin whose area holds the sector still ends the role with `approve`: `200`, status `inactive`, the message `actioned`.
- [ ] AC3 The outsider gets the same `403` when the role has already ended, so the answer does not reveal the member's status.

## Contract
None. `performMessageAction` already documents `403`.

## Steps
Write step 1 first. Run it and see AC1 answer `200` and AC3 answer `409`.
1. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt`. Follow `` `should answer 403 when the admin's area no longer holds the sector` ``, which covers applications: `newAdmin(otherSectorUuid)`, and `UPDATE messages SET recipient_id` to hand the message over.
   - `` `should answer 403 and keep the role when a step-down is approved from outside the area` `` (AC1). Compare `groundAdminRow(member)` before and after, and read `messageStatus`.
   - `` `should answer 403 when the role has already ended and the approver is outside the area` `` (AC3). Let the sector admin approve their copy first, then hand the sector chief's copy to the outsider.
   - AC2 is covered by the existing approval test. Leave it as it is.
2. `backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt`, `approveStepDown`: add `actor: AdminActor` as the first parameter. After the member is found, and before the `isCurrentGroundAdmin` check, return `Forbidden(ERROR_MEMBER_OUTSIDE_AREA)` when `sectorScopeService.mayActIn(actor, member.sectorId)` is false. `invite` in the same class shows the order.
3. `backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt`: pass `AdminActor.Administrator(AdminId(message.recipientId))`. `decideApplication` already builds the same value: give the two one private helper.
4. Unit tests: `GroundAdminServiceTest`, `ApproveStepDown`, gets the actor in its calls and one test for the refusal, which asserts that nothing is saved. `MessageServiceTest` gets the actor in its step-down stubs, and one test that a `Forbidden` leaves the message unsaved.
5. `domain/ground-admin.md`, the invariant on step-down approval: say that only an admin whose area holds the member's sector can approve.

## Do not
- Do not write a second area check. Use `SectorScopeService`.
- Do not change `reject`. It only closes the admin's own message and leaves the role as it is.
- Do not hide or move messages when an admin changes sector.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
