---
issue: 455
story: B57
title: "A member or an administrator can download a member's data"
platform: backend
status: pending
depends_on: [453, 454]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/kotlin/com/munserv/audit, backend/src/main/resources/db/migration, specs/contracts/openapi.json, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B57 · A member or an administrator can download a member's data (Backend)

Read `domain/README.md`, `domain/personal-data.md` and `domain/audit.md` first. This handoff is complete on its own.

It uses `MemberExportService` of B56 (#454), and `AuditService.logMemberDataAction` and the area check in `MemberErasureService` of B55 (#453).

## Outcome
The export can be downloaded by the member and by an administrator of the area, and the audit log shows each download.

## Acceptance criteria
- [ ] AC1 `GET /members/me/export` gives a member their own ZIP file.
- [ ] AC2 `GET /admin/members/{id}/export` gives it to an administrator of the member's area. Another area, a support grant and a member get `403`; an unknown member `404`; a pending or deleted one `409`.
- [ ] AC3 The answer has the type `application/zip`, a file name with the date and without a name, and `Cache-Control: no-store`. No temporary file stays, also when the caller hangs up.
- [ ] AC4 When the photo store cannot be reached, the answer is `503` with the code `EXPORT_UNAVAILABLE`, not half a file.
- [ ] AC5 Each export writes one audit row `MEMBER_DATA_EXPORTED` with the member's id and no name. `openapi.json` and `domain/` name the routes and the value.

## Contract
Tag `Privacy`. Both answer `200` with `Content-Type: application/zip` and `Content-Disposition: attachment; filename="munserv-export-2026-12-25.zip"`.
- `exportOwnData`: `GET /api/v1/members/me/export`. `401`, `403` for a token that is not a member's, `503`.
- `exportMemberData`: `GET /api/v1/admin/members/{id}/export`. `401`, `403` `FORBIDDEN`, `404` `NOT_FOUND`, `409` `CONFLICT` with `details.status`, `503`.

Errors have the form `{"error": {"code": "EXPORT_UNAVAILABLE", "message": "…"}}`. The date is the date in `Africa/Johannesburg`. The audit actor is as in B55 (#453): type `ADMIN` with an email, or `MEMBER` without one.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/api/ExportApiTest.kt` (new; class annotations of `ErasureApiTest`). One test for each of AC1 to AC5. Open the ZIP from the answer and read `data.json`. For AC2 use the callers of `ErasureApiTest`. For AC3, count the files with the export's prefix in the temporary folder before and after. For AC4, a `@MockkBean` or test configuration whose `PhotoStorageService.read` answers `StorageError`: follow what the photo tests do.
2. `backend/src/main/resources/db/migration/V0NN__audit_member_export.sql` (the next free number): add `MEMBER_DATA_EXPORTED` to `audit_action_type`. `AuditAction`: the same value.
3. `.../privacy/service/MemberDataAccess.kt` (new): take the decision "may this administrator act for this member" out of `MemberErasureService`, and use it in both. Its tests move along.
4. `.../privacy/api/MemberExportController.kt` (new): both routes. Send the file as an `InputStreamResource` over `Files.newInputStream(path, StandardOpenOption.DELETE_ON_CLOSE)`, with its length. Write the audit row before the first byte.
5. `ErrorCodes`: `EXPORT_UNAVAILABLE`. Describe the `200` in the annotations as `application/zip` with a binary schema.
6. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
7. `domain/audit.md` and `domain/language.yaml`, `audit_action`: the new value.

## Do not
- Do not send the export by email, and do not keep it on the server.
- Do not make a link that works without a login.
- Do not add an export of a whole list of members. That is another feature (`specs/requirements/v1.md`, "After v1").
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
  title: John downloads his own data
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/exportOwnData
  steps:
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and press Try it out.
    - 'Send {"email": "john.doe@example.com", "password": "member123"}, copy the accessToken and paste it under Authorize.'
    - Open the address above, run it and press Download file.
    - Open the ZIP file and read data.json.
  expect: The file shows John's name, address, issues and messages, and the folder photos holds pictures of his issues.
  covers: [AC1]
- id: E2
  title: An administrator of the area can, a member cannot
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/exportMemberData
  probe:
    - {method: GET, path: /api/v1/admin/members/550e8400-e29b-41d4-a716-446655440010/export, expect_status: 200, expect_body: data.json}
    - {method: GET, path: /api/v1/admin/members/00000000-0000-0000-0000-000000000000/export, expect_status: 404, expect_body: NOT_FOUND}
  steps:
    - Log in as the sector admin and run the address above with John's id, 550e8400-e29b-41d4-a716-446655440010.
    - Run it with the id 00000000-0000-0000-0000-000000000000.
  expect: The first answer is a ZIP file, the second is 404.
  covers: [AC2]
```
