---
issue: 165
story: TD165
title: "Approving a member answers EMAIL_NOT_SENT when the mail server refuses"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared/api, backend/src/main/kotlin/com/munserv/admin/api, backend/src/main/kotlin/com/munserv/bootstrap/api, backend/src/test/kotlin/com/munserv/auth/api, specs/contracts/openapi.json]
ui: false
user_facing: true
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/shared/api/ErrorResponse.kt
  - backend/src/main/kotlin/com/munserv/shared/api/GlobalExceptionHandler.kt
  - backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt
  - backend/src/main/kotlin/com/munserv/bootstrap/api/BootstrapController.kt
  - backend/src/test/kotlin/com/munserv/auth/api/WebRegistrationApiContractTest.kt
  - specs/contracts/openapi.json
tests_added:
  - "WebRegistrationApiContractTest > POST api-v1-admin-members-id-approve should answer 502 and keep the member pending when the mail server refuses"
---

# TD165 · Approving a member answers EMAIL_NOT_SENT when the mail server refuses (Backend)

Read `domain/README.md` (terms: member, pod chief) and `domain/member.md`. This handoff is complete on its own; the evidence is in `165-approval-email-refused-investigation.md`. Title `fix(backend): approval names the mail failure (#165)`; the PR body says `Plan step: none` and `Closes #165`.

## Outcome
An admin whose approval fails because the mail server refused gets an answer that says so, and the member stays pending so the admin can approve again later.

## Acceptance criteria
The issue asks two questions instead of listing criteria. The decision: the approval stays rolled back, because the member has no password without the email.
- [ ] AC1: When the approval email cannot be sent, `POST /api/v1/admin/members/{id}/approve` answers 502 with `error.code` `EMAIL_NOT_SENT`, not 500 `INTERNAL_ERROR`.
- [ ] AC2: After that answer the member is still `pending_approval` with no password, and a later approval succeeds.
- [ ] AC3: `specs/contracts/openapi.json` lists the 502 on `approveMember` and on `createPodChief`, which sends its welcome email the same way.

## Visual (ui stories only)
None.

## Contract
New answer, in the existing shape `com.munserv.shared.api.ErrorResponse`:
```json
{ "error": { "code": "EMAIL_NOT_SENT", "message": "The email could not be sent, so no change was saved. Try again later." } }
```
The 200, 400, 401, 403 and 404 answers do not change.

## Steps
Why: `EmailService.sendEmail` wraps every mail failure in `EmailSendException`. It leaves the `@Transactional` `approveMember`, so Spring rolls back correctly. No handler knows the exception, so `handleGenericException` answers 500. Only the translation is missing.

1. `backend/src/test/kotlin/com/munserv/auth/api/WebRegistrationApiContractTest.kt`: write the failing test first, in the nested class `AdminMemberApproval`. Add an `@Autowired private lateinit var mailSender: JavaMailSender`; `TestEmailConfig` already makes it a relaxed MockK mock. Test `` `POST api-v1-admin-members-id-approve should answer 502 and keep the member pending when the mail server refuses` ``:
   - Arrange: `createPendingMember(...)` with a unique email, `getAdminToken()`, then `every { mailSender.send(any<SimpleMailMessage>()) } throws MailAuthenticationException("Authentication failed")`.
   - Act and assert: the approve call answers `isBadGateway()` and `$.error.code` is `EMAIL_NOT_SENT`. Put this call in `try` and `clearMocks(mailSender)` in `finally`, because the Spring context is shared with other test classes.
   - Then read the member again with `requireNotNull(memberRepository.findById(member.id))`: `status` is `PendingApproval`, `passwordHash` is null.
   - Then approve again with the mail working: `isOk()`.

   Run it. It must fail with status 500 before step 2.
2. `backend/src/main/kotlin/com/munserv/shared/api/ErrorResponse.kt`: add `const val EMAIL_NOT_SENT = "EMAIL_NOT_SENT"` to `ErrorCodes` and a helper `emailNotSentError()` beside `internalError`, with the message from the Contract section. Test: step 1.
3. `backend/src/main/kotlin/com/munserv/shared/api/GlobalExceptionHandler.kt`: above `handleGenericException`, add `@ExceptionHandler(EmailSendException::class) fun handleEmailNotSent(ex: EmailSendException): ResponseEntity<ErrorResponse>`. Log at debug like its neighbours (`EmailService` already logs the error with its cause), then answer `HttpStatus.BAD_GATEWAY` with `emailNotSentError()`. Test: step 1 passes.
4. `backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt`, `approveMember`: add `ApiResponse(responseCode = "502", description = "Approval email not sent; the member stays pending")`. Test: step 6.
5. `backend/src/main/kotlin/com/munserv/bootstrap/api/BootstrapController.kt`, `createPodChief`: add `ApiResponse(responseCode = "502", description = "Welcome email not sent; no Pod Chief is created")`. Test: step 6.
6. Regenerate the contract: `cd backend && ./gradlew test --tests '*OpenApiContractTest*'` fails once and rewrites `specs/contracts/openapi.json`. Check that the diff holds only the two 502 entries, then run it again; it passes.

## Do not
- Do not catch `EmailSendException` inside `approveMember` and return a `RegistrationResult`. A normal return commits the transaction, so the member becomes active with a password nobody received.
- Do not send the email after the commit, in the background or with a retry; that changes the decision above.
- Do not remove the temporary password from the approval answer. `specs/requirements/v1.md` wants that, and milestone M8 owns it.
- Do not use `com.munserv.auth.api.ErrorResponse` (the flat `error`, `message` shape that `AdminController` imports) for the new answer, and do not convert the other answers; that is #246.
- Do not change the web portal, the mail settings or `EmailService`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
test "$(grep -c '"502"' specs/contracts/openapi.json)" -eq 2
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Approval names the mail failure
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/approveMember
  steps:
    - "`docker stop munserv-mail`"
    - >-
      `T=$(curl -s localhost:8080/api/v1/auth/admin/login -H 'Content-Type: application/json' -d '{"email":"admin@ward42.example.com","password":"admin123"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["tokens"]["accessToken"])'); ID=$(curl -s localhost:8080/api/v1/auth/register/web -H 'Content-Type: application/json' -d '{"email":"mail.check.'$(date +%s)'@example.com","firstName":"Mail","surname":"Check","phone":"+27821234599","address":"1 Test Street","latitude":-26.2041,"longitude":28.0473,"sectorId":"550e8400-e29b-41d4-a716-446655440001"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["memberId"])'); curl -s -w ' %{http_code}' -X POST localhost:8080/api/v1/admin/members/$ID/approve -H "Authorization: Bearer $T"`
  expect: The answer contains EMAIL_NOT_SENT and ends with 502.
  covers: [AC1]
- id: E2
  title: The same member can be approved once mail works
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - "`docker start munserv-mail`"
    - Log in as the sector admin and open Members.
    - Find the member Mail Check from E1 and read the status.
    - Click Approve and confirm.
  expect: The member shows Pending Approval before the click and Active after it.
  covers: [AC2]
```
