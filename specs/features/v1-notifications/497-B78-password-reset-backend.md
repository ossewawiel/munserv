---
issue: 497
story: B78
title: "A forgotten password can be reset by email"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/auth, backend/src/main/kotlin/com/munserv/shared/email, backend/src/main/kotlin/com/munserv/shared/config, backend/src/main/resources/db/migration, specs/contracts/openapi.json, domain/password-reset.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B78 · A forgotten password can be reset by email (Backend)

Read `domain/README.md`, `domain/password-reset.md` and `domain/personal-data.md` first. This handoff is complete on its own.

Nothing exists yet. The limit per address of B18 (#397) covers every route under `/api/v1/auth/`, but counts only a `401` per account, and this route never gives one. So the three emails an hour are counted here.

## Outcome
A person who is logged out gets back in with nothing but their mailbox.

## Acceptance criteria
- [ ] AC1 An active member or an administrator who asks for a reset gets one email with a link to the portal. When both have the address, each account gets its own email, which says which account it is for.
- [ ] AC2 An unknown address, and one of a waiting, suspended or deleted member or of the super user, gets the same status and the same body, and no email. The answer does not wait for the email.
- [ ] AC3 With the token of the link a person sets a new password once, within 60 minutes. After that the old password is refused and the new one works. A used, expired or unknown token gets `400` `INVALID_RESET_TOKEN` and changes nothing, and one use ends every other link of that account.
- [ ] AC4 A password that breaks the rules gets `400` `VALIDATION_ERROR` with the rules it breaks, and the link still works.
- [ ] AC5 The fourth request for one account within an hour sends no email, and gets the same answer.
- [ ] AC6 The database holds only a hash of the token. No log line holds a token, a link or an address.
- [ ] AC7 An administrator whose onboarding is `pending` goes on to `password_changed`, and a member no longer has to change a temporary password.

## Contract
Tag `Authentication`, both without a login.
- `requestPasswordReset`: `POST /api/v1/auth/password-reset` with `{"email": "…"}`. Always `202` `{"message": "If this address has an account, an email is on its way."}`; `400` `VALIDATION_ERROR` only for a text that is no address.
- `confirmPasswordReset`: `POST /api/v1/auth/password-reset/confirm` with `{"token": "…", "newPassword": "…"}`. `204`, or `400` with `INVALID_RESET_TOKEN` or `VALIDATION_ERROR`. Errors: `{"error": {"code": "…", "message": "…"}}`.

The link: `<munserv.app.admin-portal-url>/reset-password#token=<token>`. What stands after `#` never reaches a server or its log.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/api/PasswordResetTest.kt` (new; class annotations and mocked `JavaMailSender` of `WebRegistrationApiContractTest`; not `@Transactional`, because the email goes out after the commit; wait for it with MockK's `verify(timeout = 5000)`). One test for each AC. For AC2 compare status, body and headers with those of a known address. For AC3 also send two confirmations at once, and see one `204` and one `400`. For AC6 search the table and the log (`OutputCaptureExtension`) for the token.
2. Migration with the next free number, `V0NN__create_password_reset_tokens.sql`: `id`, `member_id` (references `members`, `ON DELETE CASCADE`), `admin_id` (references `admins`, the same), `token_hash CHAR(64) UNIQUE`, `created_at`, `expires_at`, `used_at`, and a `CHECK` that exactly one of the two ids is set.
3. `backend/src/main/kotlin/com/munserv/auth/repository/PasswordResetTokenRepository.kt` (new). Taking a token is one `UPDATE … SET used_at = :now WHERE token_hash = :hash AND used_at IS NULL AND expires_at > :now RETURNING …`, so that two calls cannot both win.
4. `backend/src/main/kotlin/com/munserv/auth/service/PasswordResetService.kt` (new, `@Transactional`), with sealed results:
   - `request(email)`: find both accounts the way the two logins do. Delete rows older than a day. For each account that may get one and has fewer than three rows in the last hour, make 32 bytes with `SecureRandom`, store the SHA-256, and publish an event with the recipient and the link. The event's `toString` holds neither.
   - `confirm(token, newPassword)`: check the rules with `Password.validate` first, then take the token, set the password (`Password.hash` and `mustChange = false` for a member; `AdminRepository.updateWithPassword` for an administrator, with the step in the onboarding), and end the account's other tokens. A member who is no longer `active` gets `INVALID_RESET_TOKEN`.
5. `backend/src/main/kotlin/com/munserv/auth/service/PasswordResetMailer.kt` (new): `@Async` and `@TransactionalEventListener(phase = AFTER_COMMIT)`; put `@EnableAsync` on the application class when it is not there. A failed email is one log line with the account's id. `EmailService.sendPasswordResetEmail(toEmail, name, accountKind, link)`. Test: `EmailServiceTest`.
6. `backend/src/main/kotlin/com/munserv/auth/api/PasswordResetController.kt` (new). `shared/config/SecurityConfig.kt`: both paths in the public list. `ErrorCodes`: `INVALID_RESET_TOKEN`. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the contract and fails, the second passes.
7. The table points to `members`: when `PersonalDataRulesTest` of B54 (#452) is on master, add the rule and the deletion in `MemberErasureRepository`. When it is not, B54 finds the row in `domain/personal-data.md`. `domain/password-reset.md` and `domain/language.yaml`: the names.

## Do not
- Do not say in any answer, delay or status whether an address is known.
- Do not put these routes in `AuthController`. A new `AuthResult` would touch every `when` in it.
- Do not send a code to type in. A short code can be guessed, and a second page in the app would do the same work.
- Do not end open sessions. That needs a new rule for tokens, and is not in v1.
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
  title: John chooses a new password by email
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/requestPasswordReset
  steps:
    - 'Open the address above, press Try it out and send {"email": "john.doe@example.com"}.'
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:john.doe@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Copy the text after token= in the link.
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/confirmPasswordReset and send {"token": "the copied text", "newPassword": "short"}, then twice with Member789.'
    - 'Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin with {"email": "john.doe@example.com", "password": "Member789"}.'
  expect: The answers are 400 with the rules, 204 and 400, and the login works.
  covers: [AC1, AC3, AC4]
- id: E2
  title: An unknown address gets the same answer
  as: none
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/requestPasswordReset
  probe:
    - {method: POST, path: /api/v1/auth/password-reset, body: {email: nobody.here@example.com}, expect_status: 202, expect_body: If this address has an account}
    - {method: POST, path: /api/v1/auth/password-reset, body: {email: chief@munserv.local}, expect_status: 202, expect_body: If this address has an account}
  steps:
    - Send an address that nobody has, then that of the sector chief.
  expect: Both answers are 202 with the same text.
  covers: [AC2]
- id: E3
  title: A new administrator can use a reset in place of the first password
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as the pod chief and create a sector admin with the email dora.test@example.com.
    - Reset the password of dora.test@example.com as in E1, to Dora12345.
    - Log in to the portal as dora.test@example.com with Dora12345.
  expect: The portal asks for the profile and not for a new password.
  covers: [AC7]
```
