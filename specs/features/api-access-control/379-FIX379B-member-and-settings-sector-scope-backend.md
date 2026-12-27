---
issue: 379
story: FIX379B
title: "Admins manage members and sector settings only in their own area"
platform: backend
status: completed
depends_on: [254]
touches: [backend/src/main/kotlin/com/munserv/admin/api, backend/src/main/kotlin/com/munserv/auth, backend/src/main/kotlin/com/munserv/sectors, specs/contracts/openapi.json, domain/admin-role.md]
ui: false
user_facing: true
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt
  - backend/src/main/kotlin/com/munserv/auth/api/AuthController.kt
  - backend/src/main/kotlin/com/munserv/auth/service/RegistrationService.kt
  - backend/src/main/kotlin/com/munserv/sectors/api/SectorSettingsController.kt
  - backend/src/main/kotlin/com/munserv/sectors/service/SectorSettingsResult.kt
  - backend/src/main/kotlin/com/munserv/sectors/service/SectorSettingsService.kt
  - backend/src/test/kotlin/com/munserv/auth/service/RegistrationServiceTest.kt
  - backend/src/test/kotlin/com/munserv/sectors/api/SectorSettingsControllerTest.kt
  - backend/src/test/kotlin/com/munserv/sectors/service/SectorSettingsServiceTest.kt
  - domain/admin-role.md
  - specs/contracts/openapi.json
tests_added:
  - backend/src/test/kotlin/com/munserv/admin/api/MemberAndSettingsSectorScopeTest.kt
  - "RegistrationServiceTest.OutsideTheArea (2)"
  - "SectorSettingsServiceTest.OutsideTheArea (2)"
  - "SectorSettingsControllerTest: 403 outside the admin's area"
---

# #379 · Admins manage members and sector settings only in their own area (Backend)

Read `domain/README.md`, `domain/admin-role.md`, `domain/member.md` and `domain/ward.md` first. This handoff is complete on its own. The evidence is in `379-sector-scope-reporter-and-inbox-investigation.md`; read it only if a step surprises you.

This is one of two handoffs for #379. The other, FIX379, covers ground admin routes and merges second. Write `Refs #379` in the PR body, not `Closes`.

It uses `AdminActor`, `toAdminActor()` and `SectorScopeService.mayActIn(actor, sectorId)` in `com.munserv.shared.security`, all from #254. Do not write a second area check.

## Outcome
A sector admin can no longer read phone numbers and addresses of another sector's members, delete their registrations or change that sector's settings; today all of these succeed.

## Acceptance criteria
- [ ] AC1 A sector role gets `403` `FORBIDDEN` for another sector from `GET /admin/members`, `GET /admin/members/pending-count`, `POST /admin/members/{id}/approve` and `DELETE /admin/members/{id}`. A `sector_chief` gets it from `GET` and `PATCH /sectors/{sectorId}/settings`. The member, the settings row and the mail count stay unchanged, and the answer holds no member data.
- [ ] AC2 A ward role gets the same `403` from all six when the sector is in another ward or in no ward.
- [ ] AC3 Each role keeps today's answers inside its area: a sector role in its sector, a ward role in its ward, a pod role in every sector. A `sector_admin` still gets `403` from both settings routes, because of the role.
- [ ] AC4 The area check runs before the status, validation and sector lookups. A missing member still answers `404`. An unknown sector answers `404` to a pod role on settings, and `403` to every other role.
- [ ] AC5 A support grant with role `sector_chief` still gets `200` from both settings routes, in every sector. `openapi.json` describes the new `403` meaning.

## Contract
No path, request or success body changes. The six operations already list `403`; the text changes. The new `403` uses `com.munserv.shared.api.ErrorResponse`: `{"error": {"code": "FORBIDDEN", "message": "Member is outside your area"}}`, or `Sector is outside your area`.

## Steps
Write step 1 first. Run it and see each refusal case fail with `200`, `204` or a mail before you change a `main` file.
1. `backend/src/test/kotlin/com/munserv/admin/api/MemberAndSettingsSectorScopeTest.kt` (new; the class annotations of `WebRegistrationApiContractTest`, so that its mock mail sender is used, and not `@Transactional`). Save fresh `PendingApproval` members in sectors `…0001` and `…0002`, and delete them in `@AfterEach`.
   - `` `should answer 403 and change nothing when a sector role acts on another sector` ``: `…0020` on the four member calls, `…0021` on the two settings calls. Compare the member row and the `sector_settings` row with a snapshot.
   - `` `should answer 403 and change nothing when a ward role acts outside the ward` ``: `…0034` and `…0033`, with the sector in no ward (the seed).
   - `` `should keep today's answers when the sector is in the caller's area` ``: sector roles in `…0001`; ward roles after `UPDATE sectors SET ward_id = '…0030'` on `…0001`; pod roles `…0032` and `…0031` in `…0002`. Restore `ward_id` to null and the settings row in `@AfterEach`.
   - `` `should answer 404 to a pod role and 403 to a sector chief when the sector does not exist` ``.
   - `` `should answer 200 on settings in every sector when the caller is a support grant` ``. Copy `grantToken` and `@ResourceLock(SeedPodGrantLock.KEY)` from `IssueAdminEndpointsAccessTest`, with role `SECTOR_CHIEF`.
2. `auth/service/RegistrationService.kt`: inject `SectorScopeService`. `approveMember` and `rejectMember` take `actor: AdminActor` first. Directly after the member is loaded, return the new `RegistrationResult.Forbidden(message)` when `mayActIn(actor, member.sectorId)` is false. Add the branch to the exhaustive `when` in `auth/api/AuthController.kt`. Test: `RegistrationServiceTest`, a refusal for each that verifies no save, no delete and no email.
3. `admin/api/AdminController.kt`: inject `SectorScopeService`, and take `@Parameter(hidden = true) authentication: Authentication?` on the four member operations.
   - `getMembers` and `getPendingMemberCount`: check directly after `SectorId.fromString`. The return type of the second becomes `ResponseEntity<*>`.
   - `approveMember` and `rejectMember`: pass the actor, and map `Forbidden` to `403`.
   - Answer with `com.munserv.shared.api.ErrorResponse` through an import alias; the file already imports `com.munserv.auth.api.ErrorResponse`, the flat shape.
4. `sectors/service/SectorSettingsResult.kt`: add `Forbidden(message)`. `SectorSettingsService.kt`: inject `SectorScopeService`. `updateSettings` takes the actor first and checks before `validate()`. Add `getSettingsAs(actor, sectorId)`, annotated `@Transactional`, which checks and then calls `getSettings`. Keep `getSettings(sectorId)` as it is: `VerificationService.triggerAutoVerification` calls it with no admin. Test: `SectorSettingsServiceTest`, a refusal for each that verifies no repository call.
5. `sectors/api/SectorSettingsController.kt`: pass the actor to both, and map `Forbidden` to `403`. `SectorSettingsControllerTest` mocks the service, so change its stubs to the new signatures and add one `403` case.
6. The six `@ApiResponse` `403` texts: say "outside the caller's sector or ward". Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. The `401` and `403` schemas of `getPendingMemberCount` change to a plain object, because of the return type. That is expected.
7. `domain/admin-role.md`, first invariant: add members and sector settings to the list of things the scope applies to.

## Do not
- Do not check the area on `GET /admin/dashboard` or `GET /admin/reports/heat`. Milestones M9 and M10 own them.
- Do not open `/api/v1/admin/**` to support grants. `SecurityConfig` refuses them with `403` today; that is in the investigation record.
- Do not move the member queries out of `AdminController`, and do not convert the flat error bodies (#246).
- Do not change the web portal. It sends only the logged-in admin's own sector.
- Do not touch `GroundAdminService` or `GroundAdminController`; FIX379 does.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A sector admin reads members of their own sector only
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/listMembers
  probe:
    - {method: GET, path: "/api/v1/admin/members?sectorId=550e8400-e29b-41d4-a716-446655440002", expect_status: 403, expect_body: FORBIDDEN}
    - {method: GET, path: "/api/v1/admin/members/pending-count?sectorId=550e8400-e29b-41d4-a716-446655440002", expect_status: 403, expect_body: FORBIDDEN}
    - {method: GET, path: "/api/v1/admin/members?sectorId=550e8400-e29b-41d4-a716-446655440001", expect_status: 200, expect_body: items}
  steps:
    - Read the three answers in the automatic evidence.
  expect: Both calls for Fairlands answer 403, and the call for Northcliff answers 200 with a list.
  covers: [AC1, AC3]
- id: E2
  title: A ward admin cannot approve or reject a member outside the ward
  as: ward_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/approveMember
  probe:
    - {method: POST, path: /api/v1/admin/members/550e8400-e29b-41d4-a716-446655440010/approve, expect_status: 403, expect_body: outside your area}
    - {method: DELETE, path: /api/v1/admin/members/550e8400-e29b-41d4-a716-446655440010, expect_status: 403, expect_body: outside your area}
  steps:
    - Read the two answers in the automatic evidence.
  expect: Both answers are 403 and say the member is outside your area. John Doe still exists.
  covers: [AC2, AC4]
- id: E3
  title: A sector chief changes settings in their own sector only
  as: sector_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Sector%20Settings/updateSectorSettings
  probe:
    - {method: GET, path: /api/v1/sectors/550e8400-e29b-41d4-a716-446655440002/settings, expect_status: 403, expect_body: FORBIDDEN}
    - {method: PATCH, path: /api/v1/sectors/550e8400-e29b-41d4-a716-446655440002/settings, body: {minimumGroundAdmins: 2}, expect_status: 403, expect_body: FORBIDDEN}
    - {method: GET, path: /api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/settings, expect_status: 200, expect_body: minimumGroundAdmins}
  steps:
    - Read the three answers in the automatic evidence.
  expect: Both calls for Fairlands answer 403, and the call for Northcliff answers 200.
  covers: [AC1, AC3]
```
