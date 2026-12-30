---
issue: 412
story: B30
title: "The photo check counts from the moment the member sent the report"
platform: backend
status: completed
depends_on: [399, 410]
touches: [backend/src/main/kotlin/com/munserv/photos, backend/src/main/resources/db/migration, specs/contracts, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/resources/db/migration/V048__add_photo_submitted_at.sql
  - backend/src/main/kotlin/com/munserv/photos/api/PhotoController.kt
  - backend/src/main/kotlin/com/munserv/photos/domain/IssuePhoto.kt
  - backend/src/main/kotlin/com/munserv/photos/domain/PhotoCheck.kt
  - backend/src/main/kotlin/com/munserv/photos/repository/IssuePhotoEntity.kt
  - backend/src/main/kotlin/com/munserv/photos/repository/JpaIssuePhotoRepository.kt
  - backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt
  - domain/photo.md
  - specs/contracts/openapi.json
  - specs/contracts/types.md
tests_added:
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoSubmittedAtTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt
---

# B30 · The photo check counts from the moment the member sent the report (Backend)

Read `domain/README.md`, `domain/photo.md` (the photo check) and `domain/queued-report.md` first. This handoff is complete on its own.

#399 (B20) compares the time a photo was taken with the time of the upload, and allows 24 hours. A report can wait for signal longer than that. B28 (#410) added the optional field `photoId` to the same upload; this story adds a second one beside it.

## Outcome
A photo taken on the spot matches its report, also when the phone sent it three days later.

## Acceptance criteria
- [ ] AC1 An upload can carry `submittedAt`, the moment the member submitted the photo in the app. The server stores it with the photo. Without it, the server stores the time of the upload.
- [ ] AC2 The time result and `minutesBeforeUpload` of the photo check count from `submittedAt`. A photo taken 5 minutes before `submittedAt` and uploaded three days later is `matches`, with 5 minutes.
- [ ] AC3 A `submittedAt` later than the server's clock counts as the time of the upload, and does not refuse the photo.
- [ ] AC4 A `submittedAt` that is not a time gets `400` with the code `VALIDATION_ERROR`, and stores nothing.
- [ ] AC5 `openapi.json` lists the field, and `domain/photo.md` says what the photo check counts from. No answer gives `submittedAt` to anyone.

## Contract
`POST /api/v1/issues/{issueId}/photos` (`uploadPhoto`), multipart. New, optional, beside `file` and `photoId`:
```json
{"submittedAt": {"type": "string", "format": "date-time", "description": "When the member submitted the photo in the app. Without it, the time of the upload counts."}}
```
Example: `2026-12-25T08:15:00Z`. The answers do not change. `minutesBeforeUpload` keeps its name; its description becomes "Minutes between the photo and the moment the member submitted it".

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt`: with a fixed clock, a given time is saved; no time and a time in the future both save the clock's time.
2. `backend/src/test/kotlin/com/munserv/photos/api/PhotoSubmittedAtTest.kt` (new; class annotations and helpers of `PhotoCheckVisibilityTest`, photos from `jpegWithExif`). One test each for AC1, AC2 and AC4. For AC2, take the photo time three days and 5 minutes ago and `submittedAt` three days ago; the same photo without `submittedAt` is `differs`.
3. A migration with the next free number in `backend/src/main/resources/db/migration`, `V0NN__add_photo_submitted_at.sql`: add `submitted_at TIMESTAMPTZ`, fill it from `created_at`, then set it `NOT NULL`. Add a `COMMENT ON COLUMN`: the phone's own clock, used by the photo check only.
4. `IssuePhoto.kt`, `IssuePhotoEntity.kt` and the insert of B28 (#410): add `submittedAt: Instant`.
5. `IssuePhotoService.uploadPhoto`: a parameter `submittedAt: Instant?`. Save the earlier of that time and now. `getPhotosWithChecks` passes `submittedAt` to `checkAgainst` in place of `createdAt`. Rename the parameter `uploadedAt` of `checkAgainst` to `submittedAt`.
6. `PhotoController.kt`: `@RequestParam("submittedAt", required = false) submittedAt: String?` with a `@Parameter` description. Read it with `runCatching { Instant.parse(it) }`; a failure is the `400`.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
8. `domain/photo.md`: in the section on the photo check, "before the upload" becomes "before the member submitted it in the app".

## Do not
- Do not refuse a photo because its `submittedAt` is old. Reports wait for signal.
- Do not treat `submittedAt` as proof. A changed app can send any time, as it can change what the file hides. The photo check is a hint.
- Do not change `createdAt`. It stays the moment the server stored the photo.
- Do not change the limits of 24 hours and 10 minutes.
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
  title: The upload has a field for the time of submitting
  as: none
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - Open the link and look at the fields of the upload.
  expect: The upload lists an optional submittedAt, with a line that says what it means.
  covers: [AC1, AC5]
- id: E2
  title: A photo that waited three days still matches
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - Get John's token at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.
    - Choose a phone photo that is a few days old, and note the time it was taken.
    - Execute uploadPhoto for issue 550e8400-e29b-41d4-a716-446655440100, with submittedAt ten minutes after that time.
    - Get the sector admin's token at http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and paste it in Authorize.
    - Execute listIssuePhotos at http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos for the same issue.
  expect: The last photo has the time result matches, with about 10 minutes.
  covers: [AC2]
- id: E3
  title: A time that is not a time is refused
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - Paste John's token in Authorize again.
    - Execute uploadPhoto for the same issue, with the word yesterday as submittedAt.
  expect: The answer is 400 with the code VALIDATION_ERROR.
  covers: [AC4]
```
