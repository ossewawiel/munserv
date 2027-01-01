---
issue: 503
story: B84
title: "A suspended ground admin loses the role"
platform: backend
status: completed
depends_on: [499, 267, 270, 379]
touches: [backend/src/main/kotlin/com/munserv/members, backend/src/main/kotlin/com/munserv/groundadmin, backend/src/main/kotlin/com/munserv/shared/email, domain/ground-admin.md, domain/member.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/members/service/MemberSuspensionService.kt
  - backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt
  - backend/src/main/kotlin/com/munserv/shared/email/EmailService.kt
  - backend/src/test/kotlin/com/munserv/auth/service/AuthServiceTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt
  - domain/ground-admin.md
  - domain/member.md
tests_added:
  - backend/src/test/kotlin/com/munserv/members/api/SuspendedGroundAdminTest.kt
  - backend/src/test/kotlin/com/munserv/members/service/MemberSuspensionServiceTest.kt
  - backend/src/test/kotlin/com/munserv/shared/email/EmailServiceTest.kt
---

# B84 · A suspended ground admin loses the role (Backend)

Read `domain/README.md`, `domain/ground-admin.md` and `domain/member.md` first. This handoff is complete on its own.

B80 (#499) suspends and leaves the role alone. `GroundAdminService.revoke` takes an `AdminActor` since #379 and lets go of verifications since #270; #267 may have moved both into a private `endRole`. Since #784 a save writes only the columns that changed, so a promotion that read the member before a suspension leaves the suspension alone, but still adds the role (found in the review of #787).

## Outcome
A suspension ends the ground admin role in the one way that the role can end by an administrator.

## Acceptance criteria
- [ ] AC1 Suspending a ground admin, `active` or `on_hold`, ends the role as a revocation does: status `inactive`, pending verifications `expired`, and one `ground_admin_revocation` message.
- [ ] AC2 The email of the suspension then also says that the person is no longer a ground admin.
- [ ] AC3 An open application or invitation of a suspended member is withdrawn. Nobody can approve or accept it afterwards, also not after a reinstatement, and a reinstatement does not bring the role back.
- [ ] AC4 When the email cannot be sent, nothing has changed: the role, the verifications, the application and the messages are as before.
- [ ] AC5 A suspension while the approval of an application, or the acceptance of an invitation, is under way never leaves a suspended ground admin. Whichever comes first, the member ends `suspended` and without the role.

## Contract
No route, request or answer changes. The email of B80 gets one more sentence for a ground admin: `You are also no longer a ground admin.`

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/members/api/SuspendedGroundAdminTest.kt` (new; class annotations and helpers of `MemberSuspensionTest` from B80). One test for each AC. For AC1 suspend one ground admin and revoke another, and compare the two in the member row, the verifications and the messages; run it for `active` and `on_hold`. For AC3 try to approve the application and to accept the invitation after a reinstatement: `409`. For AC4 let the mocked mail server refuse. For AC5, once for the approval and once for the acceptance: a `TransactionTemplate` in the test holds the member's row with `SELECT … FOR UPDATE`, the promotion starts in another thread and waits, the test sets the application to `withdrawn` and the member to `suspended` and commits; the promotion then answers `409`, and the member has no role.
2. `backend/src/main/kotlin/com/munserv/members/service/MemberSuspensionService.kt`, `suspend`, after the checks and before the status is saved:
   1. For `member.isCurrentGroundAdmin`: `groundAdminService.revoke(actor, memberId, "Your account was suspended")`. Any result other than `Success` ends the call with an error and rolls back.
   2. A pending row from `applicationRepository.findPendingForMemberInSector`: save `withdraw()`.
   3. Load the member again. `revoke` has saved it, and the copy from before would bring the role back.
   Test: `MemberSuspensionServiceTest`: a plain member never reaches `revoke`; the status is saved on the member as `revoke` left it.
3. `GroundAdminService.kt`, `approveApplication` and `acceptInvitation`: load the member with `memberRepository.findByIdForUpdate` first, and read the application after that. The lock makes them wait for a suspension, and then they see the withdrawn application. The suspension locks the member first too, so the two cannot block each other.
4. `backend/src/main/kotlin/com/munserv/shared/email/EmailService.kt`, `sendSuspendedEmail`: a parameter `wasGroundAdmin`. Test: `EmailServiceTest`, both values.
5. `domain/ground-admin.md`, Invariants: "Suspending a member ends the role through the revoke path, and withdraws an open application or invitation. Reinstating does not bring either back." `domain/member.md`: take out "(story B84)".

## Do not
- Do not set `ground_admin_status` here. `revoke` is the one place that ends the role.
- Do not add a message type for a suspension. The email says it; a suspended member cannot read messages.
- Do not send the withdrawn application to the administrators as a message.
- Do not check the member's status in `approveApplication`. Withdrawing closes it for every caller.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A suspended ground admin is one no longer
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/suspendMember
  steps:
    - "`python3 scripts/dev-seed.py`"
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select id, email, ground_admin_status, status from members where is_ground_admin"`'
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "admin@ward42.example.com", "password": "admin123"}, copy the accessToken and paste it under Authorize.'
    - 'Open the address above with the id of the active ground admin and send {"reason": "Checking the role"}.'
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select m.email, m.ground_admin_status, v.status from members m left join issue_verifications v on v.assigned_to = m.id where m.is_ground_admin"`'
  expect: The ground admin status is inactive, and none of their verifications is pending.
  covers: [AC1]
- id: E2
  title: The email says it, and coming back does not bring the role back
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/reinstateMember
  steps:
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Open the address above with the same id and run it.
    - Log in to http://localhost:3000/ground-admins as the sector admin.
  expect: The email says that the person is no longer a ground admin, and the list does not show them as active.
  covers: [AC2, AC3]
```
