---
issue: 492
story: B73
title: "Each chief gets a monthly report"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/messages, backend/src/main/kotlin/com/munserv/monthlyreport, backend/src/main/resources/application.yml, infrastructure/CLAUDE.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B73 · Each chief gets a monthly report (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/admin-role.md` first. This handoff is complete on its own.

`MessageFactory.monthlyReport` exists and nothing calls it. It addresses a member, which is wrong. `@EnableScheduling` is on; `support/service/SupportGrantExpiryJob.kt` is the example of a job.

## Outcome
A chief opens the inbox at the start of a month and reads how many issues were fixed in the month before.

## Acceptance criteria
- [ ] AC1 In a new month, each pod chief, ward chief and sector chief gets one `monthly_report` message in the portal inbox about the month before. No other administrator and no member gets one.
- [ ] AC2 The message gives the number of issues in the chief's own pod, ward or sector that went to `fixed` in that month. An issue that was fixed twice counts once, and a month without a fix says so.
- [ ] AC3 The month begins and ends in the pod's time zone, which is a setting.
- [ ] AC4 The job runs every day and sends only what is missing. A server that was down on the first day sends the report later, and a second run sends nothing.

## Contract
No route changes. The message: type `monthly_report`, `recipient_type` `admin`, no sender, no related entity, `action_type` `acknowledge`, metadata `{"month": "2026-12", "fixedIssues": 7}`. Title `Monthly report: December 2026`. Body `7 issues were fixed in Ward 42 in December 2026.`, `1 issue was fixed in …`, or `No issues were fixed in …`.

Settings: `munserv.monthly-report.cron: ${MONTHLY_REPORT_CRON:0 0 6 * * *}` and `munserv.time-zone: ${POD_TIME_ZONE:Africa/Johannesburg}`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/monthlyreport/MonthlyReportServiceTest.kt` (new, with the real database; class annotations of `CreateIssueSectorTest` or, when that is not on master, of `IssueAdminEndpointsAccessTest`; a fixed `Clock` passed to the service). Insert the history rows with JDBC.
   - `` `should give each chief the number fixed in their own area` ``: two wards, three sectors, one sector without a ward. The three numbers differ. Compare the whole set of recipients.
   - `` `should count an issue once when it was fixed twice` ``, `` `should say so when nothing was fixed` ``.
   - `` `should cut the month at midnight in the pod's time zone` ``: `2026-11-30T21:59:59Z` is November and `2026-11-30T22:00:00Z` is December.
   - `` `should send only the missing reports when it runs again` ``: delete one of three, run, and find three again. Run once more and find three.
2. `backend/src/main/kotlin/com/munserv/monthlyreport/repository/FixedIssuesRepository.kt` (new, `NamedParameterJdbcTemplate`, as `pod/repository/PodDashboardRepository.kt`): `countFixed(area, from, to)`, with `COUNT(DISTINCT issue_id)` over `issue_state_history` rows with the state `fixed`, joined to `issues` and `sectors`. The area is a small sealed type: `Pod`, `Ward`, `Sector`, each with its id. An archived sector still counts.
3. `backend/src/main/kotlin/com/munserv/monthlyreport/service/MonthlyReportService.kt` (new, `@Transactional`): the month before now in the pod's zone, every live chief (`Admin.isChief`), the ones that already have a `monthly_report` with that `metadata->>'month'` left out, and `MessageService.createMessage` for the rest. The name of the area comes from the pod, ward or sector.
4. `.../messages/service/MessageFactory.kt`, `monthlyReport`: the message of the contract. Test: `MessageFactoryTest`, the three forms of the body.
5. `.../monthlyreport/service/MonthlyReportJob.kt` (new): `@Scheduled(cron = …, zone = …)`, one log line with the number of messages sent. A failure is logged and does not stop the next run.
6. `application.yml`: both settings. `application-test.yml`: the cron `-`, which turns the job off. `infrastructure/CLAUDE.md`, environment variables: one row for both; the card holds at most 80 lines, so shorten another line when it is full.

## Do not
- Do not count issues by their state of today. An issue that is `closed` now was still fixed that month.
- Do not add a table for sent reports. The messages are the record.
- Do not send an email, and do not add more figures. M10 builds the reports.
- Do not run the job only on the first day of the month. The server may be down on that day.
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
  title: A sector chief reads how many issues were fixed
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Stop the backend that runs now.
    - "`cd backend && MONTHLY_REPORT_CRON='*/20 * * * * *' SPRING_PROFILES_ACTIVE=local,mailpit ./gradlew bootRun`"
    - Wait one minute, then log in as the sector chief and open Messages.
  expect: There is exactly one message Monthly report for last month, and it gives a number or says that no issues were fixed.
  covers: [AC1, AC2]
- id: E2
  title: A sector admin gets no report
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Do E1 first, then log in as the sector admin and open Messages.
  expect: There is no message Monthly report.
  covers: [AC1]
```
