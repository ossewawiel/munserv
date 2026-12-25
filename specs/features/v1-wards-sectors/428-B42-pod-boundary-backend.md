---
issue: 428
story: B42
title: "The pod boundary can be saved and read"
platform: backend
status: pending
depends_on: [427]
touches: [backend/src/main/kotlin/com/munserv/pod, backend/src/main/kotlin/com/munserv/wards, backend/src/main/kotlin/com/munserv/sectors, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B42 · The pod boundary can be saved and read (Backend)

Read `domain/README.md`, `domain/boundary.md` and `domain/pod.md` first. This handoff is complete on its own.

B41 (#427) gives you `Boundary.of`, `BoundaryGeometry`, `Placement.place` and the columns. Use them; write no second rule.

## Outcome
A pod chief can save the pod's outline, and pod administrators can read every outline in one call.

## Acceptance criteria
- [ ] AC1 `GET /pod/boundaries` gives a pod admin or a pod chief the pod's boundary and every ward and sector with its boundary, archived ones marked. Every other role gets `403`.
- [ ] AC2 `PUT /pod/boundary` stores the pod chief's boundary, and the next read returns the same corners in the same order. A pod admin gets `403`.
- [ ] AC3 A boundary that breaks a rule gets `400` with the code `INVALID_BOUNDARY` and the reason, and the old boundary stays.
- [ ] AC4 A pod boundary that leaves an active ward or sector outside gets `409` with the code `BOUNDARY_EXCLUDES` and the names of what falls outside.
- [ ] AC5 `openapi.json` lists both operations.

## Contract
`GET /api/v1/pod/boundaries` (`getPodBoundaries`, tag `Pod Settings`), pod admin or higher:
```json
{"pod": {"id": "550e8400-…0000", "name": "Town pod", "boundary": [{"latitude": -26.17, "longitude": 27.94}]},
 "wards": [{"id": "550e8400-…0030", "name": "Test Ward North", "archived": false, "boundary": []}],
 "sectors": [{"id": "550e8400-…0001", "name": "Ward 42 - Northcliff", "wardId": "550e8400-…0030", "archived": false,
   "center": {"latitude": -26.1367, "longitude": 27.9833}, "boundary": []}]}
```
`boundary` holds the corners in order, with the first not repeated. `boundary` and `wardId` are absent when there is none; the arrays above are shortened. Wards and sectors are ordered by name, archived ones included.

`PUT /api/v1/pod/boundary` (`savePodBoundary`), pod chief only, takes `{"boundary": [{"latitude": …, "longitude": …}]}` and answers `200` with the `pod` object. Errors use `com.munserv.shared.api.ErrorResponse`:
- `400` `INVALID_BOUNDARY`, `details.reason` one of `too_few_corners`, `too_many_corners`, `crosses_itself`, `too_small`.
- `400` `VALIDATION_ERROR` for a missing list or a coordinate outside the earth.
- `409` `BOUNDARY_EXCLUDES`, `details.names` a list of ward and sector names.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/pod/api/PodBoundaryApiTest.kt` (new; class annotations of `AdminManagementWardScopeTest`, `@Transactional`). One test per criterion, with real rows and no mocks: `…0031` is the pod chief, `…0032` the pod admin, `…0033`, `…0034`, `…0021` and `…0020` the roles below. Assert after each refusal that the stored boundary is unchanged. For AC4, set `sectors.boundary` of `…0001` with JDBC. An archived sector outside the outline is no reason to refuse.
2. `pod/domain/Pod.kt` and `pod/repository/PodEntity.kt`: add `boundary: Boundary?`, mapped with `BoundaryGeometry` in both directions. `PodService.updateSettings` saves the whole pod, so a field that `fromDomain` forgets is wiped by a change of name. Test in `PodRepositoryTest`: a renamed pod keeps its boundary.
3. `sectors/`: `Sector.boundary` becomes `Boundary?`, and `Sector` and `SectorEntity` get `archivedAt: Instant?` with `val isArchived`. `wards/`: `Ward` and `WardEntity` get `boundary` and `archivedAt`. Update `SectorTest` and `SectorRepositoryTest`.
4. `WardService.listAllForPod(podId)` and `SectorService.findAllInPod(podId)`: archived ones included, ordered by name. Leave `listForPod` and `findAll` as they are; B43 and B44 change them.
5. `pod/repository/PodRepository.kt`: `fun lock(podId: PodId)`, a `SELECT … FOR UPDATE` on the pod row. Every write of a boundary, a ward or a sector takes it first, so that two saves cannot both pass the check.
6. `pod/service/PodBoundaryService.kt` and `PodBoundaryResult.kt` (new): `getAll(podId)`, `currentBoundary(podId)` and `save(podId, corners)`. `save` locks, checks with `Boundary.of`, then calls `place` with the active wards and sectors as `inside`.
7. `pod/api/PodBoundaryController.kt` and `PodBoundaryDto.kt` (new): `@RequireRole(AdminRole.POD_ADMIN)` on the class and `@RequireRole(AdminRole.POD_CHIEF)` on the `PUT`. Take the pod from `PodIdResolver`, as `WardController` does. The limits in the DTO stop a list of more than 1,000 points before any geometry runs.
8. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `specs/contracts/api.md`: a section `## Boundaries` with the shape and the codes.

## Do not
- Do not use GeoJSON. Its order is longitude first, and every other route here names latitude and longitude.
- Do not let a pod admin save the pod's boundary. Pod settings belong to the pod chief (`domain/pod.md`).
- Do not mark a setup step. TD338B (#338) does that for all steps.
- Do not check a member's or an issue's place against the outline.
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
  title: The pod chief saves the outline of the pod
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Settings/savePodBoundary
  probe:
    - method: PUT
      path: /api/v1/pod/boundary
      body: {boundary: [{latitude: -26.17, longitude: 27.94}, {latitude: -26.17, longitude: 28.06}, {latitude: -26.095, longitude: 28.06}, {latitude: -26.095, longitude: 27.94}]}
      expect_status: 200
    - method: GET
      path: /api/v1/pod/boundaries
      expect_status: 200
      expect_body: ["-26.095", "Test Ward North", "Ward 42 - Northcliff"]
  steps: [Read the two answers in the automatic evidence.]
  expect: The outline that was saved comes back, together with the ward and the sectors.
  covers: [AC1, AC2]
- id: E2
  title: An outline that crosses itself is refused
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Settings/savePodBoundary
  probe:
    method: PUT
    path: /api/v1/pod/boundary
    body: {boundary: [{latitude: -26.17, longitude: 27.94}, {latitude: -26.095, longitude: 28.06}, {latitude: -26.17, longitude: 28.06}, {latitude: -26.095, longitude: 27.94}]}
    expect_status: 400
    expect_body: [INVALID_BOUNDARY, crosses_itself]
  steps: [Read the answer in the automatic evidence.]
  expect: The answer is 400 and says that the outline crosses itself.
  covers: [AC3]
```
