---
issue: 552
story: B111
title: "An area report shows what was open when each month ended"
platform: backend
status: pending
depends_on: [551, 255]
touches: [backend/src/main/kotlin/com/munserv/reports, backend/src/main/kotlin/com/munserv/issues/repository, specs/contracts/openapi.json]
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

# B111 · An area report shows what was open when each month ended (Backend)

Read `domain/README.md`, `domain/area-report.md` and `domain/issue-state.md` first. This handoff is complete on its own.

An issue knows only its state of today. What it was on 31 October stands in `issue_state_history`. #255 makes every state change write a row there. B110 (#551) brings the route.

## Outcome
Each month of the summary also says what was open when it ended.

## Acceptance criteria
- [ ] AC1 Each month of `GET /admin/reports/summary` has the number of issues that were open when it ended, by state and by type. Both add up to the total.
- [ ] AC2 An issue counts with the state that it had then, whatever happened later. Until its first row in the state history it counts as `reported`.
- [ ] AC3 The running month shows what is open now, the same numbers as the dashboard.
- [ ] AC4 One SQL statement answers the eleven ended months. With 20,000 issues the route answers within a second.

## Contract
`GET /admin/reports/summary`, one more field for each month:
```json
{"month": "2026-11", "opened": 6, "fixed": 3, "closed": 1, "rejected": 0,
 "openAtEnd": {"total": 4, "byState": {"reported": 3, "in_progress": 1}, "byType": {"pothole": 4}}}
```
A state or type with no issue is left out, as on the dashboard.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/reports/api/ReportOpenAtEndTest.kt` (new; set-up of `ReportSummaryTest`). One issue that is confirmed in one month, fixed in the next, reopened in the third. An issue without history. One reported in the first second of a month. One moved exactly at midnight, which belongs to the new month. A deleted issue. All three levels, and the running month against `GET /admin/dashboard`.
2. `backend/src/main/kotlin/com/munserv/issues/repository/IssueCountRepository.kt`: `openAt(area, moments: List<Instant>)`. Make spans in SQL: each history row, and a row `reported` at `created_at`, lasts until the next one of the same issue (`LEAD(…) OVER (PARTITION BY issue_id ORDER BY changed_at, …)`). An issue is open at a moment when the span over that moment has an open state. The `reported` row at `created_at` comes first when times are equal. Use `COUNTED_ISSUE` and `Area.condition()`. Test: `IssueCountRepositoryTest`.
3. `backend/src/main/kotlin/com/munserv/reports/domain/AreaSummary.kt`, `reports/service/AreaReportService.kt`, `reports/api/AreaReportResponse.kt`: the field. The running month takes `openByState` and `openByType` of B91. Test: `AreaReportServiceTest`.
4. Put 20,000 issues with four moves each into the test database once, by hand, and write the time of the route in the summary. No such test stays.
5. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not store month figures in a table. They follow from the history.
- Do not ask once for each month.
- Do not repair the history of old issues.
- Do not write `NOW()` or `CURRENT_DATE` in a query. Every time comes from the `Clock`, or no test can stand on a fixed day.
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
  title: Each month says what was open
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportSummary
  probe: {method: GET, path: /api/v1/admin/reports/summary, expect_status: 200, expect_body: ['"level":"pod"', openAtEnd, byState, byType]}
  steps:
    - Take a token for the pod admin and paste it under Authorize.
    - Open the address above and run it with both fields empty.
  expect: Every month has openAtEnd, and in each the numbers by state add up to the total.
  covers: [AC1, AC2]
- id: E2
  title: The running month agrees with the dashboard
  as: pod_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportSummary
  steps:
    - Run the address above and note openAtEnd of the first month.
    - Run http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard with both fields empty.
  expect: The dashboard has the same total and the same numbers by state and by type.
  covers: [AC3]
```
