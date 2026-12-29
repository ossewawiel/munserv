---
issue: 399
story: B20
title: "The photo check compares a photo's time and place with the report"
platform: backend
status: completed
depends_on: [398, 726, 255, FIX380B]
touches: [backend/src/main/kotlin/com/munserv/photos, backend/src/main/kotlin/com/munserv/shared/types, backend/src/main/resources/db/migration, specs/contracts/openapi.json, specs/contracts/types.md, domain/language.yaml, domain/photo.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC5, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/photos/api/PhotoController.kt
  - backend/src/main/kotlin/com/munserv/photos/domain/IssuePhoto.kt
  - backend/src/main/kotlin/com/munserv/photos/domain/PhotoCheck.kt
  - backend/src/main/kotlin/com/munserv/photos/domain/PhotoFacts.kt
  - backend/src/main/kotlin/com/munserv/photos/repository/IssuePhotoEntity.kt
  - backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoFactsReader.kt
  - backend/src/main/kotlin/com/munserv/shared/types/GeoPoint.kt
  - backend/src/main/resources/db/migration/V044__add_photo_facts.sql
  - backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt
  - domain/language.yaml
  - domain/photo.md
  - specs/contracts/openapi.json
  - specs/contracts/types.md
tests_added:
  - backend/src/test/kotlin/com/munserv/photos/domain/PhotoCheckTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoFactsReaderTest.kt
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoCheckVisibilityTest.kt
  - backend/src/test/kotlin/com/munserv/shared/types/GeoPointTest.kt
---

# B20 · The photo check compares a photo's time and place with the report (Backend)

Read `domain/README.md`, `domain/photo.md` (the section on photo facts and the photo check) and `domain/issue.md` first. This handoff is complete on its own.

`depends_on`: B19 (#398) brings the EXIF library and the `ExifJpeg.kt` test helper. #726 brings `exifOf`, the only safe way to read them. #255 takes the migration number before this one. `FIX380B` brings `Authentication?.isAdmin()` in `shared/security/AdminActor.kt` and edits `PhotoController`.

## Outcome
An administrator can learn whether a photo was taken near the issue and shortly before it was sent.

## Acceptance criteria
- [ ] AC1 On upload, the time and place that the camera wrote are stored with the photo as `taken_at` and `taken_location`. A missing or unreadable value is stored as null, and never refuses the upload.
- [ ] AC2 The place result is `matches` within 250 m of the issue, `differs` further away and `unknown` without a place.
- [ ] AC3 The time result is `matches` when the photo was taken at most 24 hours before the upload or at most 10 minutes after it, `differs` outside that time and `unknown` without a time.
- [ ] AC4 `GET /issues/{issueId}/photos` gives an administrator or a support grant a `check` on each photo, with the two results, the distance in metres and the minutes before the upload. It never gives the place the photo was taken.
- [ ] AC5 No member gets the `check` key from any photo route: not the reporter, a neighbour or a ground admin.
- [ ] AC6 `openapi.json`, `types.md` and `domain/` list the new fields and values.

## Contract
`PhotoResponse` today: `id`, `url`, `thumbnailUrl`, `sortOrder`, `createdAt`. New, last, and left out when null:
```json
"check": {"place": "matches", "time": "differs", "distanceMeters": 42, "minutesBeforeUpload": 2880}
```
`place` and `time` are `matches`, `differs` or `unknown`. `distanceMeters` is left out when the place is unknown, `minutesBeforeUpload` when the time is unknown. A photo taken after the upload has a negative number. Only `listIssuePhotos` fills `check`; `uploadPhoto` never does.

## Steps
Write steps 1 to 3 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/photos/domain/PhotoCheckTest.kt` (new, pure): each result on both sides of 250 m, 24 hours and 10 minutes, with fixed coordinates and instants, and `unknown` for each missing fact. `GeoPointTest`: `distanceTo` against two known points, within 1 m.
2. `backend/src/test/kotlin/com/munserv/photos/service/PhotoFactsReaderTest.kt` (new, with `jpegWithExif`): time with an offset, time without one (read as South African time), place in the southern and eastern half, no EXIF, place `0, 0` (null), time `0000:00:00 00:00:00` (null), and bytes that are not an image (no facts, no exception).
3. `backend/src/test/kotlin/com/munserv/photos/api/PhotoCheckVisibilityTest.kt` (new; class annotations and grant helper of `IssueReporterVisibilityTest`; upload folder as in `PhotoUploadIntegrityTest`). Upload a photo with a place 1 km from the issue as the reporter.
   - `` `should send the check when an admin or a support grant lists the photos` ``.
   - `` `should leave out the check when a member lists the photos` ``: the reporter, a neighbour and an active ground admin. The raw body holds neither `check` nor the coordinates.
   - `` `should leave out the check when a photo is uploaded` ``.
4. `backend/src/main/resources/db/migration/V041__add_photo_facts.sql` (or the next free number after the highest on master): on `issue_photos`, `taken_at TIMESTAMPTZ NULL` and `taken_location GEOGRAPHY(POINT, 4326) NULL`. Add a `COMMENT ON COLUMN` that says why each can be null and that only the photo check reads it. No index: no query searches by either. The rollback goes in a comment.
5. `.../shared/types/GeoPoint.kt`: `fun distanceTo(other: GeoPoint): Double`, in metres (haversine).
6. `.../photos/domain/PhotoFacts.kt` (new): `PhotoFacts(takenAt: Instant?, takenLocation: GeoPoint?)` with `NONE`. `.../photos/domain/PhotoCheck.kt` (new): the enum `PhotoCheckResult` with wire values, `PhotoCheck`, the three limits as named constants, and `fun PhotoFacts.checkAgainst(issueLocation: GeoPoint, uploadedAt: Instant): PhotoCheck`.
7. `.../photos/service/PhotoFactsReader.kt` (new, `@Service`): `fun read(bytes: ByteArray): PhotoFacts`. Time: the original time with its offset, then the GPS time (UTC), then the original or file time in `munserv.photos.camera-time-zone` (default `Africa/Johannesburg`). Get the values from `exifOf(bytes)` in `PhotoExif.kt`, never from the library's own readers: those unpack hidden text without a limit. Null gives `NONE`.
8. `IssuePhoto`, `IssuePhotoEntity`: add `facts: PhotoFacts = PhotoFacts.NONE`, mapped as `IssueEntity` maps `location`. `IssuePhotoService.uploadPhoto`: read the facts from the upload before `store`, and save them. Add `getPhotosWithChecks(issueId)`, which compares with the issue's location and the photo's `createdAt`. An unknown issue gives the photos without a check.
9. `.../photos/api/PhotoController.kt`: `getPhotosForIssue` takes `@Parameter(hidden = true) authentication: Authentication?` and uses the checks only when `isAdmin()`. `toResponse(check: PhotoCheck? = null)` leaves it out by default. Say "Administrators only; left out for members" on the field.
10. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes. `types.md`: a Photo table with the new field. `domain/photo.md`: the code names. `domain/language.yaml`, `photo`: the Kotlin classes and `photo_check_result: [matches, differs, unknown]`.

## Do not
- Do not refuse or flag an upload because of the check, and do not log the time or place.
- Do not send the coordinates to anyone. An old photo can show where a member lives.
- Do not add `check` to `GET /issues/{id}` or to the mobile app.
- Do not call an AI service. A later milestone uses these facts.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A photo without hidden data reads as unknown
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos
  probe: {method: GET, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100/photos, expect_status: 200, expect_body: [check, unknown]}
  steps:
    - Read the answer in the automatic evidence.
  expect: Each photo has a check with the place and the time unknown.
  covers: [AC2, AC3]
- id: E2
  title: A fresh photo from a phone matches the report
  as: sector_admin
  services: [db, backend, mobile]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos
  steps:
    - Turn on location in the phone's camera settings.
    - In the app, log in as John Doe and report a pothole where you stand, with a new photo.
    - Get the sector admin's token at http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and paste it in Authorize.
    - Execute listIssuePhotos with the id of the new issue.
  expect: The time says matches, and the place says matches, or unknown when the phone wrote no place.
  covers: [AC2, AC3, AC4]
```
