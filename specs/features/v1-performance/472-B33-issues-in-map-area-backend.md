---
issue: 472
story: B33
title: "The issues inside a map area can be read"
platform: backend
status: pending
depends_on: [470]
touches: [backend/src/main/kotlin/com/munserv/issues, backend/src/main/resources/db/migration, specs/contracts/openapi.json]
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

# B33 · The issues inside a map area can be read (Backend)

Read `domain/README.md` and `domain/issue.md` (the map area) first. This handoff is complete on its own.

B31 (#470) gives `IssueListRepository`, `IssueListFilter` and the query that joins the thumbnail. W39 (#478) and M27 (#479) call this route.

Measured on 20,000 issues: the area query below reads one small map area in 0.4 ms. The index that exists, `idx_issues_location`, is on `geography`. On a globe the side of a box is curved, so a `geography` box can miss points near its edge. Step 2 adds an index on flat coordinates, which matches the screen exactly.

## Outcome
The portal and the app can ask for the issues in the part of the map that is on the screen.

## Acceptance criteria
- [ ] AC1 `GET /issues/map` with `west`, `south`, `east` and `north` answers the issues inside that map area, hottest first, at most 500. `total` says how many there are.
- [ ] AC2 Without the four sides it answers the hottest 500 of all issues. `sectorId`, `state` and `type` filter as in `GET /issues`.
- [ ] AC3 One to three sides, a side out of range, a west side not west of the east side or a south side not south of the north side gets `400`. A call without a token gets `401`.
- [ ] AC4 The query finds the issues through a GIST index, and a test reads that from the query plan.
- [ ] AC5 `openapi.json` describes the operation, and lint and tests pass.

## Contract
New in `openapi.json`: `GET /api/v1/issues/map`, operation `listIssuesOnMap`, tag `Issues`, bearer token.

| Parameter | Type | Rule |
|---|---|---|
| `west`, `east` | number | -180 to 180, `west` smaller than `east` |
| `south`, `north` | number | -90 to 90, `south` smaller than `north` |
| `sectorId`, `state`, `type` | string | Optional, as in `GET /issues` |

All four sides, or none. `200` answers `IssueMapResponse`; an item is an `IssueSummaryResponse`:
```json
{"items": [{"id": "…", "type": "pothole", "state": "reported", "location": {"latitude": -26.13, "longitude": 27.98}, "heat": 90, "thumbnailUrl": null, "createdAt": "…"}], "total": 812}
```
`400` answers `{"error": {"code": "VALIDATION_ERROR", "message": "…"}}`; use the code that `GlobalExceptionHandler` uses for a wrong parameter. `401` as on the other routes.

## Steps
1. `issues/domain/MapArea.kt` (new): `data class MapArea(west, south, east, north)` with `MapArea.of(west: Double?, south: Double?, east: Double?, north: Double?): MapAreaResult`. The sealed result is `Whole` for no sides, `Area(area)`, or `Invalid(message)`. `NaN` is out of range. Test: `MapAreaTest`, one case for each rule of the table.
2. A migration with the next free number on master, `V0NN__index_issues_for_map.sql`:
   ```sql
   CREATE INDEX idx_issues_map ON issues USING GIST ((location::geometry)) WHERE deleted_at IS NULL;
   ```
3. `issues/repository/IssueListRepository.kt`: `findOnMap(filter, area: MapArea?, limit: Int): IssueMapRows(rows, total)`. It is the query of `find` with `count(*) OVER ()` as the total, no offset, and for an area this condition, written exactly so, because the index depends on it:
   ```sql
   location::geometry && ST_MakeEnvelope(:west, :south, :east, :north, 4326)
   ```
   Keep `deleted_at IS NULL`. Without it the index is not used. Keep the SQL in one `internal` function, so that the test of step 6 can explain the same text.
4. `issues/service/IssueListService.kt`: `onMap(filter, area)` with `const val MAP_LIMIT = 500`, and the links through `PhotoLinks`. Test: extend `IssueListServiceTest`.
5. `issues/api/IssueMapController.kt` (new): the route and its answer. A file of its own keeps it out of the way of the stories that edit `IssueController`. `Invalid` answers `400`.
6. `backend/src/test/kotlin/com/munserv/issues/api/IssueMapTest.kt` (new; class annotations of `IssuesApiContractTest`). Insert issues with JDBC and remove them in `@AfterEach`:
   - inside, outside and exactly on each side of an area (a side counts as inside); 501 issues in one area give 500 items and `total` 501, hottest first;
   - no sides; each filter; one, two and three sides; a side out of range; no token;
   - the plan: in one transaction, `SET LOCAL enable_seqscan = off` and `EXPLAIN` of the function's SQL names `idx_issues_map`.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not use `ST_Within`, `ST_DWithin` or a cast to `geography` in the condition. They do not use this index, or they move the edge.
- Do not drop `idx_issues_location`.
- Do not page this answer. A map shows one set of markers, and `total` says when the limit cut it.
- Do not call the area a sector, and do not limit it to the caller's sector. `GET /issues` does not either.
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
  title: A map area answers its own issues
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/listIssuesOnMap
  probe:
    - {method: GET, path: "/api/v1/issues/map?west=27.9&south=-26.2&east=28.1&north=-26.0", expect_status: 200, expect_body: [items, total, 550e8400-e29b-41d4-a716-446655440100]}
    - {method: GET, path: "/api/v1/issues/map?west=10&south=10&east=11&north=11", expect_status: 200, expect_body: '"total":0'}
    - {method: GET, path: "/api/v1/issues/map?type=pothole", expect_status: 200, expect_body: [pothole, total]}
  steps:
    - Read the three answers in the automatic evidence.
  expect: The area around Northcliff holds issues, the area far away holds none, and the last answer holds potholes.
  covers: [AC1, AC2]
- id: E2
  title: A wrong map area is refused
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/listIssuesOnMap
  probe:
    - {method: GET, path: "/api/v1/issues/map?west=27.9", expect_status: 400}
    - {method: GET, path: "/api/v1/issues/map?west=28.1&south=-26.2&east=27.9&north=-26.0", expect_status: 400}
  steps:
    - Read the two answers in the automatic evidence.
  expect: Both answers are 400 and say what is wrong with the area.
  covers: [AC3]
```
