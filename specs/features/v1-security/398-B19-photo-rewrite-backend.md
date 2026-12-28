---
issue: 398
story: B19
title: "The server writes every photo again and drops what the file hides"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/photos, backend/src/main/kotlin/com/munserv/pod/service, backend/build.gradle.kts]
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
  - backend/build.gradle.kts
  - backend/src/main/kotlin/com/munserv/photos/config/StorageConfig.kt
  - backend/src/main/kotlin/com/munserv/photos/service/LocalPhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoFormat.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoRewriter.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoThumbnailer.kt (deleted)
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoValidationService.kt
  - backend/src/main/kotlin/com/munserv/pod/service/PodLogoService.kt
  - backend/src/test/kotlin/com/munserv/photos/service/LocalPhotoStorageServiceTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoThumbnailerTest.kt (deleted)
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoValidationServiceTest.kt
  - backend/src/test/kotlin/com/munserv/pod/service/PodLogoServiceTest.kt
tests_added:
  - backend/src/test/kotlin/com/munserv/photos/ExifJpeg.kt
  - backend/src/test/kotlin/com/munserv/photos/ExifJpegTest.kt
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoUploadIntegrityTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt
---

# B19 · The server writes every photo again and drops what the file hides (Backend)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own.

Today the server checks that a file is an image, and then stores the bytes the client sent, EXIF included. It also makes a thumbnail without turning it upright.

## Outcome
Nobody who downloads a photo learns where the member was or which phone they use, and no uploaded file is served as it came in.

## Acceptance criteria
- [ ] AC1 An upload is accepted only when its first bytes say JPEG, PNG or WebP and it can be decoded. The name and content type that the client sends play no part. Anything else gets `400`, and no file is written.
- [ ] AC2 An issue photo is stored as a new JPEG named `<photo id>.jpg`, upright, longest edge at most 2048 px, with its 320 px thumbnail.
- [ ] AC3 The stored photo and thumbnail hold no EXIF, GPS or other metadata from the upload.
- [ ] AC4 A pod logo is stored as a new PNG named `<id>.png`, without metadata, and stays transparent where it was transparent.
- [ ] AC5 `GET /uploads/<file>` answers with `X-Content-Type-Options: nosniff` and `Content-Disposition: attachment` with the file's name. The app and the portal still show the photos.

## Contract
None. `openapi.json` does not change: the accepted formats and the `400` stay. `url` now always ends in `.jpg`, and `logoUrl` in `.png`.

## Steps
Write steps 1 to 3 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/photos/ExifJpeg.kt` (new helper): `fun jpegWithExif(width: Int, height: Int, orientation: Int = 1, takenAt: String? = null, offset: String? = null, latitude: Double? = null, longitude: Double? = null): ByteArray`. Encode a JPEG with `ImageIO`, left half red and right half blue, and insert an `APP1` segment after the first two bytes: `Exif`, two zero bytes, then a TIFF block with IFD0 (`0x0112` orientation), the Exif IFD (`0x9003` time, `0x9011` offset) and the GPS IFD (tags 1 to 4). B20 and PROOF-M1-1 use it too. Its own test reads the values back with `metadata-extractor`.
2. `backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt` (new; move the cases of `PhotoThumbnailerTest` here and delete that file). Add: a 4000 by 3000 photo comes out as 2048 by 1536; a small one keeps its size; for each orientation 1 to 8 the red half ends up on the edge that the EXIF standard names, and width and height swap for 5 to 8; the output holds no EXIF, GPS or XMP directory; a transparent logo stays transparent; a logo is a PNG.
3. `backend/src/test/kotlin/com/munserv/photos/api/PhotoUploadIntegrityTest.kt` (new; class annotations of `SecurityConfigTest`, real services, `storage.local.upload-dir` set to a temporary folder with `@DynamicPropertySource`). As the reporter of seed issue `…0100`, upload through the API and get the file from `/uploads/`. One test each for AC1 (a text file called `photo.jpg` with type `image/jpeg`, and a GIF: `400`, folder unchanged; a JPEG with type `text/plain`: `201`), AC3 on the photo and the thumbnail, and AC5. Delete the rows in `@AfterEach`.
4. `backend/build.gradle.kts`: `implementation("com.drewnoakes:metadata-extractor:2.22.0")`, with a comment: reads orientation, and later the photo facts.
5. `backend/src/main/kotlin/com/munserv/photos/service/PhotoFormat.kt` (new): enum `JPEG`, `PNG`, `WEBP` with `fun of(bytes: ByteArray): PhotoFormat?`. JPEG is `FF D8 FF`; PNG is the 8-byte signature; WebP is `RIFF`, four bytes, `WEBP`.
6. `.../photos/service/PhotoValidationService.kt`: drop the content type rule and its constructor parameter. Read the first bytes: no `PhotoFormat` gives `File is not a JPEG, PNG or WebP photo`. Keep the empty and size rules. Update `PhotoValidationServiceTest`.
7. `.../photos/service/PhotoRewriter.kt` (new, replaces `PhotoThumbnailer.kt`; delete that): `fun photo(bytes)` and `fun logo(bytes)`, both giving `RewriteResult.Success(image, thumbnail)` or `Unreadable(reason)`. Keep the reader, the 60-megapixel limit and the subsampling, now for an edge of 2048. Read the orientation from the upload, draw the turned image into a new `BufferedImage`, and encode it with no metadata: JPEG quality 0.85 on white for a photo, PNG with alpha for a logo. Make the thumbnail from that image.
8. `.../photos/service/PhotoStorageService.kt` and `LocalPhotoStorageService.kt`: `store` uses `photo`, a new `storeLogo(file, photoId)` uses `logo`, and both share the write and discard code. Delete `getExtension` and its seven tests. The class picks the extension.
9. `backend/src/main/kotlin/com/munserv/pod/service/PodLogoService.kt`: call `storeLogo`. Update `PodLogoServiceTest`.
10. `.../photos/config/StorageConfig.kt`: override `addInterceptors` with one interceptor for `/uploads/**` that sets `Content-Disposition` in `preHandle`, built with `ContentDisposition.attachment().filename(...)` from the last part of the path. Spring Security already sends `nosniff`; the test in step 3 holds it in place.

## Do not
- Do not edit `IssuePhotoService`, `PhotoController` or `PhotoActor`. #254 and #380 edit them.
- Do not add a WebP encoder. JPEG needs no native library and every phone reads it.
- Do not store the time or place from the EXIF. B20 (#399) does that, and nothing here waits for it.
- Do not rewrite files that are already on disk. No pod holds real photos.
- Do not edit `specs/requirements/exits.yaml` or a test it names. PROOF-M1-1 (#403) proves the exit.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A photo from a phone arrives upright
  as: member
  services: [db, backend, web, mobile]
  url: http://localhost:3000/issues
  steps:
    - In the app, log in as John Doe and start a pothole report.
    - Hold the phone upright, take the photo and send the report.
    - In the portal, log in as the sector admin and open the new issue.
  expect: The photo shows in the list and on the issue page, and it stands upright.
  covers: [AC2, AC5]
- id: E2
  title: A file that is not a photo is refused
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - Make a text file on your computer and rename it to test.jpg.
    - Get John's token at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.
    - Execute uploadPhoto with the id 550e8400-e29b-41d4-a716-446655440100 and that file.
  expect: The answer is 400 and says that the file is not a JPEG, PNG or WebP photo.
  covers: [AC1]
- id: E3
  title: A download carries the two safety headers
  as: none
  services: [db, backend]
  url: http://localhost:8080/uploads/pothole-1.jpg
  steps:
    - '`curl -sI http://localhost:8080/uploads/pothole-1.jpg`'
  expect: The answer lists X-Content-Type-Options nosniff and Content-Disposition attachment with the name pothole-1.jpg.
  covers: [AC5]
- id: E4
  title: A see-through logo stays see-through
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - Log in as the pod chief.
    - Upload a PNG logo with a see-through background in Pod Settings.
  expect: The logo shows in the header without a white box behind it.
  covers: [AC4]
```
