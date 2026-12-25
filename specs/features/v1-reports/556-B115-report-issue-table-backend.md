---
issue: 556
story: B115
title: "An area report lists the issues with their age, and counts fixes that reopened"
platform: backend
status: pending
depends_on: [551, 470]
touches: [backend/src/main/kotlin/com/munserv/reports, backend/src/main/kotlin/com/munserv/issues/repository, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B115 · An area report lists the issues with their age, and counts fixes that reopened (Backend)

Read `domain/README.md`, `domain/area-report.md` and `domain/issue-state.md` first. This handoff is complete on its own.

B31 (#470) brings `IssueListRepository`, `pageRequestWithin` and `toPagination`, and lists that read one page from the database. B110 (#551) brings `AreaChoice`.

## Outcome
The Issues tab has a route that gives a page of issues and the number of fixes that reopened.

## Acceptance criteria
- [ ] AC1 `GET /admin/reports/issues` gives one page of the issues of the area, the oldest report first, each with type, state, sector, address and age in whole days. The age of a finished issue ends when it was fixed or rejected.
- [ ] AC2 It can be limited to one or more states and to one type. A value that does not exist answers `400`.
- [ ] AC3 The answer has the number of fixes in the last twelve months, and how many of them reopened.
- [ ] AC4 Nothing in the answer says who reported an issue, and the area rules are those of the summary.
- [ ] AC5 A request takes the same number of SQL statements for a page of 1 and of 100, and the database sends at most one page of rows.

## Contract
`GET /api/v1/admin/reports/issues` (tag `Reports`, `getReportIssues`), optional `wardId` or `sectorId`, `state` (can repeat), `type`, `page` (1) and `limit` (20, at most 100). `200`:
```json
{"area": {"level": "pod", "id": "…", "name": "…"}, "fixes": {"total": 14, "reopened": 2},
 "items": [{"id": "…", "type": "pothole", "state": "fixed", "sectorName": "…", "address": "…", "createdAt": "…", "ageDays": 12}],
 "pagination": {"page": 1, "limit": 20, "totalItems": 41, "totalPages": 3}}
```
`address` is left out when there is none. `fixes` does not change with `state`, `type` or the page.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/reports/api/ReportIssuesTest.kt` (new; set-up of `ReportSummaryTest`):
   - Ages: open; fixed; closed after the fix; rejected; fixed, reopened and fixed again (until the last fix); reopened now (still running); finished without a history row (until `updated_at`).
   - Fixes: one issue fixed twice counts two, and one of them reopened. A reopening in this period of a fix from before it counts.
   - Filters, a wrong state, the order with equal times, the last page. Both reporter names searched in the raw answer.
   - AC5 with `SqlRecorder` of #470. The area rules for one role of each level.
2. `backend/src/main/kotlin/com/munserv/reports/repository/ReportIssueRepository.kt` (new, `NamedParameterJdbcTemplate`): count and page as `IssueListRepository` does it, with `COUNTED_ISSUE` and `Area.condition()`. Take the page first, then join the sector and the end of the age. Order `created_at, id`. The age comes from the `Clock`, in whole days. Test: `ReportIssueRepositoryTest`.
3. `backend/src/main/kotlin/com/munserv/issues/repository/IssueCountRepository.kt`: `countFixes(area, period)` and `countReopenedFixes(area, period)`, which count rows and not issues. Say in a comment how they differ from `countMoves`. Test: `IssueCountRepositoryTest`.
4. `backend/src/main/kotlin/com/munserv/reports/domain/ReportIssue.kt`, the service, the controller and the response. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not send a location, a description, a photo or a reporter. The row opens the issue, and that page has them.
- Do not widen `GET /issues`. Its answer goes to members too.
- Do not sort or cut in Kotlin.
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
  title: The list has ages and no reporter
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportIssues
  probe: {method: GET, path: "/api/v1/admin/reports/issues?state=reported&limit=5", expect_status: 200, expect_body: [ageDays, sectorName, reopened, pagination]}
  steps:
    - Take a token for the pod admin and paste it under Authorize.
    - Open the address above, choose the state reported, and run it.
  expect: Every issue is reported, the oldest stands first, and no name of a person is there.
  covers: [AC1, AC2, AC3, AC4]
- id: E2
  title: Another sector and a wrong state are refused
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportIssues
  probe:
    - {method: GET, path: "/api/v1/admin/reports/issues?sectorId=550e8400-e29b-41d4-a716-446655440002", expect_status: 403, expect_body: FORBIDDEN}
    - {method: GET, path: "/api/v1/admin/reports/issues?state=lost", expect_status: 400, expect_body: VALIDATION_ERROR}
  steps:
    - Take a token for the sector admin and paste it under Authorize.
    - Run the address above with 550e8400-e29b-41d4-a716-446655440002 as sectorId, then without it and with the state lost.
  expect: The first answer is 403 and the second 400.
  covers: [AC2, AC4]
```
