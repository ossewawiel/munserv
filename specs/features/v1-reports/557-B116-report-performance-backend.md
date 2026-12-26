---
issue: 557
story: B116
title: "An area report shows how long issues wait, and compares sectors"
platform: backend
status: pending
depends_on: [551, 430]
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

# B116 · An area report shows how long issues wait, and compares sectors (Backend)

Read `domain/README.md`, `domain/area-report.md`, `domain/issue-state.md` and `domain/sector.md` first. This handoff is complete on its own.

The dashboard has an average from the report to the fix. This story gives the median of each half of the way. B110 (#551) brings `AreaChoice` and the counts, B44 (#430) archived sectors.

## Outcome
The Performance tab has a route with two medians, and a row for each sector.

## Acceptance criteria
- [ ] AC1 `GET /admin/reports/performance` gives the median days from reported to confirmed and from confirmed to fixed over the last twelve months, with the number of issues behind each. The definitions stand in `domain/area-report.md`.
- [ ] AC2 When no issue counts, the median is left out and the number is 0.
- [ ] AC3 For a pod and a ward it also gives each active sector with its open issues, those opened and fixed in the twelve months, and its two medians. A sector's answer has no such list.
- [ ] AC4 The area rules are those of the summary, and the row of a sector has the same figures as that sector's own report.
- [ ] AC5 The number of SQL statements does not depend on the number of sectors or issues.

## Contract
`GET /api/v1/admin/reports/performance` (tag `Reports`, `getReportPerformance`), optional `wardId` or `sectorId`. `200`:
```json
{"area": {"level": "ward", "id": "…", "name": "…"},
 "confirm": {"medianDays": 2.0, "issues": 14}, "fix": {"medianDays": 6.5, "issues": 9},
 "sectors": [{"id": "…", "name": "Ward 42 - Northcliff", "open": 4, "opened": 20, "fixed": 9,
              "confirm": {"medianDays": 1.5, "issues": 8}, "fix": {"issues": 0}}]}
```
Sectors by name. One decimal.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/reports/api/ReportPerformanceTest.kt` (new; set-up of `ReportSummaryTest`):
   - Medians of an odd and of an even number of issues, with one very slow issue. Write each expected number out by hand in a comment.
   - An issue confirmed twice (the first counts), one reopened and fixed again (the last fix counts), one fixed but never confirmed (in neither median), one confirmed before the period and fixed in it, one rejected.
   - A sector with no issue, an archived sector, a sector without a ward: in the pod's list and in no ward's list.
   - AC4: each row against the sector's own answer, on this route and on the summary. AC5 as in `ReportSummaryTest`, with one sector and with five.
2. `backend/src/main/kotlin/com/munserv/reports/repository/PerformanceRepository.kt` (new, `NamedParameterJdbcTemplate`): `percentile_cont(0.5) WITHIN GROUP (ORDER BY …)`, `round(…::numeric, 1)`, `COUNT(*)`. One private query makes the days per issue; the area reads it whole, and the sectors with `GROUP BY sector_id`. The start of the first half is the first `reported` row, else `created_at`. Test: `PerformanceRepositoryTest`.
3. `backend/src/main/kotlin/com/munserv/issues/repository/IssueCountRepository.kt`: the counts of opened, fixed and open by sector, on the query texts that exist. `fixed` is the sum of the twelve months, each issue once a month, as in the summary.
4. `backend/src/main/kotlin/com/munserv/reports/domain/AreaPerformance.kt`, the service, the controller and the response. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not work out a pod's median from the medians of its sectors.
- Do not rank or colour the sectors. The figures speak.
- Do not list wards. The row says sectors side by side.
- Do not change the average of the dashboard.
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
  title: The pod has two medians and its sectors
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportPerformance
  probe: {method: GET, path: /api/v1/admin/reports/performance, expect_status: 200, expect_body: [confirm, fix, medianDays, sectors, Northcliff, Fairlands]}
  steps:
    - Take a token for the pod admin and paste it under Authorize.
    - Open the address above and run it with both fields empty.
  expect: Both halves have a number of issues, and Northcliff and Fairlands each have a row.
  covers: [AC1, AC2, AC3]
- id: E2
  title: A sector has no list and no neighbour
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportPerformance
  probe:
    - {method: GET, path: /api/v1/admin/reports/performance, expect_status: 200, expect_body: '"level":"sector"'}
    - {method: GET, path: "/api/v1/admin/reports/performance?sectorId=550e8400-e29b-41d4-a716-446655440002", expect_status: 403, expect_body: FORBIDDEN}
  steps:
    - Do the same with a token for the sector admin, first with empty fields.
    - Then run it with 550e8400-e29b-41d4-a716-446655440002 as sectorId.
  expect: The first answer has no list of sectors, and the second is 403.
  covers: [AC3, AC4]
```
