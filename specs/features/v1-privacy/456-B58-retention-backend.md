---
issue: 456
story: B58
title: "Old photos and old finished issues are deleted"
platform: backend
status: pending
depends_on: [255, 409]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/kotlin/com/munserv/photos, backend/src/main/resources/application.yml, infrastructure/CLAUDE.md, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B58 · Old photos and old finished issues are deleted (Backend)

Read `domain/README.md`, `domain/personal-data.md` ("Retention periods"), `domain/issue-state.md` and `domain/photo.md` first. This handoff is complete on its own.

#255 makes every state change write a history row. B27 (#409) brings `PhotoStorageService.delete(fileNames): Boolean`. The periods are a proposal; the responsible party decides, so they are settings.

## Outcome
A job deletes photos and finished issues when their retention period ends, and touches nothing that is still open.

## Acceptance criteria
- [ ] AC1 Photos of an issue that has been `fixed`, `closed` or `rejected` for longer than 12 months are deleted, in the photo store and in the database. The issue stays.
- [ ] AC2 An issue that has been so for longer than 36 months is deleted, with its state history, its verifications and the messages about it.
- [ ] AC3 An issue in any other state is never touched. A reopened issue starts again when it is finished again.
- [ ] AC4 When the photo store cannot be reached, the rows stay and the next run tries again. One issue that fails does not stop the others.
- [ ] AC5 The job is off until the pod turns it on with `RETENTION_CRON`, because what it deletes is gone for good and nobody has confirmed the periods. Both periods are settings; a period of 0 or less stops the start of the backend with a clear message. The log gives counts only.

## Contract
No API change. Settings:

| Setting | Value |
|---|---|
| `munserv.retention.photo-months` | `${RETENTION_PHOTO_MONTHS:12}` |
| `munserv.retention.issue-months` | `${RETENTION_ISSUE_MONTHS:36}`; not shorter than the photo period |
| `munserv.retention.cron` | `${RETENTION_CRON:-}`, in `Africa/Johannesburg`. The default is `-`, which is off; `0 30 2 * * *` runs it every night at 02:30 |

An issue is **finished since** the newest `issue_state_history.changed_at` of the issue. Without a history row it is `issues.updated_at`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/service/RetentionJobTest.kt` (new, with the real database, the photo store of `TestContainersConfig` and a fixed `Clock`). Write the dates with JDBC, and call `run()`.
   - `` `should delete the photos and keep the issue when the photo period is over` ``: one day on both sides, for each of the three states. The bucket has neither the photo nor the thumbnail.
   - `` `should delete the issue with everything about it when the issue period is over` ``.
   - `` `should leave an unfinished issue alone however old it is` ``: each other state, and one that was fixed, reopened, and fixed again last month.
   - `` `should keep the rows when the photo store is down and finish on the next run` ``.
   - `` `should go on with the next issue when one fails` ``.
2. `backend/src/main/kotlin/com/munserv/privacy/config/RetentionProperties.kt` (new; follow `shared/config/CorsProperties.kt`), with the checks in `init`, and the settings in `application.yml`. Turn the job off for tests, so that it never runs beside one: `cron: "-"` in `backend/src/test/resources/application-test.yml`. Test: `RetentionPropertiesTest.kt`.
3. `.../privacy/repository/RetentionRepository.kt` (new, `NamedParameterJdbcTemplate`): `findFinishedBefore(cutoff: Instant, onlyWithPhotos: Boolean, limit: Int): List<IssueId>`, and `deleteIssue(id)`, which deletes the messages with that issue or one of its verifications as related entity, then the issue. The foreign keys take the rest.
4. `.../photos/service/IssuePhotoService.kt`, `deletePhotosForIssue`: files first, then rows, and rows only when the store said yes. Today it deletes the rows whatever the store answers. Test: `IssuePhotoServiceTest`.
5. `.../privacy/service/RetentionJob.kt` (new; follow `support/service/SupportGrantExpiryJob.kt`): `@Scheduled(cron = …, zone = "Africa/Johannesburg")` on `run()`. It takes at most 500 issues for each kind in one run. Each issue has its own transaction, in a second bean so that the annotation works. An issue goes only after its photos are gone. Read the state again under a lock before deleting.
6. `infrastructure/CLAUDE.md`: the three variables; keep the card within 80 lines. `domain/personal-data.md` and `domain/language.yaml`: `RetentionJob`. `domain/photo.md` and `domain/issue.md`: take "(story B58)" out.

## Do not
- Do not count from the day the issue was reported. An issue that takes two years to fix keeps its photos.
- Do not delete the member's row, the consents or the audit log here.
- Do not add a `deleted_at` step. Deleted means gone.
- Do not add a screen or a route for the periods.
- Do not take `closed` as the only finished state. Nothing closes a `fixed` issue by itself today.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: An old photo goes and the issue stays
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin, and open an issue in the state reported that has a photo.
    - Reject the issue, and give a reason.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update issue_state_history set changed_at = changed_at - interval ''13 months'' where issue_id = (select issue_id from issue_state_history order by changed_at desc limit 1)"`'
    - Stop the backend that runs now.
    - "`cd backend && RETENTION_CRON='*/20 * * * * *' SPRING_PROFILES_ACTIVE=local,mailpit ./gradlew bootRun`"
    - Wait one minute, then open the same issue again.
  expect: The issue is still there with its history, and it has no photo any more.
  covers: [AC1]
- id: E2
  title: A very old issue goes completely
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update issue_state_history set changed_at = changed_at - interval ''25 months'' where issue_id = (select issue_id from issue_state_history order by changed_at limit 1)"`'
    - Wait one minute, then look for the issue in the list.
  expect: The issue is not in the list any more, and the other issues are.
  covers: [AC2]
```
