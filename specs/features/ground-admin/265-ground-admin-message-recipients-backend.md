---
issue: 265
story: FIX265
title: "Ground admin applications and step-down requests reach the sector's admins"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/groundadmin, backend/src/main/kotlin/com/munserv/auth/repository, domain/message.md]
ui: false
user_facing: true
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt
  - backend/src/main/kotlin/com/munserv/auth/repository/MemberRepository.kt
  - backend/src/main/kotlin/com/munserv/auth/repository/JpaMemberRepository.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt
  - domain/message.md
tests_added:
  - "GroundAdminMessageFlowTest: should message only the live admins of the sector when a member applies or steps down (2 types)"
  - "GroundAdminMessageFlowTest: should put a declined invitation in the inviting admin's inbox"
---

# #265 · Ground admin applications and step-down requests reach the sector's admins (Backend)

Read `domain/README.md`, `domain/ground-admin.md`, `domain/message.md` and `domain/admin-role.md` first. This handoff is complete on its own. The evidence is in `265-ground-admin-message-recipients-investigation.md`; read it only if a step surprises you.

## Outcome
A sector admin finds each ground admin application and step-down request in the portal inbox, and no member of the sector sees them.

## Acceptance criteria
- [ ] AC1 An application creates one `ground_admin_application` message for each live admin of the applicant's sector (`sector_admin` and `sector_chief`), with `recipient_type` `admin`. A member, the applicant, a deleted admin and an admin of another sector get none.
- [ ] AC2 A step-down request creates `ground_admin_stepdown_request` messages for the same recipients, and for nobody else.
- [ ] AC3 `GET /messages` returns these messages to the sector admin, and returns none of them to another member of the sector.
- [ ] AC4 When a member declines an invitation, the inviting admin finds `ground_admin_invitation_declined` in their own inbox.
- [ ] AC5 `findAdminsBySectorId` no longer exists on `MemberRepository`, and `GroundAdminService` sends no email.

## Contract
No path, DTO or status code changes, and `openapi.json` stays as it is. `GET /messages` finds a row by the token id and by `recipientType`, which is `admin` for an admin token. `messages.recipient_type` already allows `admin` (V020). No migration.

## Steps
Write step 1 first and see it fail: today the rows are `member:…`, never `admin:…`.
1. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminMessageFlowTest.kt` (new). Use the class annotations, token helpers and `newTarget()` of `GroundAdminEndpointsAccessTest` in the same package, with commits and not `@Transactional`. Set `passwordHash = "hash"` on every member it creates: the old query picks members by that column, so without it the test proves nothing.
   - `` `should message only the live admins of the sector when a member applies or steps down` ``, parameterised over the two types. Fixtures in sector `550e8400-e29b-41d4-a716-446655440001`: a neighbour, the acting member, one extra `sector_admin`, and one with `deleted_at` set. Add one `sector_admin` in sector `…0002`. Insert the admins with JDBC.
   - Read `recipient_type || ':' || recipient_id` for that type and `sender_id`. Expect exactly `admin:` plus `…0020` (seeded admin), `…0021` (seeded chief) and the extra admin. This assertion fails if the recipient query goes back to `members`.
   - In the same test, `GET /api/v1/messages?type=…` as `…0020` holds a message from the acting member. As the neighbour it has `total` `0`.
   - `` `should put a declined invitation in the inviting admin's inbox` ``: invite as `…0020`, decline as the member, expect the one row `admin:…0020`.
   - Clean up in `@AfterEach`: messages created since the start, applications, members, inserted admins.
2. `backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt`:
   - In `requestStepDown` and `notifySectorAdminsOfApplication`, replace `memberRepository.findAdminsBySectorId(…)` with `adminRepository.findBySectorId(…)`. The repository is already injected, and it skips deleted rows.
   - In the same two places, and in `declineInvitation`, write `recipientType = "admin"`. Leave `senderType = "member"`.
3. `backend/src/main/kotlin/com/munserv/auth/repository/MemberRepository.kt` and `JpaMemberRepository.kt`: delete `findAdminsBySectorId`, its query and its override. Nothing else calls it.
4. `backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt`: mock `adminRepository.findBySectorId`, and return `createTestAdmin()`. In `` `should notify sector admins when application created` ``, `` `should notify sector admins` `` and the decline test, capture the message and assert `recipientId` and `recipientType` `admin`. Today they assert only that a message exists.
5. `domain/message.md`, Invariants, add: "`ground_admin_application` and `ground_admin_stepdown_request` go to every admin of the member's sector (`sector_admin` and `sector_chief`), never to members."

## Do not
- Do not message ward or pod roles, and do not add a fallback for a sector without an admin. That is an open product question.
- Do not change what approve or reject does with a message. #267 does that for the step-down.
- Do not add a migration that moves or deletes old messages.
- Do not add sector checks to the endpoints. #254 and its handoffs own them.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` once before the checks. Older messages stay in members' inboxes, so look only at the newest ones.

```yaml
- id: E1
  title: An application reaches the sector admin's inbox
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Get Thandi's token (account other_member) at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.
    - Execute http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/applyForGroundAdmin with no body.
    - Log in to the portal as the sector admin and open Messages.
  expect: The newest message is "New Ground Admin Application" and names Thandi Nkosi.
  covers: [AC1, AC3]
- id: E2
  title: A neighbour does not see the application
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Messages/listMessages
  steps:
    - Do E1 first.
    - Get John's token (account member) at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.
    - Execute listMessages with type ground_admin_application.
  expect: No item in the answer names Thandi Nkosi.
  covers: [AC1, AC3]
- id: E3
  title: A step-down request reaches the sector chief's inbox
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Authorize Swagger with Sipho's token (account ground_admin).
    - 'Execute http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/stepDownAsGroundAdmin with the body {"reason": "Moving away"}.'
    - Log in to the portal as the sector chief and open Messages.
  expect: The newest message is "Ground Admin Step Down Request" and names Sipho Dlamini with the reason.
  covers: [AC2]
- id: E4
  title: The inviting admin learns of a declined invitation
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Log in as the sector admin, open Members and invite John Doe as ground admin.
    - Authorize Swagger with John's token and execute listMessages. Copy relatedEntityId from the invitation.
    - 'Execute http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/declineGroundAdminInvitation with the body {"applicationId": "<copied id>"}.'
    - Open Messages in the portal.
  expect: The newest message is "Ground Admin Invitation Declined" and names John Doe.
  covers: [AC4]
```
