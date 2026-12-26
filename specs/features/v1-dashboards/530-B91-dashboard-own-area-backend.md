---
issue: 530
story: B91
title: "Every administrator gets a dashboard for their own area"
platform: backend
status: pending
depends_on: [529, 433]
touches: [backend/src/main/kotlin/com/munserv/admin, backend/src/main/kotlin/com/munserv/issues/repository, backend/src/main/kotlin/com/munserv/shared/security, specs/contracts/openapi.json]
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

# B91 · Every administrator gets a dashboard for their own area (Backend)

Read `domain/README.md`, `domain/dashboard.md` and `domain/admin-role.md` first. This handoff is complete on its own.

Today `DashboardService` knows only a sector, and loads every issue of it with its history. The portal asks it only for sector roles, so the others see an empty page (#136).

**Look first**: when `specs/requirements/exits.yaml` is on master, read its row `M9-3`. This story rewrites `DashboardServiceTest` and changes who may ask for what in `AdminControllerTest`. If the row names a test that you would have to change or delete, change nothing and end with `BLOCKED: exit M9-3 names <the test>`.

## Outcome
All six roles get figures for their own pod, ward or sector from one route.

## Acceptance criteria
- [ ] AC1 Without a parameter, `GET /admin/dashboard` answers for the caller's own area: the pod for a pod role and a support grant, the ward for a ward role, the sector for a sector role.
- [ ] AC2 With `wardId` or `sectorId` it answers for that ward or sector when the caller may see it. If not, the answer is `403` and holds no figure. Both together answer `400`. An id that does not exist answers `404` to a pod role and `403` to the others.
- [ ] AC3 The answer holds the open issues by state and by type, reported this week, fixed this month and the average days to fix, for all three levels, counted as `domain/dashboard.md` says.
- [ ] AC4 The number of SQL statements is the same for 1 issue and for 500.

## Contract
`GET /api/v1/admin/dashboard` (`getAdminDashboard`), with the optional parameters `wardId` and `sectorId`. `200`:
```json
{"area": {"level": "ward", "id": "…", "name": "Test Ward North"},
 "fixedThisMonth": 3,
 "stats": {"totalOpen": 4, "byState": {"reported": 2, "confirmed": 1, "in_progress": 1}, "byType": {"pothole": 1, "water_leak": 3}, "avgResolutionDays": 9.0, "reportedThisWeek": 2}}
```
`level` is `pod`, `ward` or `sector`. `area` replaces `sectorId` and `sectorName`, which no client reads. `byState` and `byType` now hold open issues only. `avgResolutionDays` is left out when nothing was fixed in 90 days. Refusals: `{"error": {"code": "FORBIDDEN", "message": "This area is outside yours"}}`, `VALIDATION_ERROR`, `NOT_FOUND`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/admin/api/AreaDashboardTest.kt` (new; class annotations of `AdminManagementWardScopeTest`, `@Transactional`; rows with JDBC). Two wards, two sectors in the first, one in the second, one without a ward, and issues whose numbers differ in each:
   - AC1 for all six roles and a support grant; AC2 for each role with its own area, one below it, a neighbour, the area above it, both parameters and an unknown id. A refusal holds only `error`.
   - AC3 for each level, with an issue fixed twice, one fixed 91 days ago, one reported 8 days ago and a deleted one.
   - AC4 with `SqlRecorder` when B31 (#470) is on master, else with Hibernate's and the data source's own count of statements.
2. `backend/src/main/kotlin/com/munserv/shared/security/SectorScopeService.kt` (from #254): add `fun maySee(actor: AdminActor, area: Area): Boolean` and `fun ownArea(actor: AdminActor): Area?`. A sector goes through `mayActIn`. A ward: its own ward role, or a pod role. The pod: a pod role or a grant. Test: `SectorScopeServiceTest`, every role with every level.
3. `backend/src/main/kotlin/com/munserv/issues/repository/IssueCountRepository.kt` (from B90 (#529)): add `openByState(area)`, `openByType(area)`, `countReportedSince(area, since)` and `averageDaysToFix(area, since)`. All use `COUNTED_ISSUE` and `Area.condition()`. The average, in SQL: for each issue the first `reported` and the last `fixed` at or after `since`; leave out an issue whose fix is earlier; mean in days, `round(…::numeric, 1)`. Move the cases of `ResolutionTimeTest` to `IssueCountRepositoryTest`.
4. `backend/src/main/kotlin/com/munserv/admin/domain/DashboardStats.kt` and `admin/service/DashboardService.kt`: the new shape, from the repositories above and the name of the area. Rewrite `DashboardServiceTest`. **Keep the file name and the text** `avgResolutionDays = avgResolutionDays,` in `DashboardService.kt`: the check of exit M9-3 replaces it.
5. `backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt` and `AdminResponse.kt`: both parameters optional, `toAdminActor()`, the answers of the contract. Replace the check of B47 (#433) on this route by `maySee`; the heat report keeps its own. Update the tests in `AdminControllerTest` that read `sectorId`, `sectorName` or a `404`.
6. Delete what has no caller now. Look at `ResolutionTime`, `IssueService.getStateHistories` and `IssueRepository.findBySectorId`.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `domain/dashboard.md`: take the sentence about B90 and B91 out of the code names.

## Do not
- Do not add a second dashboard route, and do not open `/pod/dashboard` to more roles. One route holds the rule for all.
- Do not put `fixedThisMonth` into `stats`. A test of exit M9-3 builds that object, and nobody may edit it.
- Do not turn a refusal into the caller's own area. A wrong link must say `403`.
- Do not answer `404` to a ward or sector role. That would tell them which ids exist.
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
  title: The sector admin gets the sector without asking for it
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  probe: {method: GET, path: /api/v1/admin/dashboard, expect_status: 200, expect_body: ['"level":"sector"', fixedThisMonth, byState, byType, reportedThisWeek]}
  steps:
    - Take a token for the sector admin and paste it under Authorize.
    - Open the address above and run it with both fields empty.
  expect: The answer is 200 and names the sector Ward 42 - Northcliff.
  covers: [AC1, AC3]
- id: E2
  title: The pod admin gets the pod
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  probe: {method: GET, path: /api/v1/admin/dashboard, expect_status: 200, expect_body: ['"level":"pod"', avgResolutionDays]}
  steps:
    - Do the same as in E1 with a token for the pod admin.
  expect: The answer is 200 for the whole pod, with a number at avgResolutionDays.
  covers: [AC1, AC3]
- id: E3
  title: The ward admin is refused outside the ward
  as: ward_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  probe:
    - {method: GET, path: /api/v1/admin/dashboard, expect_status: 200, expect_body: '"level":"ward"'}
    - {method: GET, path: "/api/v1/admin/dashboard?sectorId=550e8400-e29b-41d4-a716-446655440002", expect_status: 403, expect_body: FORBIDDEN}
  steps:
    - Take a token for the ward admin and run the address above with both fields empty.
    - Run it again with sectorId 550e8400-e29b-41d4-a716-446655440002.
  expect: The first answer is 200 for Test Ward North, and the second is 403 without any figure.
  covers: [AC1, AC2]
```
