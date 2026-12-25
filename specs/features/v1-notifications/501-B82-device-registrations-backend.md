---
issue: 501
story: B82
title: "The server knows which phones get push"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/push, backend/src/main/resources/db/migration, specs/contracts/openapi.json, domain/device-registration.md, domain/language.yaml]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B82 · The server knows which phones get push (Backend)

Read `domain/README.md`, `domain/device-registration.md` and `domain/personal-data.md` first. This handoff is complete on its own.

Firebase replaced its registration tokens with installation ids: the app calls `register()` and gets an id of about 22 characters, and the server sends to that id. M46 (#509) calls these routes, and B83 (#502) sends.

## Outcome
The server can list the phones on which a member uses the app now.

## Acceptance criteria
- [ ] AC1 `PUT /members/me/devices/{installationId}` registers the phone for the caller with `204`. Sending it again changes only the time.
- [ ] AC2 `DELETE` on the same route takes it away with `204`, also when it is already gone. Another member's registration stays.
- [ ] AC3 When another member registers the same installation, it belongs to them and no longer to the first one.
- [ ] AC4 A member has at most ten registrations. The eleventh pushes out the one that was sent longest ago.
- [ ] AC5 An installation id that is empty, longer than 200 characters or has other signs than letters, digits, `-` and `_` gets `400`. An administrator's token gets `403`.

## Contract
Tag `Members`, no body in either direction.
- `registerDevice`: `PUT /api/v1/members/me/devices/{installationId}`: `204`, `400` `VALIDATION_ERROR`, `401`, `403`.
- `unregisterDevice`: `DELETE /api/v1/members/me/devices/{installationId}`: the same.

For B83 (#502): `DeviceRegistrationRepository.findInstallationsFor(memberId): List<InstallationId>`, which is empty for a member who is not `active` or whose `push_enabled` is false, and `delete(installationId)`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/push/api/DeviceRegistrationTest.kt` (new; class annotations as in `GroundAdminEndpointsAccessTest`). One test for each AC, with the rows read by JDBC. Two members register the same installation at once: one row stays. Search the log for the installation id with `OutputCaptureExtension`: it is not there.
2. Migration with the next free number, `V0NN__create_device_registrations.sql`: `installation_id VARCHAR(200) PRIMARY KEY`, `member_id UUID NOT NULL REFERENCES members(id) ON DELETE CASCADE`, `created_at`, `updated_at`, and an index on `member_id`.
3. `backend/src/main/kotlin/com/munserv/push/domain/`: `InstallationId` (a value class that checks the form, and whose `toString` shows only `InstallationId(…)`), and `DeviceRegistration`. Test: `InstallationIdTest`.
4. `.../push/repository/DeviceRegistrationRepository.kt` (new): `INSERT … ON CONFLICT (installation_id) DO UPDATE SET member_id = …, updated_at = …`, the removal of everything after the ten newest, a delete by installation and member, and the two functions of the contract. `push_enabled` comes with B81 (#500): when it is not on master yet, leave that condition out; B83 waits for both and checks it.
5. `.../push/service/DeviceRegistrationService.kt` and `.../push/api/DeviceRegistrationController.kt` (new). Refuse a token that is not a member's with `403`. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
6. The table points to `members`: when `PersonalDataRulesTest` of B54 (#452) is on master, add its rule and the deletion in `MemberErasureRepository`; when the export of B56 (#454) is there, add `"devices": [{"installationId": "…", "updatedAt": "…"}]`. When they are not, those stories find the row in `domain/personal-data.md`.
7. `domain/device-registration.md` and `domain/language.yaml`: the names.

## Do not
- Do not send anything to Google here.
- Do not store the model, the system or the language of the phone. Nothing needs them.
- Do not call it a token. A token lets a person in; this only says where to send.
- Do not write an installation id to a log.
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
  title: A phone is registered and taken away
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Members/registerDevice
  probe:
    - {method: PUT, path: /api/v1/members/me/devices/eyeball-check-0000001, expect_status: 204}
    - {method: PUT, path: /api/v1/members/me/devices/eyeball-check-0000001, expect_status: 204}
    - {method: DELETE, path: /api/v1/members/me/devices/eyeball-check-0000001, expect_status: 204}
    - {method: DELETE, path: /api/v1/members/me/devices/eyeball-check-0000001, expect_status: 204}
    - {method: PUT, path: /api/v1/members/me/devices/not.a.valid.id, expect_status: 400, expect_body: VALIDATION_ERROR}
  steps:
    - Log in as John and send the id eyeball-check-0000001 twice.
    - Take it away twice with unregisterDevice.
    - Send the id not.a.valid.id.
  expect: The first four answers are 204, and the last is 400.
  covers: [AC1, AC2, AC5]
- id: E2
  title: An administrator has no phone here
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Members/registerDevice
  probe: {method: PUT, path: /api/v1/members/me/devices/eyeball-check-0000002, expect_status: 403}
  steps:
    - Log in as the sector admin and send the id eyeball-check-0000002.
  expect: The answer is 403.
  covers: [AC5]
```
