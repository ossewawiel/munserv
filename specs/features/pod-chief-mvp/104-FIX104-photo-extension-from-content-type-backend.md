---
issue: 104
story: FIX104
title: "Photo storage names the file by the validated content type, not the client filename"
platform: backend
status: completed
depends_on: []
touches:
  - backend/src/main/kotlin/com/munserv/photos
ui: false
user_facing: true
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-03"
files_changed:
  - backend/src/main/kotlin/com/munserv/photos/service/LocalPhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoStorageService.kt
  - backend/src/test/kotlin/com/munserv/photos/service/LocalPhotoStorageServiceTest.kt
tests_added:
  - should return webp when content type is webp
  - should ignore the client file name when it disagrees with the content type
  - should return null when content type is not an allowed image
  - should store a png named logo dot php as a png file
  - should return a validation error and write nothing when content type is not an allowed image
---

# FIX104 · Photo storage names the file by the validated content type (Backend)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so. Title `fix(backend): photo storage names files by content type (#104)`; the PR body says `Plan step: S27 (covers #104 only)` and `Closes #104`.

## Outcome
An upload sent as `image/png` but named `logo.php` is stored as `<uuid>.png` and served as a PNG; no client filename can choose what extension lands under `/uploads`.

## Acceptance criteria
The issue has no checklist; these are its sentences, one per criterion.
- [ ] AC1: Derive the extension from the validated MIME type only (jpeg/png/webp) and ignore the client name.
- [ ] AC2: An `image/png` upload named `logo.php` is no longer written as `<uuid>.php` under `/uploads`.
- [ ] AC3: Add a test for a mismatched name.

## Visual (ui stories only)
None.

## Contract
None. No route or DTO changes; `specs/contracts/openapi.json` must stay byte-identical. Only the extension inside the returned URL changes for a mismatched name. `POST /api/v1/pod/logo` (`uploadPodLogo`) answers 200 with:
```json
"PodLogoResponse" : { "properties" : { "logoUrl" : { "description" : "Public URL of the stored logo image", "example" : "http://localhost:8080/uploads/8f14e45f-ea1e-4d0e-9c6b-2a1c6f1b7d10.png", "type" : "string" } }, "type" : "object" }
```
`POST /api/v1/issues/{issueId}/photos` (`uploadPhoto`) goes through the same `store` call; its `url` and `thumbnailUrl` follow the same rule.

## Steps
Today `LocalPhotoStorageService.getExtension` returns the client filename's extension first, falls back to the content type, then defaults to `jpg`. Both callers (`IssuePhotoService.uploadPhoto`, `PodLogoService.uploadLogo`) run `PhotoValidationService.validate` first, which allows exactly `image/jpeg`, `image/png`, `image/webp`. Write the tests first and watch them fail, then fix the code.

1. `backend/src/test/kotlin/com/munserv/photos/service/LocalPhotoStorageServiceTest.kt`:
   - `GetExtension`: rename `should extract jpg extension` to `should return jpg when content type is jpeg` and `should extract png extension` to `should return png when content type is png`; add `should return webp when content type is webp`; add `should ignore the client file name when it disagrees with the content type` (`logo.php` + `image/png` gives `png`; `photo.jpeg` + `image/jpeg` gives `jpg`); rename `should fall back to content type for extension` to `should return jpg when there is no client file name`; replace `should default to jpg when no extension info` with `should return null when there is no content type`; add `should return null when content type is not an allowed image` (`a.png` + `image/gif`).
   - `StoreFile`: rename `should preserve original file extension` to `should use png extension when content type is png`; add `should store a png named logo dot php as a png file` (assert the URL ends `/${photoId.value}.png`, `thumbnailUrl` ends `-thumb.png`, the only file in `tempDir` is `${photoId.value}.png`, and no file name ends `.php`); add `should return a validation error and write nothing when content type is not an allowed image` (`page.html` + `text/html` gives `UploadResult.ValidationError`, `tempDir` holds no file).
   Run `cd backend && ./gradlew test --tests 'com.munserv.photos.service.LocalPhotoStorageServiceTest'` and confirm the mismatched-name tests fail before step 2.
2. `backend/src/main/kotlin/com/munserv/photos/service/LocalPhotoStorageService.kt`: replace `getExtension` with `fun getExtension(file: MultipartFile): String? = file.contentType?.let { CONTENT_TYPE_TO_EXT[it] }` (KDoc: "Extension for the validated content type; the client filename is never read. Null when the type is not jpeg, png or webp."). Drop `override`. In `store`, switch to a block body: `val extension = getExtension(file) ?: return UploadResult.ValidationError(listOf("Unsupported content type: ${file.contentType}"))` before the `try`; the rest of the `try`/`catch` stays as it is. Test: step 1.
3. `backend/src/main/kotlin/com/munserv/photos/service/PhotoStorageService.kt`: delete `getExtension` and its KDoc from the interface; nothing calls it through the interface, and it invited name-based use. Test: `./gradlew test` (the `mockk` fakes in `IssuePhotoServiceTest`, `PodLogoServiceTest` and `PhotoAuthorizationTest` never stub it).

## Do not
- Do not read `file.originalFilename` anywhere in `photos/`, and do not keep a `jpg` default for a missing or unknown type.
- Do not sniff magic bytes, re-encode images, strip EXIF or add `nosniff` / `Content-Disposition` headers; those are separate S27 stories.
- Do not change `PhotoValidationService`, its allowed types or the `/uploads/**` handler in `StorageConfig`.
- Do not rename or move files already under `backend/uploads/`, and do not touch the V009 seed photos.
- Do not touch the controllers, `specs/contracts/openapi.json`, `web/` or `mobile/`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
test -z "$(grep -rn 'originalFilename' backend/src/main/kotlin/com/munserv/photos)"
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball

```yaml
- id: E1
  title: A PNG named logo.php comes back with a .png address
  as: pod_chief
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Settings/uploadPodLogo
  steps:
    - "`T=$(curl -s -X POST http://localhost:8080/api/v1/auth/admin/login -H 'Content-Type: application/json' -d '{\"email\":\"podchief@munserv.local\",\"password\":\"podchief123\"}' | jq -r .tokens.accessToken); printf 'fake png' | curl -s -X POST http://localhost:8080/api/v1/pod/logo -H \"Authorization: Bearer $T\" -F 'file=@-;filename=logo.php;type=image/png'`"
    - Read the address in the answer.
  expect: The answer is a logoUrl that ends in .png, not .php.
  covers: [AC1, AC2]
- id: E2
  title: The stored file exists only under the .png name
  as: pod_chief
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Settings/uploadPodLogo
  steps:
    - "`T=$(curl -s -X POST http://localhost:8080/api/v1/auth/admin/login -H 'Content-Type: application/json' -d '{\"email\":\"podchief@munserv.local\",\"password\":\"podchief123\"}' | jq -r .tokens.accessToken); U=$(printf 'fake png' | curl -s -X POST http://localhost:8080/api/v1/pod/logo -H \"Authorization: Bearer $T\" -F 'file=@-;filename=logo.php;type=image/png' | jq -r .logoUrl); curl -s -o /dev/null -w 'png %{http_code}\\n' \"$U\"; curl -s -o /dev/null -w 'php %{http_code}\\n' \"${U%.png}.php\"`"
    - Read the two lines it prints.
  expect: The output shows png 200 and php 404.
  covers: [AC2]
- id: E3
  title: A JPEG named photo.jpeg is stored as .jpg
  as: pod_chief
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Settings/uploadPodLogo
  steps:
    - "`T=$(curl -s -X POST http://localhost:8080/api/v1/auth/admin/login -H 'Content-Type: application/json' -d '{\"email\":\"podchief@munserv.local\",\"password\":\"podchief123\"}' | jq -r .tokens.accessToken); printf 'fake jpeg' | curl -s -X POST http://localhost:8080/api/v1/pod/logo -H \"Authorization: Bearer $T\" -F 'file=@-;filename=photo.jpeg;type=image/jpeg'`"
    - Read the address in the answer.
  expect: The answer is a logoUrl that ends in .jpg, so the name the sender chose is ignored.
  covers: [AC1]
```
