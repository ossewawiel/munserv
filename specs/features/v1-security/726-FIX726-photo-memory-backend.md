---
issue: 726
story: FIX726
title: "Reading an uploaded photo takes little memory, whatever the file holds"
platform: backend
status: completed
depends_on: [398]
touches: [backend/src/main/kotlin/com/munserv/photos/service, backend/src/test/kotlin/com/munserv/photos]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2, AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2026-12-28"
files_changed:
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoExif.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoRewriter.kt
  - backend/src/test/kotlin/com/munserv/photos/PngWithText.kt
  - backend/src/test/kotlin/com/munserv/photos/ExifJpeg.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt
tests_added:
  - "PhotoRewriterTest: should not unpack the compressed text of a zTXt part"
  - "PhotoRewriterTest: should not unpack the compressed text of an iTXt part"
  - "PhotoRewriterTest: should read a png of 7000 by 7000 in little memory"
  - "PhotoRewriterTest: should read a jpeg of 7000 by 7000 in little memory"
  - "PhotoRewriterTest: should not copy the bytes that many EXIF tags share"
  - "PhotoRewriterTest: should still read the orientation, time, offset and place"
---

# FIX726 · Reading an uploaded photo takes little memory, whatever the file holds (Backend)

Read `backend/CLAUDE.md` and `backend/src/main/kotlin/com/munserv/photos/service/PhotoRewriter.kt` first. This handoff is complete on its own.

## Outcome
No upload can use up the memory of the server.

## Cause
Measured on Java 21 with `metadata-extractor` 2.22.0, the version in `build.gradle.kts`.

| Upload | Today | With this fix |
|---|---|---|
| PNG with 100 MB of text in a `zTXt` part | 356 MB | 0 MB |
| PNG of 7000 by 7000, a file of 139 KB | 280 MB | 15 MB |
| JPEG of 7000 by 7000, a file of 750 KB | 280 MB | 31 MB |

- `orientationOf` calls `ImageMetadataReader.readMetadata`. For a PNG that unpacks each `zTXt` and `iTXt` part without a limit. An `OutOfMemoryError` is no `Exception`, so no `catch` there stops it. `ImageIO` reads the same file without harm.
- `render` skips pixels only from 8192 on, because it divides the longest edge by twice the target.

## Acceptance criteria
- [ ] AC1 A PNG whose compressed text unpacks to 100 MB is stored, and reading it allocates less than 50 MB. This holds for `zTXt` and for `iTXt`.
- [ ] AC2 A PNG and a JPEG of 7000 by 7000 pixels are stored at 2048 by 2048, and each allocates less than 100 MB in all, with its thumbnail.
- [ ] AC3 A JPEG still arrives upright for each of the eight orientations.
- [ ] AC4 One function reads the metadata of an upload, and nothing else in `main` calls the library's readers.

## Contract
None. No route, status or field changes.

## Steps
Write steps 1 and 2 first and see the tests for AC1 and AC2 fail on the limit, not on an error.
1. `backend/src/test/kotlin/com/munserv/photos/PngWithText.kt` (new helper): `fun pngWithText(part: String, unpackedMegabytes: Int): ByteArray`. The 8 signature bytes, then `IHDR` (1 by 1, 8 bits, colour type 2), the text part, `IDAT` and `IEND`. Each part is length, name, data and the CRC32 of name and data. The data of `zTXt` is `Comment`, two zero bytes and the deflated text; of `iTXt` it is `Comment`, then the bytes 0, 1, 0, 0, 0 and the deflated text. Deflate in pieces of 1 MB, so that the helper itself stays small.
2. `PhotoRewriterTest`: a private `allocatedMegabytes(block)` with `com.sun.management.ThreadMXBean.getThreadAllocatedBytes` of the current thread, read before and after. Make the upload before the first reading. One test per part for AC1 with 100 MB, and one per format for AC2. Assert the result and the limit.
3. `backend/src/main/kotlin/com/munserv/photos/service/PhotoExif.kt` (new): `fun exifOf(bytes: ByteArray): Metadata?`. For a `PhotoFormat.JPEG` it gives `JpegMetadataReader.readMetadata(stream, listOf(ExifReader()))`; that reads the EXIF part alone, with orientation, time and place. For every other format, and for a broken part, it gives null. Move the two `catch` blocks of `orientationOf` here. A comment says why PNG is left out.
4. `PhotoRewriter.orientationOf`: use `exifOf`. `render`: divide by `PHOTO_MAX_EDGE` alone, so that the picture in memory is never longer than twice the target and never shorter than the target.
5. Give the orientation test a second mark, so that a mirrored photo fails it: a small green corner on one side of the picture of `jpegWithExif`, and the corner where the EXIF standard puts it for each of the eight.

## Do not
- Do not catch `OutOfMemoryError`, change the limit of 5 MB or of 60 megapixels, or add a package.
- Do not read the orientation of a PNG or a WebP. The app sends JPEG.
- Do not make the upload of the tests larger than 7000 by 7000: the build machine runs tests side by side.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && test "$(grep -rlE 'ImageMetadataReader|JpegMetadataReader' backend/src/main)" = backend/src/main/kotlin/com/munserv/photos/service/PhotoExif.kt
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
