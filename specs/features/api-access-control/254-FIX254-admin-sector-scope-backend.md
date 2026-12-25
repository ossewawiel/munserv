---
issue: 254
story: FIX254
title: "Admins act only on issues in their own area"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared/security, backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/verification, backend/src/main/kotlin/com/munserv/photos, specs/contracts/openapi.json, domain/admin-role.md]
ui: false
user_facing: true
eyeball_exempt: [AC4, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/shared/security/AdminActor.kt
  - backend/src/main/kotlin/com/munserv/shared/security/SectorScopeService.kt
  - backend/src/main/kotlin/com/munserv/issues/service/IssueService.kt
  - backend/src/main/kotlin/com/munserv/issues/api/IssueController.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/main/kotlin/com/munserv/verification/api/VerificationController.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoActor.kt
  - backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt
  - backend/src/main/kotlin/com/munserv/photos/api/PhotoController.kt
  - specs/contracts/openapi.json
  - domain/admin-role.md
tests_added:
  - backend/src/test/kotlin/com/munserv/issues/api/IssueSectorScopeAccessTest.kt
  - backend/src/test/kotlin/com/munserv/shared/security/SectorScopeServiceTest.kt
---

# #254 · Admins act only on issues in their own area (Backend)

Read `domain/README.md`, `domain/admin-role.md`, `domain/ward.md` and `domain/support-grant.md` first. This handoff is complete on its own. The evidence is in `254-issue-actors-and-records-investigation.md`; read it only if a step surprises you.

## Outcome
An admin who changes an issue, its verifications or its photos outside their sector or ward gets `403`; today every admin in the pod succeeds.

## Acceptance criteria
- [ ] AC1 A `sector_admin` of sector `…0001` gets `403` `FORBIDDEN` for an issue in sector `…0002` from `PATCH /issues/{id}/state`, `POST …/request-verification`, `POST …/override-state`, `POST …/photos` and `DELETE /photos/{photoId}`. The issue, history, verifications, messages and photos stay unchanged.
- [ ] AC2 A `ward_admin` or `ward_chief` gets the same `403` when the issue's sector is in another ward or in no ward.
- [ ] AC3 A sector role in its own sector passes on all five.
- [ ] AC4 A ward role succeeds on all five in a sector of its ward. A pod role and an active support grant succeed in every sector.
- [ ] AC5 The sector check runs before the state and pending checks, so a refused caller learns nothing about the issue's state. A missing issue still answers `404`.
- [ ] AC6 `specs/contracts/openapi.json` describes the new `403` meaning on all five operations.

## Contract
No path, DTO or status code changes. The five operations already list `403`; only its description text changes, so `openapi.json` is regenerated (step 7).

## Steps
Write step 1 first. Run it and see each refusal case fail with `200`, `201` or `204` before you change a `main` file.
1. `backend/src/test/kotlin/com/munserv/issues/api/IssueSectorScopeAccessTest.kt` (new; same class annotations as `IssueAdminEndpointsAccessTest`, not `@Transactional`). Create an issue as member `…0010` in sector `…0001`, then move it with `UPDATE issues SET sector_id = ?`. Do not create it in `…0002` over HTTP: #257 will refuse that. Insert a photo row with JDBC for the delete case. Clean up issues, messages and photos in `@AfterEach`.
   - `` `should answer 403 and change nothing when a sector admin acts on an issue in another sector` `` over the five calls. Take a snapshot of state, history, verifications, messages and photos before, and compare after.
   - `` `should answer 403 and change nothing when a ward role acts on a sector outside the ward` `` for `…0034` and `…0033`: once with the sector in no ward (the seed), once with it in a second ward inserted by the test.
   - `` `should answer 2xx when a ward role acts on a sector in the ward` ``: set `sectors.ward_id` of `…0001` to `…0030`, and restore null in `@AfterEach`. `AdminManagementWardScopeTest` needs it null.
   - `` `should answer 2xx in every sector when the caller is a pod role or a support grant` ``.
2. `backend/src/main/kotlin/com/munserv/shared/security/AdminActor.kt` (new): `sealed interface AdminActor { Administrator(id: AdminId); SupportGrant(id: SupportGrantId) }`, and `fun Authentication?.toAdminActor(): AdminActor?`. It returns `SupportGrant` for `JwtAuthenticationFilter.SUPPORT_GRANT_AUTHORITY`, and null for no authentication or a subject that is not a UUID.
3. `backend/src/main/kotlin/com/munserv/shared/security/SectorScopeService.kt` (new, `@Service`; `AdminRepository`, `SectorService`): `fun mayActIn(actor: AdminActor, sectorId: SectorId): Boolean`.
   - `Administrator`: false when `adminRepository.findById` finds no row. Sector level: `admin.sectorId == sectorId`. Ward level: `admin.wardId` is not null and equals `sectorService.findById(sectorId)?.wardId`. Pod level: true, with the comment `// A deployment holds one pod (#58).`
   - `SupportGrant`: true. A grant names a pod and no sector, and `SupportGrantActivityFilter` has already refused an inactive one.
   Test: `SectorScopeServiceTest.kt` (new), one case per level and side: own and other sector; own ward, other ward, no ward, unknown sector; pod; grant; unknown admin.
4. `issues/service/IssueService.kt`: inject `SectorScopeService`. `updateState` takes `actor: AdminActor` (required, no default). After the issue is loaded and before `canTransitionTo`, return `IssueResult.Unauthorized("Issue is outside your area")` when `mayActIn` is false. Write `changedBy = (actor as? AdminActor.Administrator)?.id`. In `IssueController.updateIssueState`, use `toAdminActor()` (null answers `401`), map `Unauthorized` to `403` `FORBIDDEN`, and delete `toHistoryActor`. Update `IssueServiceTest`: a `SectorScopeService` mock that allows, and `` `should return Unauthorized and save nothing when the issue is outside the actor's area` ``.
5. `verification/service/VerificationService.kt` and `verification/api/VerificationController.kt`: `requestVerification` and `adminOverrideState` take `AdminActor` in place of the unread `MemberId`. Directly after loading the issue, return `VerificationResult.Forbidden("Issue is outside your area")` when `mayActIn` is false. Add one refusal test for each to `VerificationServiceTest`, asserting no save and no message.
6. `photos/`: change `PhotoActor.Admin` to `data class Admin(val actor: AdminActor)`. In `PhotoController.toPhotoActor`, build it from `toAdminActor()`. Move the reporter-or-admin rule from `isReporterOrAdminOf` into `IssuePhotoService`, where an admin passes only when `mayActIn(actor, issue.sectorId)`. Update `PhotoActorTest`, `IssuePhotoServiceTest`, `PhotoControllerTest` and `PhotoAuthorizationTest` (mock `SectorScopeService` there), and add a refusal test for upload and for delete that asserts nothing was stored or deleted.
7. The five `@ApiResponse` `403` texts: say "outside the caller's sector or ward". Then run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
8. `IssueAdminEndpointsAccessTest`, `` `should answer 200 on all three when the token is an admin` ``: put sector `…0001` in ward `…0030` for the two ward ids, and restore null in `@AfterEach`.
9. `domain/admin-role.md`, first invariant: replace the words after the semicolon with "the same scope applies to issues, their verifications and their photos. A support grant acts in every sector of its pod."

## Do not
- Do not put the check in `RoleAuthorizationAspect` or a controller. The issue's sector is known only after the service loads it.
- Do not change `AdminManagementService` or its ward check (#56), and do not add a pod comparison (#58).
- Do not scope `GET` routes, ground admin management, member approval, reports or sector settings. They are listed in the investigation record.
- Do not change what `override-state` allows (#258), and do not edit the seed data.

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
  title: A sector admin is refused on an issue in another sector
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/updateIssueState
  probe:
    - {method: PATCH, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440104/state, body: {state: closed}, expect_status: 403, expect_body: FORBIDDEN}
    - {method: POST, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440104/request-verification, body: {type: fix}, expect_status: 403, expect_body: FORBIDDEN}
    - {method: POST, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440104/override-state, body: {state: closed}, expect_status: 403, expect_body: FORBIDDEN}
    - {method: DELETE, path: /api/v1/photos/550e8400-e29b-41d4-a716-446655440205, expect_status: 403, expect_body: FORBIDDEN}
  steps:
    - Read the four answers in the automatic evidence.
  expect: All four answers are 403 with the code FORBIDDEN, for an issue in Fairlands.
  covers: [AC1, AC5]
- id: E2
  title: A ward admin is refused on a sector outside the ward
  as: ward_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/updateIssueState
  probe: {method: PATCH, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100/state, body: {state: rejected}, expect_status: 403, expect_body: FORBIDDEN}
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer is 403 with the code FORBIDDEN, because the sector is in no ward.
  covers: [AC2]
- id: E3
  title: A sector admin still changes an issue in their own sector
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin.
    - Open an issue in the Reported state.
    - Click Change State, choose Confirmed and save.
  expect: The issue shows Confirmed with a new timeline entry.
  covers: [AC3]
```
