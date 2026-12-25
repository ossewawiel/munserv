---
issue: 496
story: B77
title: "A rejected applicant gets an email"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/auth/service, backend/src/main/kotlin/com/munserv/admin/api, backend/src/main/kotlin/com/munserv/shared/email, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B77 · A rejected applicant gets an email (Backend)

Read `domain/README.md` and `domain/member.md` first. This handoff is complete on its own.

`RegistrationService.rejectMember` deletes the row, so read the name and the address before that. #379 adds the area check to the same function, and B54 (#452) deletes the messages about the person there.

## Outcome
Somebody who will not become a member hears it.

## Acceptance criteria
- [ ] AC1 Rejecting a registration sends one email to that person's address. It says that the registration was not approved and that the details they gave are deleted.
- [ ] AC2 When the email cannot be sent, `DELETE /admin/members/{id}` answers `502` `EMAIL_NOT_SENT` and the registration still waits. The rejection works once mail works again.
- [ ] AC3 A refused rejection, for an unknown member or one who is already active, sends nothing.

## Contract
`rejectMember` keeps `204` and gets a `502`: `{"error": {"code": "EMAIL_NOT_SENT", "message": "The email could not be sent, so no change was saved. Try again later."}}`.

The email, subject `Your registration with <app name>`: greeting with the name, "Your registration was not approved. We have deleted the details you gave us.", "If you think this is a mistake, you can register again:" with `<portal address>/register`, and the closing line of the other emails.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/api/RejectionEmailTest.kt` (new; class annotations and mocked `JavaMailSender` of `WebRegistrationApiContractTest`): the recipient and the text of one email; `502` with the row unchanged when the mail server refuses, and `204` on the next try; no email for an unknown member (`404`) and for an active one (`400`); no email for an administrator of another sector (`403`), when #379 is on master.
2. `backend/src/main/kotlin/com/munserv/shared/email/EmailService.kt`: `sendRegistrationRejectedEmail(toEmail, name)`. Test: `EmailServiceTest`.
3. `backend/src/main/kotlin/com/munserv/auth/service/RegistrationService.kt`, `rejectMember`: delete the row, then send. An `EmailSendException` leaves the function, so that the transaction rolls back. Flush the delete before the email when the repository holds it back, so that a database error does not come after a sent email. Test: `RegistrationServiceTest`: no email on each refusal.
4. `backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt`, `rejectMember`: the `502` in the list of answers. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not add a reason. The portal does not ask for one, and a new field would need a design.
- Do not name the administrator in the email.
- Do not send a `member_rejected` message. The person has no inbox.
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
  title: A rejected person gets an email
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Open http://localhost:3000/register and register Pieter Test with the email pieter.test@example.com.
    - Log in as the sector admin, open Members and reject Pieter Test.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:pieter.test@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
  expect: The email says that the registration was not approved and that the details are deleted.
  covers: [AC1]
- id: E2
  title: Without mail the registration stays
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Register Pieter Test again at http://localhost:3000/register.
    - "`docker stop munserv-mail`"
    - Reject Pieter Test on the Members page, then load the page again.
    - "`docker start munserv-mail`"
    - Reject Pieter Test again.
  expect: Pieter still waits after the first try, and is gone after the second.
  covers: [AC2]
- id: E3
  title: Rejecting nobody answers 404
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/rejectMember
  probe: {method: DELETE, path: /api/v1/admin/members/00000000-0000-0000-0000-000000000000, expect_status: 404}
  steps:
    - Log in as the sector admin and run the address above with the id 00000000-0000-0000-0000-000000000000.
  expect: The answer is 404.
  covers: [AC3]
```
