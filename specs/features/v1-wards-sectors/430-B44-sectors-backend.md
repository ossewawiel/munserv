---
issue: 430
story: B44
title: "Sectors can be created, renamed, moved, drawn and archived"
platform: backend
status: pending
depends_on: [429]
touches: [backend/src/main/kotlin/com/munserv/sectors, backend/src/main/kotlin/com/munserv/pod, backend/src/main/resources/db/migration, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B44 · Sectors can be created, renamed, moved, drawn and archived (Backend)

Read `domain/README.md`, `domain/sector.md` and `domain/boundary.md` first. This handoff is complete on its own.

Follow what B43 (#429) did for wards: `WardAdministrationService`, `WardResult`, the DTO and `WardAdministrationTest`. The order of the checks and the error codes are the same.

## Outcome
A pod admin can create a sector on an empty pod, and a member can choose it when they register.

## Acceptance criteria
- [ ] AC1 `POST /pod/sectors` creates a sector from a name, a boundary and an optional ward, with its centre and its sector settings. It then shows in `GET /sectors`. Every role below pod admin gets `403`.
- [ ] AC2 `PUT /pod/sectors/{id}` replaces the name, ward, boundary and archived mark. Members, issues and administrators of the sector stay in it.
- [ ] AC3 A sector boundary outside the pod's boundary or its ward's boundary gets `409` `BOUNDARY_OUTSIDE`. One that overlaps an active sector gets `409` `BOUNDARY_OVERLAPS` with that sector's name. A gap between sectors is allowed.
- [ ] AC4 A taken name gets `409` `NAME_TAKEN`, and an unknown or archived ward gets `400` `VALIDATION_ERROR`.
- [ ] AC5 An archived sector leaves `GET /sectors` and the ward and sector counts of the dashboards. `GET /sectors/{id}` still answers for it, and its issues still count in the pod's totals. It can be brought back when its boundary is still free.
- [ ] AC6 `openapi.json` lists both operations.

## Contract
`POST /api/v1/pod/sectors` (`createSector`, `201`) and `PUT /api/v1/pod/sectors/{sectorId}` (`updateSector`, `200`), tag `Sectors`, pod admin or higher. Both answer with the sector as `GET /pod/boundaries` shows it: `{"id", "name", "wardId", "archived", "center", "boundary"}`.
```json
{"name": "Northcliff", "wardId": "550e8400-…0030", "archived": false,
 "boundary": [{"latitude": -26.15, "longitude": 27.96}]}
```
`POST` takes no `archived` and needs a `boundary`. `PUT` replaces the whole sector: `name` and `archived` are required, and a missing `wardId` means no ward. A missing `boundary` gets `400` when the sector has one, and is accepted when it has none. Errors use `com.munserv.shared.api.ErrorResponse`: `400` `VALIDATION_ERROR` and `INVALID_BOUNDARY`, `404` `NOT_FOUND`, `409` `NAME_TAKEN`, `BOUNDARY_OUTSIDE` and `BOUNDARY_OVERLAPS`, the last two with `details.names`.

`GET /sectors` keeps its shape and gives active sectors only. `GET /sectors/{id}` does not change.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/sectors/api/SectorAdministrationTest.kt` (new; set up as `WardAdministrationTest`). One test per criterion with real rows. AC1: the new sector has a `sector_settings` row, and every role below pod admin gets `403`. AC2: count the members, issues and administrators of `…0001` before and after a move and a redraw. AC3: two sectors that share a border are accepted, and so is a gap. AC5: archive a sector of your own with one issue, and read the lists, the dashboards and `GET /sectors/{id}`.
2. `V0NN__sector_names_ignore_case.sql` (the next free number): replace `uq_sectors_pod_name` with a unique index on `(pod_id, lower(name))`.
3. `sectors/service/SectorAdministrationService.kt` and `SectorResult.kt` (new). Lock the pod first. `outer` is the pod's boundary, and the ward's when it has one. `neighbours` are the other active sectors. `inside` is empty.
   - Call `place` when the boundary or the ward changed, or when the sector comes back.
   - The ward must exist and be active, also when a sector comes back.
   - The centre comes from `BoundaryGeometry.centre`. Without a boundary, keep the old one.
   - After a create, call `SectorSettingsService.ensureSettingsExist(sectorId)`.
   Test: `SectorAdministrationServiceTest.kt`, one case per result.
4. `SectorService.findAll` becomes `findAllActive`. The one caller is `SectorController.listSectors`. `findById` still finds archived sectors: login in the app and open issues need it. Test: `SectorServiceTest`.
5. `pod/repository/PodDashboardRepository.kt`: `ward_count` and both `sector_count` figures count rows without `archived_at`. The issue and member figures stay as they are. Test: the test of step 1, AC5.
6. `sectors/api/SectorAdministrationController.kt` and `SectorAdministrationDto.kt` (new) at `/api/v1/pod/sectors`, with `@RequireRole(AdminRole.POD_ADMIN)` on the class.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `specs/contracts/api.md`, `## Boundaries`: the two routes, and that `GET /sectors` leaves out archived sectors.

## Do not
- Do not put the write routes in `SectorController`. `GET /sectors` is public, for the registration form.
- Do not move members or issues when the line moves (`domain/boundary.md`).
- Do not stop registration, reports or new administrators in an archived sector here. B45 (#431) and B46 (#432) do that.
- Do not set `ward_id` on the demo sectors in a migration. Several tests need them without a ward; I20 (#440) links them in the demo data.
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
  title: A new sector shows in the public list, and leaves it when archived
  as: pod_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Sectors/createSector
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and send {"email": "podadmin@munserv.local", "password": "podadmin123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - 'Open the link above and send {"name": "Eyeball sector", "boundary": [{"latitude": -26.11, "longitude": 28.045}, {"latitude": -26.11, "longitude": 28.055}, {"latitude": -26.1, "longitude": 28.05}]}. Copy the id.'
    - Open http://localhost:8080/swagger-ui/index.html#/Sectors/listSectors and press Execute.
    - 'Open http://localhost:8080/swagger-ui/index.html#/Sectors/updateSector and send the same body with "archived": true added.'
    - Execute listSectors again, then getSector with the id.
  expect: The sector is in the first list and not in the second, and it still opens by its id.
  covers: [AC1, AC2, AC5]
- id: E2
  title: A sector on ground that is taken is refused
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Sectors/createSector
  probe:
    - method: POST
      path: /api/v1/pod/sectors
      body: {name: Eyeball first, boundary: [{latitude: -26.11, longitude: 28.041}, {latitude: -26.11, longitude: 28.044}, {latitude: -26.1, longitude: 28.044}, {latitude: -26.1, longitude: 28.041}]}
      expect_status: 201
    - method: POST
      path: /api/v1/pod/sectors
      body: {name: Eyeball second, boundary: [{latitude: -26.11, longitude: 28.042}, {latitude: -26.11, longitude: 28.044}, {latitude: -26.1, longitude: 28.044}, {latitude: -26.1, longitude: 28.042}]}
      expect_status: 409
      expect_body: [BOUNDARY_OVERLAPS, Eyeball first]
  steps: [Read the two answers in the automatic evidence.]
  expect: The second sector is refused, and the answer names the first.
  covers: [AC3, AC6]
```
