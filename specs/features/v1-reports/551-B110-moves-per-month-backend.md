---
issue: 551
story: B110
title: "An area report counts opened, fixed, closed and rejected issues per month"
platform: backend
status: pending
depends_on: [530]
touches: [backend/src/main/kotlin/com/munserv/reports, backend/src/main/kotlin/com/munserv/issues/repository, backend/src/main/kotlin/com/munserv/shared, specs/contracts/openapi.json]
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

# B110 · An area report counts opened, fixed, closed and rejected issues per month (Backend)

Read `domain/README.md`, `domain/area-report.md`, `domain/dashboard.md` (Area) and `domain/issue-state.md` first. This handoff is complete on its own.

The reports pages of the portal are empty; no route answers them. B90 (#529) brings `countMoves`, `COUNTED_ISSUE`, `Area.condition()` and `PodCalendar`. B91 (#530) brings `maySee` and `ownArea`. This is row r01, and the frame that B111 (#552), B114 (#555), B115 (#556) and B116 (#557) build on.

## Outcome
One route gives twelve months of figures for the pod, a ward or a sector, to those who may see it.

## Acceptance criteria
- [ ] AC1 `GET /admin/reports/summary` answers with twelve months, the running month first. Each month has the issues opened, fixed, closed and rejected, counted as `domain/area-report.md` says. A month without any has zeros.
- [ ] AC2 The rules who may see which area are those of the dashboard: without a parameter the caller's own area; `403` outside it, with no figure in the answer; both parameters `400`; an unknown id `404` for a pod role and `403` for the others.
- [ ] AC3 For one area and one month, `fixed` is the same number as on the dashboard and in the monthly message.
- [ ] AC4 The number of SQL statements is the same for 1 issue and for 500, and for 1 month and for 12.

## Contract
`GET /api/v1/admin/reports/summary` (tag `Reports`, `getReportSummary`), optional `wardId` or `sectorId`. `200`:
```json
{"area": {"level": "ward", "id": "…", "name": "Test Ward North"},
 "months": [{"month": "2026-12", "opened": 6, "fixed": 3, "closed": 1, "rejected": 0}]}
```
`level` is `pod`, `ward` or `sector`. Refusals as on `GET /admin/dashboard`: `{"error": {"code": "FORBIDDEN", "message": "This area is outside yours"}}`, `VALIDATION_ERROR`, `NOT_FOUND`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/reports/api/ReportSummaryTest.kt` (new; class annotations of `AreaDashboardTest`, `@Transactional`, a fixed `Clock`; rows with JDBC on fixed dates). Two wards, a sector in each and one without a ward, with numbers that differ:
   - AC1 for the three levels, with an issue fixed twice in one month, one fixed in two months, one opened at 23:59:59 on the last day of a month in `Africa/Johannesburg`, one from thirteen months ago, a deleted one, and a merged one when B93 (#532) is on master.
   - AC2 for the six roles and a support grant. AC3 against `GET /admin/dashboard`. AC4 in the way `AreaDashboardTest` counts statements.
2. `backend/src/main/kotlin/com/munserv/shared/time/PodCalendar.kt`: `fun lastMonths(count: Int): List<YearMonth>`, the running one first. Test: `PodCalendarTest`, over a new year.
3. `backend/src/main/kotlin/com/munserv/issues/repository/IssueCountRepository.kt`: `movesByPeriod(area, states: Set<IssueState>, periods: List<Period>)` and `openedByPeriod(area, periods)`, one statement each. `countMoves` becomes a call of the first with one state and one period, so one query text counts for everybody. Test: `IssueCountRepositoryTest`; the cases of `countMoves` stay.
4. `backend/src/main/kotlin/com/munserv/shared/security/AreaChoice.kt` (new): one function that turns the actor and the two parameters into a sealed `Allowed(area, name)`, `Outside`, `Unknown` or `BothGiven`. B91 wrote these rules for the dashboard; move them here and let `AdminController` use them. Test: `AreaChoiceTest`. The tests of the dashboard stay as they are.
5. `backend/src/main/kotlin/com/munserv/reports/domain/AreaSummary.kt`, `reports/service/AreaReportService.kt`, `reports/api/AreaReportController.kt` and `AreaReportResponse.kt` (new): the controller only maps. Twelve months is a named constant. Test: `AreaReportServiceTest`.
6. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `domain/area-report.md` and `domain/language.yaml`: the real names in place of the announcement.

## Do not
- Do not count by `issues.state` or `issues.updated_at`.
- Do not write a second rule about who may see an area.
- Do not move `GET /admin/reports/heat` or change its answer.
- Do not write `NOW()` or `CURRENT_DATE` in a query. Every time comes from the `Clock`, or no test can stand on a fixed day.
- When a test that `specs/requirements/exits.yaml` names (M4-2 or M9-2) fails because it does not know the new route, do not edit that test. Commit the rest and end with `BLOCKED: <the test> does not know <the route>`.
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
  title: The sector admin gets twelve months of the own sector
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportSummary
  probe: {method: GET, path: /api/v1/admin/reports/summary, expect_status: 200, expect_body: ['"level":"sector"', months, opened, fixed, closed, rejected]}
  steps:
    - Take a token for the sector admin and paste it under Authorize.
    - Open the address above and run it with both fields empty.
  expect: The answer is 200, names Ward 42 - Northcliff and has twelve months with four numbers each.
  covers: [AC1, AC2]
- id: E2
  title: Another sector is refused
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportSummary
  probe: {method: GET, path: "/api/v1/admin/reports/summary?sectorId=550e8400-e29b-41d4-a716-446655440002", expect_status: 403, expect_body: FORBIDDEN}
  steps:
    - Do the same with 550e8400-e29b-41d4-a716-446655440002 as sectorId.
  expect: The answer is 403 and has no month in it.
  covers: [AC2]
- id: E3
  title: The report and the dashboard agree
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportSummary
  steps:
    - Run the address above with both fields empty and note fixed of the first month.
    - Run http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard with both fields empty.
  expect: The number at fixedThisMonth is the one that you noted.
  covers: [AC3]
```
