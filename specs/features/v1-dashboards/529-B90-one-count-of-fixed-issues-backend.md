---
issue: 529
story: B90
title: "Every dashboard counts fixed issues in the same way"
platform: backend
status: pending
depends_on: [492]
touches: [backend/src/main/kotlin/com/munserv/issues/repository, backend/src/main/kotlin/com/munserv/pod, backend/src/main/kotlin/com/munserv/monthlyreport, backend/src/main/kotlin/com/munserv/shared]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B90 · Every dashboard counts fixed issues in the same way (Backend)

Read `domain/README.md`, `domain/dashboard.md` and `domain/issue-state.md` first. This handoff is complete on its own.

B73 (#492) counts fixed issues for the monthly report, from the state history. `/pod/dashboard` counts something else under the name `resolvedThisMonth`: issues that are `fixed` or `rejected` today and were touched this month. This story moves the count of B73 to a shared place and uses it for both. B91 (#530) and the reports of milestone M10 build on the same class.

## Outcome
"Fixed this month" means one thing in the whole product.

## Acceptance criteria
- [ ] AC1 `resolvedThisMonth` on the three `/pod/dashboard` routes counts the issues that went to `fixed` in the calendar month that runs now, each issue once. A rejected issue is not in it, and an issue that is `closed` or `reopened` by now is.
- [ ] AC2 The month begins and ends at midnight in the pod's time zone.
- [ ] AC3 The monthly report and the three routes ask the same function, so for one area and one month they give one number.
- [ ] AC4 All other figures of the three routes stay as they are.

## Contract
No shape changes. `GET /pod/dashboard`, `/pod/dashboard/wards/{wardId}` and `/pod/dashboard/sectors/{sectorId}` keep every field; `resolvedThisMonth` gets the meaning of AC1.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/pod/api/FixedThisMonthTest.kt` (new; class annotations of `AdminManagementWardScopeTest`, `@Transactional`; the history rows with JDBC). Ask all three routes as the pod chief:
   - `` `should count an issue once when it was fixed twice this month` ``, `` `should count an issue that was fixed and is closed or reopened now` ``.
   - `` `should not count a rejected issue` ``, `` `should not count an issue that was fixed last month` ``.
   - `` `should keep the other figures` ``: compare them with a count made in the test.
2. `backend/src/main/kotlin/com/munserv/shared/types/Area.kt`: move the sealed type `Area` (`Pod`, `Ward`, `Sector`, each with its id) here from `monthlyreport`.
3. `backend/src/main/kotlin/com/munserv/shared/time/PodCalendar.kt` (new, `@Component`; the `Clock` and `munserv.time-zone`): `fun month(month: YearMonth): Period`, `fun thisMonth(): Period`. `Period(from: Instant, to: Instant)` holds `from` and not `to`. Move the month arithmetic of `MonthlyReportService` here. Test: `PodCalendarTest`, both sides of midnight in `Africa/Johannesburg`, and December to January.
4. `backend/src/main/kotlin/com/munserv/issues/repository/IssueCountRepository.kt` (new; interface and `NamedParameterJdbcTemplate` class, as `pod/repository/PodDashboardRepository.kt`): move the query of `FixedIssuesRepository` here as `fun countMoves(area: Area, to: IssueState, period: Period): Int`, and delete that class. Two texts stand in one place each, because later stories change or reuse them:
   - `COUNTED_ISSUE`, the condition for an issue that counts: `i.deleted_at IS NULL`.
   - `fun Area.condition()`, the condition for the sector: `i.sector_id = :areaId`, or `i.sector_id IN (SELECT id FROM sectors WHERE ward_id = :areaId)`, or the same with `pod_id`.
   Test: `IssueCountRepositoryTest`, one case for each level, and an issue without a history row.
5. `monthlyreport/service/MonthlyReportService.kt`: use both. Its tests keep passing; only the way they build the service changes.
6. `pod/repository/PodDashboardRepository.kt`: take `resolved_this_month` out of the three queries and the row classes. `pod/service/PodDashboardService.kt`: fill `resolvedThisMonth` with `countMoves(area, IssueState.Fixed, calendar.thisMonth())`. Update `PodDashboardServiceTest`.
7. `domain/dashboard.md` and `domain/language.yaml`: `com.munserv.shared.types.Area`, and take B90 out of the sentence that announces it.

## Do not
- Do not rename `resolvedThisMonth` on the wire. The portal reads it.
- Do not count by `issues.state` or `issues.updated_at`. Only the state history knows when an issue was fixed.
- Do not add an endpoint or a figure. B91 (#530) does that.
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
  title: A fix counts at once, and a rejection does not
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod chief and note the number at Resolved This Month.
    - Log in as the sector admin, open the street light issue on Doreen and Cross Roads, and change it to Fixed.
    - In the same way, reject the illegal dumping issue on Flora Avenue.
    - Log in as the pod chief again and read the number.
  expect: The number is one higher, not two.
  covers: [AC1]
- id: E2
  title: The pod dashboard answers all its figures
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Dashboard/getPodDashboard
  probe:
    method: GET
    path: /api/v1/pod/dashboard
    expect_status: 200
    expect_body: [totalIssues, openIssues, resolvedThisMonth, pendingIssues, activeAdministrators, totalMembers, activeGroundAdmins, wardCount, sectorCount]
  steps:
    - Take a token for the pod chief and paste it under Authorize.
    - Open the address above and run it.
  expect: The answer is 200 with all nine figures.
  covers: [AC4]
```
