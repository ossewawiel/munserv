---
issue: 495
story: B76
title: "No answer of the server carries a temporary password"
platform: backend
status: pending
depends_on: [493, 494, 505]
touches: [backend/src/main/kotlin/com/munserv/admin, backend/src/main/kotlin/com/munserv/pod/api, backend/src/main/kotlin/com/munserv/bootstrap, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B76 · No answer of the server carries a temporary password (Backend)

Read `domain/README.md`, `domain/admin-role.md` and `domain/bootstrap.md` first. This handoff is complete on its own.

Merge this only after W61 (#505) is on master: the dialogs of today show their success page only when the field is there.

## Outcome
A temporary password leaves the server only in the email to its owner.

## Acceptance criteria
- [ ] AC1 The answers of `POST /pod/administrators`, `POST /admins` and `POST /bootstrap/pod-chief` have no field `temporaryPassword`.
- [ ] AC2 The new administrator and the new pod chief still get the email with the temporary password.
- [ ] AC3 A test fails when any answer in `openapi.json` gets a field for a temporary password again.

## Contract
`AdminCreatedResponse` and `CreatePodChiefResponse` lose `temporaryPassword`. All other fields stay.

## Steps
1. `backend/src/test/kotlin/com/munserv/shared/config/OpenApiContractTest.kt`, or a new `NoPasswordInResponsesTest.kt` beside it: walk through the schemas that `200` and `201` answers use, nested ones too, and find no property whose name holds both `password` and `temp`, whatever the capitals. See it fail on two schemas.
2. `backend/src/main/kotlin/com/munserv/admin/service/AdminResult.kt`: `Created(admin)` without the password, so that no controller can pass it on. `admin/api/AdminManagementDto.kt`: `AdminCreatedResponse.from(admin)` without the field. The two controllers follow. Tests: `AdminManagementServiceTest` and `PodAdministratorControllerTest`.
3. `backend/src/main/kotlin/com/munserv/bootstrap/`: `BootstrapResult.PodChiefCreated(admin)` and `CreatePodChiefResponse` in the same way. Test: `BootstrapServiceTest`, which reads the password from the call to the mocked `EmailService`.
4. Descriptions of `201` on the three operations: "The temporary password goes to the new administrator by email." Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
5. Search `scripts/`, `web/src` and `infrastructure/` for `temporaryPassword`. Nothing may still read it.

## Do not
- Do not keep the field as `null` or empty for old clients. There are none.
- Do not change `mustChangePassword` or the request of `change-password`. Those are about a password and hold none.
- Do not merge this before W61 (#505).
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
  title: Creating an administrator shows no password
  as: pod_chief
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Administrators/createAdministrator
  steps:
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "podchief@munserv.local", "password": "podchief123"}, copy the accessToken and paste it under Authorize.'
    - 'Open the address above and send {"email": "carl.test@example.com", "displayName": "Carl Test", "role": "sector_admin", "sectorId": "550e8400-e29b-41d4-a716-446655440001"}.'
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:carl.test@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
  expect: The answer has Carl's id, email and role but no password, and the email has the password.
  covers: [AC1, AC2]
- id: E2
  title: The first pod chief also gets the password only by email
  as: super_user
  services: [db]
  url: http://localhost:3000/login
  steps:
    - "`scripts/fresh-pod.sh up`"
    - Log in as the super user that the script prints, and create a pod chief.
    - Read the email with the command that the script prints.
  expect: The portal says that an email was sent, and only the email shows the password.
  covers: [AC1, AC2]
```
