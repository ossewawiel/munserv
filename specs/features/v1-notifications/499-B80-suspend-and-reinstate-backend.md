---
issue: 499
story: B80
title: "An administrator can suspend and reinstate a member"
platform: backend
status: completed
depends_on: [498, 254]
touches: [backend/src/main/kotlin/com/munserv/members, backend/src/main/kotlin/com/munserv/shared/email, specs/contracts/openapi.json, domain/member.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/members/service/MemberSuspensionService.kt
  - backend/src/main/kotlin/com/munserv/members/api/MemberSuspensionController.kt
  - backend/src/main/kotlin/com/munserv/auth/repository/MemberRepository.kt
  - backend/src/main/kotlin/com/munserv/auth/repository/JpaMemberRepository.kt
  - backend/src/main/kotlin/com/munserv/shared/email/EmailService.kt
  - domain/member.md
  - specs/contracts/openapi.json
tests_added:
  - backend/src/test/kotlin/com/munserv/members/api/MemberSuspensionTest.kt
  - backend/src/test/kotlin/com/munserv/members/service/MemberSuspensionServiceTest.kt
  - backend/src/test/kotlin/com/munserv/shared/email/EmailServiceTest.kt
  - backend/src/test/kotlin/com/munserv/auth/service/AuthServiceTest.kt
---

# B80 · An administrator can suspend and reinstate a member (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/admin-role.md` first. This handoff is complete on its own.

`MemberStatus` already allows both moves and nothing makes them. `SectorScopeService.mayActIn` and `toAdminActor()` come from #254. What happens to a ground admin who is suspended is B84 (#503), split off because this handoff got too long.

## Outcome
A sector administrator can stop a member at once and let them back later, and the member hears both times.

## Acceptance criteria
- [ ] AC1 An administrator whose area holds the member's sector suspends an `active` member with a reason. The member becomes `suspended` and gets one email with the reason.
- [ ] AC2 The same administrator reinstates a `suspended` member, who becomes `active`, gets one email, and logs in with the password from before.
- [ ] AC3 An administrator of another area gets `403` `FORBIDDEN` on both. Nothing changes and no email goes out.
- [ ] AC4 An unknown member gets `404`, and a member in the wrong status `409` `CONFLICT`. An empty reason gets `400`.
- [ ] AC5 When the email cannot be sent, the answer is `502` `EMAIL_NOT_SENT` and nothing has changed.

## Contract
Tag `Admin`. Errors: `{"error": {"code": "…", "message": "…"}}`.
- `suspendMember`: `POST /api/v1/admin/members/{id}/suspend` with `{"reason": "Posted insults in three reports"}`, 1 to 500 characters. `204`.
- `reinstateMember`: `POST /api/v1/admin/members/{id}/reinstate` without a body. `204`.
- Both: `400` `VALIDATION_ERROR`, `401`, `403` `FORBIDDEN`, `404` `NOT_FOUND`, `409` `CONFLICT`, `502` `EMAIL_NOT_SENT`.

The emails, in the form of the other ones. Suspension: the account in the app is suspended, the reason, "You can no longer log in.", and that the member can ask an administrator of the sector. Reinstatement: the account works again with the same password.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/members/api/MemberSuspensionTest.kt` (new; class annotations and mocked `JavaMailSender` of `WebRegistrationApiContractTest`; a new member in each test). One test for each AC. For AC3 take a sector admin of `…0002`, a ward admin outside the ward, a member and nobody at all, and compare the row with a snapshot.
2. `backend/src/main/kotlin/com/munserv/members/service/MemberSuspensionService.kt` (new, `@Transactional`), sealed `SuspensionResult`. Order for `suspend(actor, memberId, reason)`:
   1. Load the member with a row lock (`FOR UPDATE`; use the function of B54 (#452) when it is there).
   2. Check the area, then the status, then the reason.
   3. Save the member with `MemberStatus.Suspended`, and flush.
   4. Send the email last. An `EmailSendException` leaves the function and rolls everything back.
   `reinstate` has the lock, the checks, the status and the email. Test: `MemberSuspensionServiceTest.kt`, the order of the checks and one case per result.
3. `backend/src/main/kotlin/com/munserv/shared/email/EmailService.kt`: `sendSuspendedEmail(toEmail, name, reason)` and `sendReinstatedEmail(toEmail, name)`. Test: `EmailServiceTest`.
4. `backend/src/main/kotlin/com/munserv/members/api/MemberSuspensionController.kt` (new). `/api/v1/admin/**` already needs an administrator. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
5. `domain/member.md`: take out "(story B80)" twice.
6. `backend/src/test/kotlin/com/munserv/auth/service/AuthServiceTest.kt`: a suspended member still cannot log in, and can after `reinstate`.

## Do not
- Do not write a second area check.
- Do not store the reason in a new column. It stands in the email. A text about a person needs a rule for erasure and a retention period.
- Do not check tokens here. B79 (#498) refuses them by the status.
- Do not touch the member's issues, waiting reports or password.
- Do not let a suspended member count as a missing one: the list of members shows them, with their status.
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
  title: Thandi is suspended and reads why
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/suspendMember
  steps:
    - "`python3 scripts/dev-seed.py`"
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select id, status from members where email = ''thandi.nkosi@example.com''"`'
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "admin@ward42.example.com", "password": "admin123"}, copy the accessToken and paste it under Authorize.'
    - 'Open the address above with the id. Send {"reason": ""}, then twice {"reason": "Posted insults in three reports"}.'
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:thandi.nkosi@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
  expect: The answers are 400, 204 and 409, and the email gives the reason.
  covers: [AC1, AC4]
- id: E2
  title: Thandi gets back in with her old password
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/reinstateMember
  steps:
    - 'Try to log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin with {"email": "thandi.nkosi@example.com", "password": "Member456"}.'
    - Open the address above with the id from E1 and run it.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:thandi.nkosi@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Log in as Thandi again.
  expect: The first login is refused, the email says that the account works again, and the second login works.
  covers: [AC2]
- id: E3
  title: An administrator of another sector is refused
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/suspendMember
  steps:
    - Log in to the portal as the pod chief and create a sector admin for the other sector, with the email eva.test@example.com.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:eva.test@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Log in to the portal as eva.test@example.com, choose a password, and finish the profile.
    - Take a token for her at http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and paste it under Authorize.
    - 'Open the address above and suspend 550e8400-e29b-41d4-a716-446655440010 with {"reason": "Checking"}.'
  expect: The answer is 403 with FORBIDDEN, and John can still log in.
  covers: [AC3]
```
