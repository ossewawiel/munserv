---
issue: 555
story: B114
title: "An area report counts members who joined, wait and were suspended"
platform: backend
status: pending
depends_on: [551, 553]
touches: [backend/src/main/kotlin/com/munserv/reports, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B114 · An area report counts members who joined, wait and were suspended (Backend)

Read `domain/README.md`, `domain/area-report.md` and `domain/member.md` first. This handoff is complete on its own.

B112 (#553) writes the member status history, from its migration on. B110 (#551) brings the route.

## Outcome
The summary has the members of each month that the pod knows about, and says nothing about the others.

## Acceptance criteria
- [ ] AC1 Each month of `GET /admin/reports/summary` that ended after the record began has the members who joined, waited and were suspended, counted as `domain/area-report.md` says. The running month always has them.
- [ ] AC2 A month that ended before the record began has no `members` at all. It is not zero.
- [ ] AC3 The members who were there when the record began count as waiting when they waited, and never as joined or suspended in that month.
- [ ] AC4 The answer says since when members are counted. It names no member.

## Contract
`GET /admin/reports/summary`:
```json
{"area": {…}, "membersSince": "2026-12-28T07:15:00Z",
 "months": [{"month": "2026-12", "opened": 6, …, "members": {"joined": 2, "waiting": 1, "suspended": 0}},
            {"month": "2026-11", "opened": 4, …}]}
```
`membersSince` is `pods.member_history_since`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/reports/api/ReportMembersTest.kt` (new; set-up of `ReportSummaryTest`). Empty the table, set `member_history_since` to a day in the middle of a month, and insert rows on fixed dates:
   - AC2: the month before is without the key; the month of the beginning has it.
   - One who joined and was suspended and reinstated in one month; one suspended twice; one whose registration waited over a month end; one who was rejected; one who was erased later. Opening rows of each status.
   - All three levels. The raw answer holds no name and no email.
2. `backend/src/main/kotlin/com/munserv/reports/repository/MemberCountRepository.kt` (new, `NamedParameterJdbcTemplate`): one statement for all periods. Joined: `is_join` with `from_at` in the period. Suspended: `suspended` with `from_at` in the period, without opening rows. Waiting: `pending_approval` with `from_at` before the end, and `to_at` null or not before the end. For the running month the end is now. `Area.condition()` is about `i.sector_id`; give the table that alias or let the function take one. Test: `MemberCountRepositoryTest`.
3. `backend/src/main/kotlin/com/munserv/reports/domain/AreaSummary.kt`: `members: MonthMembers?`, with a comment that says what null means. `reports/service/AreaReportService.kt` decides which months are blank. `reports/api/AreaReportResponse.kt`: both fields. Test: `AreaReportServiceTest`, a month that ends exactly when the record began.
4. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not send zeros or null counts for a blank month. Leave the key out.
- Do not count from `members`. An erased member must stay in the numbers.
- Do not list the members behind a number.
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
  title: The answer says since when members are counted
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportSummary
  probe: {method: GET, path: /api/v1/admin/reports/summary, expect_status: 200, expect_body: [membersSince, joined, waiting, suspended]}
  steps:
    - Take a token for the pod admin and paste it under Authorize.
    - Open the address above and run it with both fields empty.
  expect: The first month has members with three numbers, and membersSince gives a date.
  covers: [AC1, AC4]
- id: E2
  title: Earlier months are blank
  as: pod_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Reports/getReportSummary
  steps:
    - Look in the same answer for a month before the date at membersSince.
  expect: That month has no members at all, and no zero in their place.
  covers: [AC2, AC3]
```
