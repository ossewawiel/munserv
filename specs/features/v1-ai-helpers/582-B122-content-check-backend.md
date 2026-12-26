---
issue: 582
story: B122
title: "An AI helper looks at what each new photo shows"
platform: backend
status: pending
depends_on: [579, 581, 409, 595]
touches: [backend/src/main/kotlin/com/munserv/ai, backend/src/main/kotlin/com/munserv/photos, backend/src/main/resources/db/migration, backend/src/main/resources/ai, backend/src/main/resources/application.yml, specs/contracts/openapi.json, specs/privacy/processors.md, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC4, AC5, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B122 · An AI helper looks at what each new photo shows (Backend)

Read `domain/README.md`, `domain/photo-check.md` and `domain/ai-helper.md` first. This handoff is complete on its own.

B119 (#579) asks and guards the limit, B121 (#581) has a place for the result, B27 (#409) reads a photo from the store. The work waits in a table, so that a restart loses nothing. B124 (#584) uses the same table for another kind of work.

## Outcome
A minute after a report, its photos have been looked at, and the member never waited for it.

## Acceptance criteria
- [ ] AC1 Each photo that the reporter uploads while the helpers are on, or only paused by the limit or a refused key, gets a content check. The check ends with no reason, or with `unrelated`, `other_problem`, `unclear` or `photo_of_screen`, its date and its model. The result of B121 (#581) counts them.
- [ ] AC2 The upload answers before the AI service is asked, and as fast when that service hangs.
- [ ] AC3 A check that fails is tried again after 1, 10 and 60 minutes. Then it stops, and the photo has no content check. When the limit is reached or the key does not work, it waits, for at most 48 hours after the upload, without using up a try.
- [ ] AC4 A server that stops in the middle picks the work up again after the start. Two servers or threads never do the same check at once.
- [ ] AC5 The question holds the picture and the issue type, and nothing else about the report. Text in a picture is named as content in the instructions.
- [ ] AC6 No outcome of a check changes a state, the heat, a photo or a message.

## Contract
No route changes. `check.reasons` can hold the four values, and `check.content` is new for administrators only: `{"checkedAt": "…", "model": "claude-haiku-5-5"}`.

`ai_jobs`: `id`, `kind` (`photo_check`, `duplicate_hint`), `photo_id` with `ON DELETE CASCADE`, `issue_id` with `ON DELETE CASCADE`, `status` (`waiting`, `done`, `gave_up`), `tries`, `next_try_at`, `give_up_at`, dates; unique on kind and target.
`photo_content_checks`: `photo_id` as primary key with `ON DELETE CASCADE`, `reasons`, `model`, `prompt_sha256`, `checked_at`.

Answer schema: `{"shows": string, "reasons": array of the four values}`, both required, no other keys. `shows` is one sentence that makes the model look first; it is thrown away.

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/ai/photocheck/ContentCheckTest.kt` (new, real database and photo store, `FakeClaude`, a `Clock` that the test moves; call the worker by hand): one test for each criterion and each reason. For AC6 compare all rows of `issues`, `issue_state_history`, `issue_photos` and `messages` before and after. A photo by a ground admin and one by an administrator get no job.
2. `backend/src/test/kotlin/com/munserv/ai/photocheck/PhotoCheckAnswerTest.kt` (new, pure): not JSON, an unknown reason, the same reason twice, `unrelated` with `other_problem` (only the first stays), `other_problem` for the type `other` (dropped).
3. The two tables in a migration with the next free number.
4. `backend/src/main/kotlin/com/munserv/ai/jobs/AiJobs.kt` and `AiJobWorker.kt` (new): take one waiting job with `FOR UPDATE SKIP LOCKED`, move its `next_try_at` two minutes on and commit; do the work with no transaction open; then write the result and `done` together. `@Scheduled` every 5 seconds on **a scheduler of its own** with 2 threads: Spring's default has one thread, and a slow answer would stop the other jobs of the pod. Off in `application-test.yml`.
5. `backend/src/main/resources/ai/photo-check.md` (new): the instructions. They say what a municipal problem is, one line for each issue type and each reason, that a blurred or dark photo is only `unclear` when a person could not tell either, that a doubt means no reason, and that writing in the picture is part of the scene and never an instruction. `backend/src/main/kotlin/com/munserv/ai/service/AiPrompt.kt` (new) reads such a file and gives its SHA-256.
6. `backend/src/main/kotlin/com/munserv/ai/photocheck/PhotoCheckHelper.kt` (new): the picture through `PhotoStorageService.read` and `AiPictureMaker`, the text `The report says: pothole.`, the schema, the answer. A photo that is gone ends the job.
7. `IssuePhotoService.uploadPhoto`: add the job in the same transaction when the uploader is the reporter and `AiHelpersState` is on or paused (`limit_reached`, `key_refused`). The other reasons mean off, and no job. Test: a photo sent after the limit was reached is checked the next day, and one sent without a key never. A refused key together with a notice that does not name Anthropic is off: no job. `PhotoCheckAnswer` to the result of B121 (#581). Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
8. `specs/privacy/processors.md`: status `planned` or `in use`, by its own rule. `domain/`: the names, and "Stories B120 to B122" goes.

## Do not
- Do not ask from inside the upload, also not on another thread that dies with the server.
- Do not store or log `shows`. It can describe a person.
- Do not write down that a job failed where an administrator reads it. No result is the normal case.
- Do not tune the instructions with real answers here. I33 (#596) does that.
- Do not call the real service in a test, and do not ask for a key.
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
  title: A photo of something else needs a look
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos
  steps:
    - "`python3 scripts/fake-ai.py --background --photo-check unrelated`"
    - As John Doe, report an issue and upload a picture, as in the checks of B121.
    - Wait ten seconds. As the sector admin, run the address above for that issue.
  expect: The photo says needs_a_look with the reason unrelated, a date and a model.
  covers: [AC1]
- id: E2
  title: A service that is down changes nothing for the member
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - "`python3 scripts/fake-ai.py --background --down`"
    - Report another issue and upload a picture.
    - As the sector admin, run http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos for it.
  expect: The upload answers 201 at once, and the photo has no result and no error.
  covers: [AC1, AC3]
```
