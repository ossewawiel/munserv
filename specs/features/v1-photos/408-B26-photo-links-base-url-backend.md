---
issue: 408
story: B26
title: "Photo links start with a configured public address"
platform: backend
status: completed
depends_on: [398]
touches: [backend/src/main/kotlin/com/munserv/photos, backend/src/main/kotlin/com/munserv/pod/service, backend/src/main/kotlin/com/munserv/shared/config, backend/src/main/resources, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/shared/config/PublicAddressProperties.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoLinks.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoResult.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/LocalPhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt
  - backend/src/main/kotlin/com/munserv/photos/config/StorageConfig.kt
  - backend/src/main/kotlin/com/munserv/photos/api/PhotoController.kt
  - backend/src/main/kotlin/com/munserv/photos/domain/IssuePhoto.kt
  - backend/src/main/kotlin/com/munserv/photos/repository/IssuePhotoEntity.kt
  - backend/src/main/kotlin/com/munserv/pod/service/PodLogoService.kt
  - backend/src/main/resources/application.yml
  - backend/src/main/resources/db/migration/V046__store_photo_file_names.sql
  - domain/photo.md
tests_added:
  - backend/src/test/kotlin/com/munserv/shared/config/PublicAddressPropertiesTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoLinksTest.kt
  - backend/src/test/kotlin/com/munserv/photos/repository/PhotoFileNamesMigrationTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt
---

# B26 · Photo links start with a configured public address (Backend)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own.

`depends_on` 398 (B19) rewrites every upload and touches the same files. #399 may have added fields to `IssuePhoto`. Leave what those stories added as it is. Today `StorageConfig` builds every link from a fixed `http://localhost:<port>`, and `issue_photos` stores the whole link.

## Outcome
One setting decides the start of every photo link, for old photos too.

## Acceptance criteria
- [ ] AC1 Every photo link in an API answer (`url`, `thumbnailUrl`, `photoUrls`) and the `logoUrl` that a logo upload returns is `<public address>/uploads/<file name>`.
- [ ] AC2 The public address comes from `PUBLIC_BASE_URL`. Without it, it is `http://localhost:<server port>`. A slash at its end makes no double slash.
- [ ] AC3 The app does not start when `PUBLIC_BASE_URL` is not an `http` or `https` address, and the error names the setting.
- [ ] AC4 `issue_photos` stores file names, not links. The migration changes the rows that exist, so a new `PUBLIC_BASE_URL` changes the links of old photos without a data change.
- [ ] AC5 `specs/contracts/openapi.json` does not change.

## Contract
No shape changes. `PhotoResponse` keeps `url` and `thumbnailUrl`, both strings. Example with `PUBLIC_BASE_URL=https://ward42.example.org`:
```json
{"url": "https://ward42.example.org/uploads/pothole-1.jpg", "thumbnailUrl": "https://ward42.example.org/uploads/pothole-1-thumb.jpg"}
```

## Steps
1. `backend/src/main/kotlin/com/munserv/shared/config/PublicAddressProperties.kt` (new): `@ConfigurationProperties("munserv.public-address") data class PublicAddressProperties(val baseUrl: String)`. The app scans for these classes; see `CorsProperties`. `init` uses `require` with `PUBLIC_BASE_URL must be an http or https address` and checks the scheme and the host through `java.net.URI`. `fun base(): String` drops slashes at the end. Test: `PublicAddressPropertiesTest`, with a slash, without one, `ftp://x`, `ward42` and an empty text.
2. `backend/src/main/resources/application.yml`, first document: `munserv.public-address.base-url: "${PUBLIC_BASE_URL:http://localhost:${server.port}}"`.
3. `backend/src/main/kotlin/com/munserv/photos/service/PhotoLinks.kt` (new): `@Component class PhotoLinks(address: PublicAddressProperties)` with `fun linkTo(fileName: String): String`. Move the `/uploads` path constant here. Test: `PhotoLinksTest`.
4. A migration with the next free number in `backend/src/main/resources/db/migration` (#255 and #399 also bring one, so look at master), `V0NN__store_photo_file_names.sql`:
   ```sql
   ALTER TABLE issue_photos RENAME COLUMN url TO file_name;
   ALTER TABLE issue_photos RENAME COLUMN thumbnail_url TO thumbnail_file_name;
   UPDATE issue_photos SET file_name = regexp_replace(file_name, '^.*/', ''),
                           thumbnail_file_name = regexp_replace(thumbnail_file_name, '^.*/', '');
   ```
   Test: `backend/src/test/kotlin/com/munserv/photos/repository/PhotoFileNamesMigrationTest.kt` (class annotations of `PhotoAuthorizationTest`, with `JdbcTemplate`): the seed photo `550e8400-e29b-41d4-a716-446655440200` has `pothole-1.jpg` and `pothole-1-thumb.jpg`, and no row holds a `/`.
5. `IssuePhoto.kt` and `IssuePhotoEntity.kt`: rename `url` to `fileName` and `thumbnailUrl` to `thumbnailFileName`. Update their tests.
6. `PhotoResult.kt`: `UploadResult.Success(fileName, thumbnailFileName)`. `PhotoStorageService.kt`: remove `generateUrl`. `LocalPhotoStorageService.kt`: return file names, and drop `baseUrl`. `StorageConfig.kt`: drop `serverPort` and `baseUrl`.
7. `IssuePhotoService.kt`: inject `PhotoLinks`. `getPhotoUrls` and `getThumbnailUrl` return links. `PhotoController.kt`: `toResponse` takes the `PhotoLinks`. `PodLogoService.kt`: `Success(links.linkTo(result.fileName))`. Update `IssuePhotoServiceTest`, `PhotoControllerTest`, `PhotoAuthorizationTest`, `PodLogoServiceTest`.
8. `domain/photo.md`, code names: the database columns are now `file_name` and `thumbnail_file_name`. Invariants: add `- The database holds file names. A link is the pod's public address (`PUBLIC_BASE_URL`) plus `/uploads/` and the file name.`

## Do not
- Do not change `pods.logo_url`. It holds an address that the pod chief saves, which may be on another site. After a move to a new public address, the pod chief uploads the logo again.
- Do not build the link from the request's `Host` header. A caller can set that header.
- Do not remove the app's `UrlTransformer`. The emulator still reaches the laptop through `10.0.2.2`.
- Do not edit V009, and do not read or edit `application-local.yml`.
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
  title: A photo link in the issue answer uses the public address
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos
  probe:
    method: GET
    path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100/photos
    expect_status: 200
    expect_body: [/uploads/pothole-1.jpg, /uploads/pothole-1-thumb.jpg]
  steps:
    - Read the answer in the automatic evidence.
  expect: Both links of the first photo start with the address of the laptop and end in the file name.
  covers: [AC1]
- id: E2
  title: The portal shows photos on another computer
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Open the link on a computer that is not the laptop.
    - Log in as the sector admin.
    - Look at the small photos in the issue list.
  expect: The pothole issue shows its small photo, and not a broken picture.
  covers: [AC1, AC2]
```
