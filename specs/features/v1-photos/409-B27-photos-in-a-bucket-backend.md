---
issue: 409
story: B27
title: "The backend keeps photos in an S3 bucket"
platform: backend
status: completed
depends_on: [398, 407, 408]
touches: [backend/src/main/kotlin/com/munserv/photos, backend/src/main/resources, backend/src/test/kotlin/com/munserv/TestContainersConfig.kt, backend/build.gradle.kts, domain, infrastructure/CLAUDE.md]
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
  - backend/build.gradle.kts
  - backend/src/main/kotlin/com/munserv/photos/config/PhotoFileResolver.kt
  - backend/src/main/kotlin/com/munserv/photos/config/PhotoStoreProperties.kt
  - backend/src/main/kotlin/com/munserv/photos/config/StorageConfig.kt
  - backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/LocalPhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoFileResult.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/service/S3PhotoStorageService.kt
  - backend/src/main/resources/application-demo.yml
  - backend/src/main/resources/application.yml
  - backend/src/test/kotlin/com/munserv/TestContainersConfig.kt
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoCheckVisibilityTest.kt
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoUploadIntegrityTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/LocalPhotoStorageServiceTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/S3PhotoStorageServiceTest.kt
  - domain/photo.md
  - infrastructure/CLAUDE.md
tests_added:
  - backend/src/test/kotlin/com/munserv/photos/service/S3PhotoStorageServiceTest.kt
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoUploadIntegrityTest.kt (cache header and type, unknown name, bad name)
---

# B27 · The backend keeps photos in an S3 bucket (Backend)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own.

#398 (B19) rewrites each upload into a photo or a logo and sets the download headers; keep all of that. B26 (#408) put file names in the database. I15 (#407) runs a store on `localhost:9010` with the seed photos. Today `StorageConfig` logs a warning for `r2` and writes to disk.

## Outcome
Photos live in a private bucket, and the same code runs against the development store and a production bucket.

## Acceptance criteria
- [ ] AC1 An upload puts the photo and its thumbnail in the configured bucket, and a logo upload puts the logo there. The backend writes no photo to its own disk.
- [ ] AC2 `GET /uploads/<file name>` gives the bytes from the bucket, to anyone with the link, with the right content type, the two headers of B19 and `Cache-Control: max-age=31536000, private, immutable`. An unknown name gets `404`.
- [ ] AC3 Deleting a photo removes the photo and its thumbnail from the bucket.
- [ ] AC4 When the store cannot be reached, an upload gets `500` with the code `INTERNAL_ERROR` within 20 seconds, and no `issue_photos` row stays. When only the second file fails, the first is removed again.
- [ ] AC5 Endpoint, region, bucket, keys and path style come from `S3_*`. The app starts while the store is down. The local disk store is gone from the code, and `openapi.json` does not change.

## Contract
No API change, and no new operation: `/uploads/**` stays a resource handler, not a controller. Settings (`munserv.photo-store` in `application.yml`):

| Setting | Value |
|---|---|
| `endpoint`, `region` | `${S3_ENDPOINT:http://localhost:9010}`, `${S3_REGION:us-east-1}` |
| `bucket` | `${S3_BUCKET:munserv-dev}`; in `application-demo.yml` `${S3_BUCKET:munserv-demo}` |
| `access-key`, `secret-key` | `${S3_ACCESS_KEY:munserv}`, `${S3_SECRET_KEY:munserv_dev}` |
| `path-style` | `${S3_PATH_STYLE:true}` |

## Steps
Write the tests of steps 2 and 5 first.
1. `backend/build.gradle.kts`: `implementation(platform("software.amazon.awssdk:bom:2.61.7"))`, `software.amazon.awssdk:s3` and `software.amazon.awssdk:url-connection-client`.
2. `backend/src/test/kotlin/com/munserv/TestContainersConfig.kt`: one `GenericContainer("versity/versitygw:v1.9.0")` in the companion, started `by lazy`, so that all contexts share it. Entrypoint `sh -c "mkdir -p /data/test-photos && exec versitygw --port :7070 --health /health posix /data"`, environment `ROOT_ACCESS_KEY` and `ROOT_SECRET_KEY`, port 7070, `Wait.forHttp("/health")`. A `DynamicPropertyRegistrar` bean sets the `munserv.photo-store.*` settings. Every test that imports this class then has a working store, the proof of exit M1-1 included.
3. `backend/src/main/kotlin/com/munserv/photos/config/PhotoStoreProperties.kt` (new, `@ConfigurationProperties`, see `CorsProperties`), and the two yml files.
4. `PhotoStorageService.kt`: keep `store` and `storeLogo`. Add `fun read(fileName: String): PhotoFileResult`, a sealed result with `Found(bytes)`, `NotFound` and `StorageError(message)`. Change `delete` to `fun delete(fileNames: List<String>): Boolean`. `IssuePhotoService.deletePhoto` and `deletePhotosForIssue` pass the file names of the row.
5. `S3PhotoStorageService.kt` (new; it takes over the calls to `PhotoRewriter` from `LocalPhotoStorageService`): `putObject` with the content type for the photo, then for the thumbnail. An `SdkException` on either: delete both names, and return `StorageError`. `NoSuchKeyException` on `getObject` is `NotFound`. Test: `S3PhotoStorageServiceTest.kt`, against the container for AC1 and AC3, with a MockK `S3Client` for the second file that fails, and with an endpoint on a closed port for AC4.
6. `StorageConfig.kt`: an `S3Client` bean with `endpointOverride`, `region`, static credentials, `forcePathStyle`, `UrlConnectionHttpClient`, an `apiCallTimeout` of 5 seconds (an upload makes at most four calls, clean-up included, and AC4 allows 20 seconds), and `requestChecksumCalculation` and `responseChecksumValidation` both `WHEN_REQUIRED`; some S3 hosts refuse the SDK's default checksums. Building it opens no connection. Keep the interceptor of B19. The handler for `/uploads/**` gets no locations, `setUseLastModified(false)`, the cache header, and `resourceChain(false).addResolver(PhotoFileResolver(storage))`.
7. `PhotoFileResolver.kt` (new, a `ResourceResolver`): accept only a name that matches `[A-Za-z0-9-]+\.(jpg|jpeg|png|webp)`; anything else resolves to null, which is the `404`. `Found` becomes a `ByteArrayResource` whose `getFilename` is the name, so Spring sets the content type from it. Do not use the store's own content type: the seed photos have none. `StorageError` throws an `IOException`, which the global handler answers with `500`.
8. Delete `LocalPhotoStorageService.kt` and its test; move the cases that still hold to the new test. In `PhotoUploadIntegrityTest` drop the temporary folder, and check the bucket through the `S3Client` bean. Add the cache header, a bad name and an unknown name to it.
9. `domain/photo.md`: replace the storage invariant with `- Photos are kept in a private S3 bucket. The backend serves them under /uploads; the bucket itself is not public.` Drop R2 from "Decided by". `infrastructure/CLAUDE.md`: check that the `S3_*` rows say what the code does.

## Do not
- Do not send browsers or phones to the bucket, by a public bucket or a signed link. The bucket stays private, and the link must not change with the host.
- Do not keep the disk store as a fallback. A pod that writes to its own disk by mistake loses its photos.
- Do not check the bucket at startup, and do not create it. The host's setup does that.
- Do not touch `specs/requirements/exits.yaml` or a test it names. When a fault there points at `LocalPhotoStorageService.kt`, stop and end with `BLOCKED:` and the row's name. The prover first moves that fault to `PhotoRewriter.kt`, which stays.
- Do not read or edit `application-local.yml`.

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
  title: A new photo is in the bucket and shows in the portal
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - In the app, log in as John and report a pothole with one photo.
    - In the portal, log in as the sector admin and open the new issue.
    - "`docker exec munserv-photos sh -c 'ls -lt /data/munserv-dev | head -4'`"
  expect: The photo shows on the issue page, and the list starts with a new photo file and its thumbnail.
  covers: [AC1, AC2]
- id: E2
  title: A seed photo comes with its type and headers
  as: none
  services: [db, backend]
  url: http://localhost:8080/uploads/pothole-1-thumb.jpg
  steps:
    - "`curl -sI http://localhost:8080/uploads/pothole-1-thumb.jpg`"
    - "`curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/uploads/no-such-photo.jpg`"
  expect: The first answer is 200 with type image/jpeg and a cache time of 31536000, and the second is 404.
  covers: [AC2]
```
