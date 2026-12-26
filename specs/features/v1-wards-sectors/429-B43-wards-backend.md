---
issue: 429
story: B43
title: "Wards can be created, renamed, drawn and archived"
platform: backend
status: pending
depends_on: [428]
touches: [backend/src/main/kotlin/com/munserv/wards, backend/src/main/resources/db/migration, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B43 · Wards can be created, renamed, drawn and archived (Backend)

Read `domain/README.md`, `domain/ward.md` and `domain/boundary.md` first. This handoff is complete on its own.

B42 (#428) gives you `PodBoundaryService.currentBoundary`, `PodRepository.lock`, `WardService.listAllForPod`, `SectorService.findAllInPod` and the DTO for a list of corners. B41 (#427) gives you `Placement.place`.

## Outcome
A pod admin can create, rename, draw, archive and bring back a ward through the API.

## Acceptance criteria
- [ ] AC1 `POST /pod/wards` creates a ward from a name and an optional boundary, and `PUT /pod/wards/{id}` replaces its name, boundary and archived mark. Both need pod admin or higher; every other role gets `403`.
- [ ] AC2 A name is 2 to 100 characters and unique in the pod whatever its capitals, archived wards included. A taken name gets `409` with the code `NAME_TAKEN`.
- [ ] AC3 A ward boundary outside the pod's boundary gets `409` `BOUNDARY_OUTSIDE`; one that overlaps an active ward gets `409` `BOUNDARY_OVERLAPS` with that ward's name; one that leaves an active sector of the ward outside gets `409` `BOUNDARY_EXCLUDES`.
- [ ] AC4 Archiving a ward that has an active sector gets `409` `WARD_HAS_SECTORS`. An archived ward leaves `GET /pod/wards`, and can be brought back.
- [ ] AC5 Two changes at the same moment cannot leave two active wards that overlap.
- [ ] AC6 `openapi.json` lists both operations.

## Contract
`POST /api/v1/pod/wards` (`createWard`, `201`) and `PUT /api/v1/pod/wards/{wardId}` (`updateWard`, `200`), pod admin or higher. Both answer with the ward as `GET /pod/boundaries` shows it: `{"id", "name", "archived", "boundary"}`.
```json
{"name": "Ward 42", "boundary": [{"latitude": -26.155, "longitude": 27.955}], "archived": false}
```
`POST` takes no `archived`. `PUT` replaces the whole ward: `name` and `archived` are required, and a missing `boundary` means that the ward has none. Errors use `com.munserv.shared.api.ErrorResponse`: `400` `VALIDATION_ERROR` (name), `400` `INVALID_BOUNDARY` with `details.reason`, `404` `NOT_FOUND`, `409` `NAME_TAKEN`, `BOUNDARY_OUTSIDE`, `BOUNDARY_OVERLAPS`, `BOUNDARY_EXCLUDES`, `WARD_HAS_SECTORS`. The last four carry `details.names`; `BOUNDARY_OUTSIDE` names the pod.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/wards/api/WardAdministrationTest.kt` (new; class annotations of `AdminManagementWardScopeTest`, not `@Transactional`; delete what you made in `@AfterEach`). One test per criterion with real rows. After each refusal, compare the row with a snapshot. AC1: every role below pod admin on both routes. AC5: two calls from two threads behind a `CountDownLatch`, each with a ward on the same ground; one gets `201` and the other `409`.
2. `V0NN__ward_names_ignore_case.sql` (the next free number): replace `uq_wards_pod_name` with a unique index on `(pod_id, lower(name))`.
3. `wards/repository/`: `WardEntity` also maps `center`, `created_at` and `updated_at`, and gets `fromDomain`. `WardRepository` gets `findById` and `save`. The centre comes from `BoundaryGeometry.centre`, and is null without a boundary. Test: `WardRepositoryTest`, a round trip with and without a boundary.
4. `wards/service/WardAdministrationService.kt` and `WardResult.kt` (new). In one transaction: lock the pod, trim and check the name (2 to 100 characters), check that it is free, check the boundary, then save.
   - Call `place` only when the boundary changed or the ward comes back. `outer` is the pod's boundary, `neighbours` the other active wards, `inside` the ward's active sectors.
   - Going to archived: refuse with the names of the ward's active sectors. An archived ward skips `place`.
   Test: `WardAdministrationServiceTest.kt`, one case per result, and one that renames a ward without a call to `place`.
5. `WardService.listForPod`: active wards only. The one caller is `listPodWards`. Test: `WardServiceTest`.
6. `wards/api/WardController.kt` and `WardDto.kt`: the two operations. The class already asks for `POD_ADMIN`.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `specs/contracts/api.md`, `## Boundaries`: the two routes and their codes.

## Do not
- Do not add a `DELETE` route. A ward is archived, never deleted (`domain/ward.md`).
- Do not archive the ward's sectors with it. The administrator decides per sector.
- Do not use `pods.uses_wards`. No code reads it; whether a pod has wards shows from its wards.
- Do not catch the database's duplicate key error for a taken name. The lock on the pod row makes the check safe.
- Do not make `WardService` depend on `SectorService`. The new service depends on both, and B44 needs the other direction.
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
  title: A pod admin creates and archives a ward
  as: pod_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Wards/createWard
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and send {"email": "podadmin@munserv.local", "password": "podadmin123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - 'Open the link above and send {"name": "Eyeball ward"}. Copy the id from the answer.'
    - 'Open http://localhost:8080/swagger-ui/index.html#/Wards/updateWard and send {"name": "Eyeball ward", "archived": true} with that id.'
    - Open http://localhost:8080/swagger-ui/index.html#/Wards/listPodWards and press Execute.
  expect: The ward is created, then marked as archived, and the last list does not show it.
  covers: [AC1, AC4]
- id: E2
  title: A name that differs only in capitals is taken
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Wards/createWard
  probe:
    method: POST
    path: /api/v1/pod/wards
    body: {name: TEST WARD NORTH}
    expect_status: 409
    expect_body: NAME_TAKEN
  steps: [Read the answer in the automatic evidence.]
  expect: The answer is 409 with the code NAME_TAKEN.
  covers: [AC2, AC6]
- id: E3
  title: A ward admin may not create a ward
  as: ward_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Wards/createWard
  probe:
    method: POST
    path: /api/v1/pod/wards
    body: {name: Not allowed}
    expect_status: 403
  steps: [Read the answer in the automatic evidence.]
  expect: The answer is 403.
  covers: [AC1]
```
