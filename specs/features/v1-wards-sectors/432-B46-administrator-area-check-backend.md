---
issue: 432
story: B46
title: "No administrator is created for an archived or unknown ward or sector"
platform: backend
status: pending
depends_on: [430]
touches: [backend/src/main/kotlin/com/munserv/admin, backend/src/main/kotlin/com/munserv/wards]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B46 · No administrator is created for an archived or unknown ward or sector (Backend)

Read `domain/README.md`, `domain/admin-role.md`, `domain/ward.md` and `domain/sector.md` first. This handoff is complete on its own.

Both routes for a new administrator end in `AdminManagementService.createAdmin`. It never looks up the ward or the sector, so an unknown id reaches the database and the caller gets `500`.

## Outcome
Nobody gets an account for a ward or a sector that is archived or does not exist.

## Acceptance criteria
- [ ] AC1 Creating an administrator for an archived ward or sector gets `400`, names the ward or sector, and stores nothing.
- [ ] AC2 An unknown ward or sector gets the same `400` where it gives `500` today.
- [ ] AC3 Both rules hold on `POST /pod/administrators` and `POST /admins`.
- [ ] AC4 Administrators of an archived ward or sector keep their account and can still log in.

## Contract
No route or request changes. `POST /pod/administrators` and `POST /admins` answer with the `400` that they give for other invalid input today. The message is `Ward "Ward 42" is archived`, `Sector "Northcliff" is archived`, `Ward not found` or `Sector not found`.

## Steps
1. `backend/src/test/kotlin/com/munserv/admin/service/AdminManagementServiceTest.kt`: an archived ward, an archived sector, an unknown ward and an unknown sector each return `AdminResult.ValidationError` and save nothing. An active ward and an active sector still return `Created`.
2. `backend/src/main/kotlin/com/munserv/wards/service/WardService.kt`: `findById(id: WardId): Ward?`, archived ones included. Test: `WardServiceTest`.
3. `backend/src/main/kotlin/com/munserv/admin/service/AdminManagementService.kt`: inject `WardService`. In `createAdmin`, check the ward and the sector after `checkCreationScope`, so that a caller who may not act there still gets today's `403`.
4. `backend/src/test/kotlin/com/munserv/pod/api/AdministratorAreaCheckTest.kt` (new; class annotations of `AdminManagementWardScopeTest`, `@Transactional`): the four cases on both routes with real rows, each with the count of `admins` and `messages` before and after. Also: an administrator of a sector that is archived afterwards can still log in.

## Do not
- Do not check in the controllers. There are two, and one service.
- Do not remove or disable the administrators of an archived ward or sector.
- Do not change `updateAdmin`. It cannot move an administrator to another ward or sector.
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
  title: An unknown sector is refused on the pod's own route
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Administrators/createAdministrator
  probe:
    method: POST
    path: /api/v1/pod/administrators
    body: {email: eyeball@example.com, displayName: Eyeball Admin, role: sector_admin, sectorId: 00000000-0000-4000-8000-000000000000}
    expect_status: 400
    expect_body: Sector not found
  steps: [Read the answer in the automatic evidence.]
  expect: The answer is 400 and says that the sector was not found.
  covers: [AC2, AC3]
- id: E2
  title: An unknown sector is refused on the general route
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin%20Management/createAdmin
  probe:
    method: POST
    path: /api/v1/admins
    body: {email: eyeball@example.com, displayName: Eyeball Admin, role: sector_admin, sectorId: 00000000-0000-4000-8000-000000000000}
    expect_status: 400
    expect_body: Sector not found
  steps: [Read the answer in the automatic evidence.]
  expect: The answer is 400 and says that the sector was not found.
  covers: [AC2, AC3]
```
