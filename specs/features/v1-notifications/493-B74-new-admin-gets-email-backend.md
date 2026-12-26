---
issue: 493
story: B74
title: "A new administrator gets the temporary password by email"
platform: backend
status: pending
depends_on: [658]
touches: [backend/src/main/kotlin/com/munserv/admin, backend/src/main/kotlin/com/munserv/pod/service, backend/src/main/kotlin/com/munserv/shared/email, specs/contracts/openapi.json, domain/message.md]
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

# B74 · A new administrator gets the temporary password by email (Backend)

Read `domain/README.md`, `domain/admin-role.md` and `domain/message.md` first. This handoff is complete on its own.

Both routes end in `AdminManagementService.createAdmin`. The welcome message is written one layer higher, in `PodAdministratorService`, so the other route misses it. B46 (#432) and TD338B (#338) edit the same two services.

## Outcome
A new administrator can log in with what stands in their own mailbox.

## Acceptance criteria
- [ ] AC1 Creating an administrator through `POST /pod/administrators` or `POST /admins` sends one email to the new address with the name, the role, the temporary password and the address of the portal.
- [ ] AC2 Both routes leave one `admin_welcome` message in the new administrator's inbox. Today only the first one does.
- [ ] AC3 When the email cannot be sent, both routes answer `502` `EMAIL_NOT_SENT`, and there is no administrator and no message. The same request works once mail works again.
- [ ] AC4 Both answers still carry `temporaryPassword`, because the portal shows its result only with it. B76 (#495) takes it away.

## Contract
No request and no `201` body changes. Both operations get a `502` in the shape that `approveMember` has:
```json
{"error": {"code": "EMAIL_NOT_SENT", "message": "The email could not be sent, so no change was saved. Try again later."}}
```

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/admin/api/NewAdministratorEmailTest.kt` (new; class annotations of `WebRegistrationApiContractTest`, with its mocked `JavaMailSender`; delete the new admins and messages afterwards). Each case runs on both routes:
   - `` `should mail the temporary password that works` ``: read the password from the caught `SimpleMailMessage`, and log in with it.
   - `` `should leave one welcome message` ``.
   - `` `should answer 502 and store nothing when the mail server refuses` ``, then the same request again with working mail: `201`. Use the `try` and `finally` of the test for `approveMember` in `WebRegistrationApiContractTest`.
2. `backend/src/main/kotlin/com/munserv/shared/email/EmailService.kt`: `sendAdminWelcomeEmail(toEmail, displayName, role, tempPassword)`, plain text, built like `sendPodChiefWelcomeEmail`, with `Sector admin` and not `sector_admin`. Test: `EmailServiceTest`.
3. `backend/src/main/kotlin/com/munserv/admin/service/AdminManagementService.kt`, `createAdmin`: after the save, create the `adminWelcome` message and send the email last. An `EmailSendException` leaves the function, so that the transaction rolls back; `GlobalExceptionHandler` makes the `502`. Test: `AdminManagementServiceTest`.
4. `backend/src/main/kotlin/com/munserv/pod/service/PodAdministratorService.kt`: remove the message. When nothing else is left in the class, let the controller call `AdminManagementService` and delete it; TD338B may have added the setup step, and then it stays.
5. `AdminManagementController.kt` and `PodAdministratorController.kt`: `ApiResponse(responseCode = "502", description = "Email not sent; no administrator is created")`. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
6. `domain/message.md`, the line on `admin_welcome`: delete the sentence that begins with "Until story B74".

## Do not
- Do not remove `temporaryPassword` from the answers here. The dialogs would show nothing after a success.
- Do not send the email after the commit or in the background. The administrator who creates the account must hear that it failed.
- Do not write the password to a log or into the message.
- Do not change the email to the pod chief. `BootstrapService` keeps it.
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
  title: A new administrator gets an email that works
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as the pod chief and create a sector admin with the email anna.test@example.com.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:anna.test@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Log out, and log in as anna.test@example.com with the password from the email.
  expect: The email names the role and the portal, and the login asks for a new password.
  covers: [AC1, AC4]
- id: E2
  title: The welcome message is there
  as: none
  services: [db, backend]
  url: http://localhost:3000/messages
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select a.email, m.type from messages m join admins a on a.id = m.recipient_id where a.email = ''anna.test@example.com''"`'
  expect: There is exactly one row, with the type admin_welcome.
  covers: [AC2]
- id: E3
  title: Without mail there is no new administrator
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - "`docker stop munserv-mail`"
    - Create a sector admin with the email ben.test@example.com, then load the page again.
    - "`docker start munserv-mail`"
    - Create the same administrator again.
  expect: The first try shows an error and leaves nobody in the list, and the second one works.
  covers: [AC3]
```
