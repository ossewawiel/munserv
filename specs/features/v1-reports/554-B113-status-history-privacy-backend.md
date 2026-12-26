---
issue: 554
story: B113
title: "Export and retention cover the member status history"
platform: backend
status: pending
depends_on: [553, 452, 454, 455, 456]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/resources/application.yml, domain]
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

# B113 · Export and retention cover the member status history (Backend)

Read `domain/README.md`, `domain/personal-data.md` and `domain/member.md` first. This handoff is complete on its own.

The table of B112 (#553) says when somebody was accepted or suspended, so it is personal data. Erasure is done: its trigger takes the link away when `ErasureService` (#452) sets the status `deleted`. Export (#454) and retention (#456) do not know the table yet.

## Outcome
The three rules of `domain/personal-data.md` hold for the member status history.

## Acceptance criteria
- [ ] AC1 `data.json` of the member's export lists each status that the member had since the record began, with its beginning and its end.
- [ ] AC2 After an erasure no row of the table points to the member, and the number of rows and their dates are as before, except that the open one has ended.
- [ ] AC3 The retention job deletes a row 13 months after its status ended. A row that has not ended stays, however old it is. The report of the last twelve months gives the same numbers before and after a run.
- [ ] AC4 The period is a setting. Less than 13 months stops the start of the backend with a clear message.

## Contract
`data.json` gets one more key, times in UTC, oldest first. `to` is null for the status of today:
```json
"statusHistory": [{"status": "pending_approval", "from": "2026-12-01T08:00:00Z", "to": "2026-12-02T09:30:00Z"},
                  {"status": "active", "from": "2026-12-02T09:30:00Z", "to": null}]
```
Setting: `munserv.retention.member-status-months: ${RETENTION_MEMBER_STATUS_MONTHS:13}`. It runs with the job that `RETENTION_CRON` turns on.

## Steps
Write step 1 first and see it fail.
1. Extend the tests of the privacy pack, with the real database:
   - `ErasureServiceTest`: a member who was suspended and reinstated. AC2.
   - `MemberExportServiceTest`: the same member, and nothing of a second member.
   - `RetentionJobTest`: a row that ended one day before and one day after the 13 months, one of an erased member, and an open one of five years ago. When B114 (#555) is on master, also the summary before and after.
   - `PersonalDataRulesTest`: the entry with its rules for erasure and export.
2. `backend/src/main/kotlin/com/munserv/privacy/domain/MemberExport.kt` and `privacy/service/MemberExportReader.kt`: the new key.
3. `backend/src/main/kotlin/com/munserv/privacy/config/RetentionProperties.kt` and `application.yml`: the setting, with its check in `init`. Test: `RetentionPropertiesTest`.
4. `backend/src/main/kotlin/com/munserv/privacy/repository/RetentionRepository.kt` and `privacy/service/RetentionJob.kt`: one `DELETE` with the cutoff from the `Clock`, in a transaction of its own. The log gives the number.
5. `domain/personal-data.md` and `domain/member.md`: take "(story B113)" out. `infrastructure/CLAUDE.md`: the variable, beside the other periods; the card holds at most 80 lines.

## Do not
- Do not delete rows on erasure. The figures of past months would change.
- Do not put `is_opening`, `is_join` or the sector into the export. For the first row of an older member, `from` is the day that the record began; the profile has the day of registration.
- Do not turn the job on. The owner does, when the periods are confirmed.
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
  title: The export names each status
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/exportOwnData
  steps:
    - Take a token for the member and paste it under Authorize.
    - Open the address above, run it, and open data.json in the downloaded file.
  expect: Under statusHistory stands one line, active, with a beginning and no end.
  covers: [AC1]
- id: E2
  title: A period that is too short stops the start
  as: none
  services: [db]
  url: http://localhost:8080/actuator/health
  steps:
    - "`cd backend && SPRING_PROFILES_ACTIVE=local RETENTION_MEMBER_STATUS_MONTHS=3 ./gradlew bootRun`"
  expect: The start stops, and the last lines say that the period must be 13 months or more.
  covers: [AC4]
```
