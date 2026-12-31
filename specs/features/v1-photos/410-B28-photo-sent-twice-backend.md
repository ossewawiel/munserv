---
issue: 410
story: B28
title: "A photo that is sent twice is stored once"
platform: backend
status: completed
depends_on: [399, 409]
touches: [backend/src/main/kotlin/com/munserv/photos, specs/contracts, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/photos/api/PhotoController.kt
  - backend/src/main/kotlin/com/munserv/photos/repository/IssuePhotoEntity.kt
  - backend/src/main/kotlin/com/munserv/photos/repository/IssuePhotoRepository.kt
  - backend/src/main/kotlin/com/munserv/photos/repository/JpaIssuePhotoRepository.kt
  - backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoResult.kt
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoAuthorizationTest.kt
  - backend/src/test/kotlin/com/munserv/photos/repository/IssuePhotoEntityTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoResultTest.kt
  - domain/photo.md
  - specs/contracts/api.md
  - specs/contracts/openapi.json
tests_added:
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoSentTwiceTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt
---

# B28 · A photo that is sent twice is stored once (Backend)

Read `domain/README.md`, `domain/photo.md` and `domain/queued-report.md` first. This handoff is complete on its own.

The app makes an id for each photo and sends it with every try. #399 (B20) stores the photo facts with each photo; the insert of step 2 must write them too.

## Outcome
A phone that lost the answer to an upload can send the photo again, and gets the photo it already sent.

## Acceptance criteria
- [ ] AC1 An upload with a `photoId` that the server does not know answers `201`, and the photo has that id.
- [ ] AC2 The same `photoId` sent again to the same issue answers `200` with the first photo. The issue has one photo with that id, and the store has one photo file and one thumbnail for it.
- [ ] AC3 Two uploads with the same `photoId` at the same moment leave one row and one pair of files. One gets `201` and the other `200`.
- [ ] AC4 A `photoId` that a photo of another issue has gets `409` with the code `CONFLICT`, and changes nothing.
- [ ] AC5 A `photoId` that is not a UUID gets `400` with the code `VALIDATION_ERROR`. An upload without a `photoId` works as before.
- [ ] AC6 The file name does not contain the `photoId`. `openapi.json` lists the field, `200` and `409`.

## Contract
`POST /api/v1/issues/{issueId}/photos` (`uploadPhoto`), multipart. The field `file` stays. New, optional:
```json
{"photoId": {"type": "string", "description": "Id the app gave the photo. Sending the same id again returns the photo that is already stored."}}
```
`201` and `200` both answer with `PhotoResponse`. `409`: `{"error": {"code": "CONFLICT", "message": "Another issue already has a photo with this id"}}`.

## Steps
Write steps 1 and 4 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt`: a new id is saved with that id; a known id of the same issue returns `AlreadyStored` and never calls `store`; a known id of another issue returns `IdTaken` and never calls `store`; a lost insert deletes the two files that this call stored, and returns `AlreadyStored`; a stranger with a known id still gets `Forbidden`.
2. `IssuePhotoRepository.kt` and `JpaIssuePhotoRepository.kt`: replace `save` with `fun insertIfAbsent(photo: IssuePhoto): Boolean`, a native `INSERT INTO issue_photos (...) VALUES (...) ON CONFLICT (id) DO NOTHING` with `@Modifying`, true when it changed one row. Write every column of the entity: `taken_location` is null, or `ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography`. Nothing else calls `save`; check with a search.
3. `PhotoResult.kt`: add `AlreadyStored(photo)` and `IdTaken(id)`. `IssuePhotoService.uploadPhoto` takes `photoId: PhotoId?`, in this order:
   1. The issue exists and the actor may upload, as today.
   2. With a `photoId`: `findById`. Same issue: `AlreadyStored`. Another issue: `IdTaken`.
   3. Validate and store as today. The file name comes from a new id that the server makes, never from `photoId`: `/uploads` is open to anyone with the link, so the name must not come from the phone.
   4. `insertIfAbsent` with `photoId ?: PhotoId.generate()`. False: delete the two files that this call stored, read the row again, and answer as in 2.
4. `backend/src/test/kotlin/com/munserv/photos/api/PhotoSentTwiceTest.kt` (new; real database, and the photo store container that B27 (#409) added for tests). One test each for AC1, AC2, AC4 and AC5: count the rows and the objects in the bucket before and after. For AC3, send two uploads from two threads behind a `CountDownLatch`, and assert the two statuses as a set.
5. `PhotoController.kt`: `@RequestParam("photoId", required = false) photoId: String?` with a `@Parameter` description. Read it with `runCatching { PhotoId.fromString(it) }`; a failure is the `400`. Map `AlreadyStored` to `200` and `IdTaken` to `409`, and add both `@ApiResponse` entries. `deletePhoto` also uses an exhaustive `when`; send the two new results to its `404` branch.
6. A test of B19 may expect the photo id in the file name. Change that assertion to the server-made name.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
8. `specs/contracts/api.md`: a section `## Sending again` with two sentences: the client may give an id, and the same id returns the first result with `200`. `domain/photo.md`, invariants: `- The app gives each photo its id. The same id sent again is the same photo, stored once.`

## Do not
- Do not compare the bytes of the two uploads. The id decides.
- Do not answer `409` for a repeat to the same issue. The app must see a success, or it tries for ever.
- Do not catch the database's duplicate key error. It ends the transaction; `ON CONFLICT` does not.
- Do not change the permission rules or the mobile app.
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
  title: The same photo sent twice shows once
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and send {"email": "john.doe@example.com", "password": "member123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - Open the link above and press Try it out.
    - Type 550e8400-e29b-41d4-a716-446655440100 as the issue id.
    - Type 11111111-2222-4333-8444-555555555555 as the photoId.
    - Choose a photo from your computer, then press Execute twice.
  expect: The second answer is 200 and has the same id and the same links as the first answer.
  covers: [AC1, AC2]
- id: E2
  title: The same photo id on another issue is refused
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  steps:
    - 'Send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.135, "longitude": 27.98} and copy the new issue id.'
    - Open http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto and paste that issue id.
    - Type the photoId from E1, choose a photo, then press Execute.
  expect: The answer is 409 with the code CONFLICT.
  covers: [AC4]
- id: E3
  title: A photo id that is not an id is refused
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - Use the issue id from E1 and type abc as the photoId.
    - Choose a photo, then press Execute.
    - Clear the photoId, untick Send empty value, then press Execute.
  expect: The first answer is 400 with the code VALIDATION_ERROR, and the second is 201.
  covers: [AC5]
```
