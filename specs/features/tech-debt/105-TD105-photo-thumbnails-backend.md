---
issue: 105
story: TD105
title: "Photo upload writes the thumbnail its thumbnailUrl points at"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/photos/service, backend/src/test/kotlin/com/munserv/photos/service, backend/build.gradle.kts, domain]
ui: false
user_facing: true
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-07"
files_changed: [backend/build.gradle.kts, backend/src/main/kotlin/com/munserv/photos/service/PhotoThumbnailer.kt, backend/src/main/kotlin/com/munserv/photos/service/LocalPhotoStorageService.kt, backend/src/test/kotlin/com/munserv/photos/service/PhotoThumbnailerTest.kt, backend/src/test/kotlin/com/munserv/photos/service/LocalPhotoStorageServiceTest.kt, domain/photo.md]
tests_added: [PhotoThumbnailerTest (7 cases), LocalPhotoStorageServiceTest (3 new cases)]
---

# TD105 · Photo upload writes the thumbnail its thumbnailUrl points at (Backend)

Read `domain/README.md` and `domain/photo.md`. This handoff is complete on its own. Title `fix(backend): photo upload writes its thumbnail (#105)`; the PR body says `Plan step: S28 (part: real thumbnails made on upload)` and `Closes #105`.

## Outcome
The `thumbnailUrl` of an uploaded photo serves a small JPEG instead of a 404, so the issue list and heat report show a picture.

## Acceptance criteria
The issue has no checklist. It offers two fixes: generate the thumbnail, or drop the field. We generate it, because `thumbnailUrl` is `NOT NULL` in `issue_photos` and the web issue list and heat report render it.
- [ ] AC1: Uploading a JPEG, PNG or WebP photo writes `<photoId>-thumb.jpg` next to the photo, and the `thumbnailUrl` in the answer serves it with 200 and `image/jpeg`.
- [ ] AC2: The thumbnail keeps the photo's proportions with its longest edge at most 320 px; a smaller photo is not enlarged.
- [ ] AC3: A file whose bytes are not a readable image, or that has more than 60 million pixels, gets 400 `VALIDATION_ERROR` and nothing is written to the upload directory.
- [ ] AC4: Deleting a photo removes its thumbnail file too.
- [ ] AC5: The backend gate is green and `specs/contracts/openapi.json` is unchanged.

## Visual (ui stories only)
None.

## Contract
None changes. `PhotoResponse.thumbnailUrl` stays `{"type": "string", "description": "Thumbnail URL"}`; only its value now resolves. The uploadPhoto 400 answer keeps its shape: `{"error": {"code": "VALIDATION_ERROR", "message": "File is not a readable image"}}`.

## Steps
1. `backend/build.gradle.kts`: add `implementation("com.twelvemonkeys.imageio:imageio-webp:3.12.0")` under a `// Image decoding (WebP reader for ImageIO)` comment. The JDK's ImageIO reads JPEG and PNG but not WebP. Test: step 2's WebP case.
2. `backend/src/main/kotlin/com/munserv/photos/service/PhotoThumbnailer.kt` (new): `class PhotoThumbnailer` with `fun thumbnail(bytes: ByteArray): ThumbnailResult`. Define `sealed interface ThumbnailResult { class Success(val jpeg: ByteArray, val width: Int, val height: Int); data class Unreadable(val reason: String) }` in the same file.
   - Companion constants: `THUMBNAIL_MAX_EDGE = 320`, `MAX_SOURCE_PIXELS = 60_000_000L`.
   - Open an `ImageReader` on `ImageIO.createImageInputStream(ByteArrayInputStream(bytes))`. No reader: `Unreadable`.
   - Read width and height from the header first. Above `MAX_SOURCE_PIXELS`: `Unreadable`.
   - Decode with `ImageReadParam.setSourceSubsampling(n, n, 0, 0)`, `n = max(1, longestEdge / (THUMBNAIL_MAX_EDGE * 2))`, so a large photo never decodes at full size.
   - Scale so the longest edge is `min(longestEdge, THUMBNAIL_MAX_EDGE)`, keeping the ratio. Draw onto a `TYPE_INT_RGB` image filled white with bilinear interpolation, so PNG transparency does not break the JPEG writer.
   - Write with `ImageIO.write(image, "jpg", out)`. Map `IOException` from read or write to `Unreadable`; dispose the reader in `finally`.
   - Call `ImageIO.scanForPlugins()` once in `init`, so the WebP reader registers inside the Spring Boot jar.
   - Test: `backend/src/test/kotlin/com/munserv/photos/service/PhotoThumbnailerTest.kt`. Build fixtures in the test with `BufferedImage` and `ImageIO.write`; the WebP fixture is the 1x1 lossless WebP base64 `UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==`, decoded with `java.util.Base64`. Check each `Success` by decoding `jpeg` with `ImageIO.read` and asserting its width and height. Cases: `should scale a 1000 by 500 jpeg to 320 by 160`, `should keep a 200 by 100 png at its own size`, `should make a jpeg from a png with transparency`, `should read a webp`, `should return unreadable when bytes are not an image`, `should return unreadable when the image has more than sixty million pixels` (an 8000x8000 `TYPE_BYTE_BINARY` PNG).
3. `backend/src/main/kotlin/com/munserv/photos/service/LocalPhotoStorageService.kt`: add the constructor parameter `private val thumbnailer: PhotoThumbnailer = PhotoThumbnailer()`, so `StorageConfig` stays untouched. In `store`, after the extension check:
   - Read `file.bytes` once and call `thumbnailer.thumbnail(bytes)`.
   - `Unreadable`: return `UploadResult.ValidationError(listOf("File is not a readable image"))` before writing anything.
   - `Success`: write the photo bytes to `<photoId>.<ext>` and the thumbnail to `<photoId>-thumb.jpg`.
   - Replace `generateThumbnailUrl` with `generateUrl("${photoId.value}-thumb.jpg")`.
   - If a write throws, delete both files with `deleteIfExists` and return `StorageError`. `delete` needs no change, because it removes every file whose name starts with the photo id.
   - Test: `backend/src/test/kotlin/com/munserv/photos/service/LocalPhotoStorageServiceTest.kt`. Make `createMockFile`'s default content a real 640x480 JPEG built in the test, and give the png case real PNG bytes. Change `-thumb.png` to `-thumb.jpg`; `storedFileNames()` in the `logo.php` case becomes both names, sorted. Add `should write a thumbnail file next to the photo when the upload succeeds`, `should return a validation error and write nothing when the bytes are not an image`, `should delete the thumbnail when the photo is deleted`.
4. `domain/photo.md`: under Invariants, add `- Each photo has a JPEG thumbnail, longest edge 320 px, written next to it on upload.` Test: `python3 scripts/validate-domain-language.py`.

## Do not
- Drop `thumbnailUrl` from `UploadResult`, `IssuePhoto`, the entity, the migration or the contract. That is the rejected option.
- Edit `PhotoValidationService`, `IssuePhotoService`, `PodLogoService` or `StorageConfig`. A pod logo now gets a thumbnail file too; that is harmless.
- Change the stored photo's bytes or name. Re-encoding originals is a later S28 story.
- Fix the `http://localhost:8080` base URL in `StorageConfig`. S28 makes it configurable.
- Backfill thumbnails for photos uploaded before this change. Dev data only; no backfill.
- Hand-edit `specs/contracts/openapi.json`. Run `./gradlew test --tests '*OpenApiContractTest*'` and confirm `git diff --exit-code specs/contracts/openapi.json` is clean.
- Use `!!`, `var` for state, or let a decode exception escape `store`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test build -x test
cd .. && git diff --exit-code specs/contracts/openapi.json
python3 scripts/validate-domain-language.py
python3 scripts/lint-handoffs.py specs/features/tech-debt/105-TD105-photo-thumbnails-backend.md
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Member uploads a photo and gets a thumbnail link
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin, Try it out, send {"email": "john.doe@example.com", "password": "member123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - Open http://localhost:8080/swagger-ui/index.html#/Issues/listMyIssues, Execute, and copy the first issue id.
    - Open the uploadPhoto link above, press Try it out, and paste the issue id.
    - Choose a real phone photo from your computer as the file, then Execute.
  expect: The answer is 201 and its thumbnailUrl ends in -thumb.jpg.
  covers: [AC1]
- id: E2
  title: The thumbnail link serves a small picture
  as: none
  services: [db, backend]
  url: http://localhost:8080/actuator/health/liveness
  steps:
    - "`curl -s -o /dev/null -w '%{http_code} %{content_type}\\n' \"$(psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -tAc 'SELECT thumbnail_url FROM issue_photos ORDER BY created_at DESC LIMIT 1')\"`"
    - "`curl -s \"$(psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -tAc 'SELECT thumbnail_url FROM issue_photos ORDER BY created_at DESC LIMIT 1')\" | file -`"
  expect: The first command prints 200 image/jpeg, and the second shows a JPEG whose longer side is at most 320.
  covers: [AC1, AC2]
- id: E3
  title: A file that is not a picture is refused
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto
  steps:
    - On your computer, copy any text file and rename the copy to note.jpg.
    - Log in as John and authorize as in E1.
    - Open the uploadPhoto link above, press Try it out, and paste the issue id from E1.
    - Choose note.jpg as the file, then Execute.
  expect: The answer is 400 with the code VALIDATION_ERROR and the message File is not a readable image.
  covers: [AC3]
```
