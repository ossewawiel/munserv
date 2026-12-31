---
issue: 730
story: FIX730
title: "Reading a large WebP upload takes little memory"
platform: backend
status: completed
depends_on: [726, 399, 583]
touches: [backend/src/main/kotlin/com/munserv/photos/service, backend/src/main/kotlin/com/munserv/ai/service/AiPictureMaker.kt, backend/src/test/kotlin/com/munserv/photos/service, backend/src/test/kotlin/com/munserv/ai/service, domain/photo.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2, AC3, AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2026-12-29"
files_changed:
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoInput.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoRewriter.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiPictureMaker.kt
  - backend/src/test/kotlin/com/munserv/photos/service/WebpFiles.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt
  - backend/src/test/kotlin/com/munserv/ai/service/AiPictureMakerTest.kt
  - domain/photo.md
tests_added:
  - "PhotoRewriterTest: should refuse a webp of 7000 by 7000 in little memory"
  - "PhotoRewriterTest: should read a webp of 2000 by 2000 in little memory"
  - "PhotoRewriterTest: should refuse a webp of 2001 by 2000 in little memory"
  - "PhotoRewriterTest: should refuse a webp that ends before its picture is complete"
  - "PhotoRewriterTest: should refuse a webp picture larger than its canvas in little memory"
  - "PhotoRewriterTest: should refuse a logo whose webp picture is larger than its canvas"
  - "PhotoRewriterTest: should read a webp whose picture has the size of its canvas"
  - "PhotoRewriterTest: should refuse a webp with a chunk that ends past the end of the file"
  - "PhotoRewriterTest: should refuse an animated webp"
  - "PhotoRewriterTest: should refuse a webp that hides a large picture inside its canvas chunk"
  - "PhotoRewriterTest: should skip the padding byte of a chunk as the reader does"
  - "PhotoRewriterTest: should refuse a webp with two pictures"
  - "PhotoRewriterTest: should refuse a webp with two alpha chunks"
  - "AiPictureMakerTest: should count no pixels of a webp whose picture is larger than its canvas"
  - "AiPictureMakerTest: should count the pixels of a webp whose picture fits its canvas"
---

# FIX730 · Reading a large WebP upload takes little memory (Backend)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own. Branch `fix/730-webp-limits`. Title `fix(backend): a WebP upload cannot use up the memory (#730)`; the PR body says `Plan step: none` and `Closes #730`.

Three kinds of WebP cost too much today. All figures were measured on 2026-12-30 with the reader the backend uses (`imageio-webp` 3.12.0):
- **Too many pixels.** The reader makes the whole picture before it skips pixels. An ordinary WebP needs about 28 bytes of heap for each pixel: 310 MB for 12 megapixels, 115 MB for 4.
- **Two sizes.** The `VP8X` chunk holds the size of the canvas, which `reader.getWidth(0)` returns. The picture itself, a `VP8 ` or `VP8L` chunk, holds its own size, and that one costs the memory.
- **An end that comes too early.** The reader looks 8 bytes ahead. At the end of the file it swallows the `EOFException` and tries again for every bit it still needs. A broken file of 100 bytes takes 7 seconds and allocates 3 GB. A healthy picture of one colour does the same, because its data ends within those 8 bytes.

The app sends JPEG, so no member meets the new limit. The largest side of a stored photo is 2048, so 4 megapixels lose next to nothing.

## Outcome
A WebP upload is read with about 115 MB at most, or refused at once.

## Acceptance criteria
- [ ] AC1 A WebP of more than 4,000,000 pixels is refused in the same way as any picture with too many pixels, before its pixels are read.
- [ ] AC2 A healthy WebP is still read, also when its data ends in the last bytes of the file. One of 2000 by 2000 in one colour allocates less than 100 MB.
- [ ] AC3 JPEG and PNG keep the limit of 60,000,000 pixels.
- [ ] AC4 A WebP whose picture is larger than its canvas is refused before its pixels are read, for a photo, for a logo and in `AiPictureMaker.pixelsOf`.
- [ ] AC5 A WebP whose data ends before its picture is complete is refused, and allocates less than 10 MB.

## Contract
None. The refusal is the 400 that exists today.

## Steps
Write step 1 first and see the tests of AC1, AC2, AC4 and AC5 fail.
1. Tests. An earlier build wrote most of them. Bring them in when the commit is in this clone, and write them yourself when it is not:
   `git checkout 20dffdf -- backend/src/test/kotlin/com/munserv/photos/service/WebpFiles.kt backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt backend/src/test/kotlin/com/munserv/ai/service/AiPictureMakerTest.kt`
   - `WebpFiles.kt` has `webpOf(width, height)`: the 1 by 1 WebP of `should read a webp` with a new size in its header. After the byte `0x2F` come 14 bits for the width less one, then 14 bits for the height less one, lowest bit first.
   - Replace the test of 4032 by 3024 with `should read a webp of 2000 by 2000 in little memory`: a success of 2000 by 2000, less than 100 MB.
   - Add `should refuse a webp of 2001 by 2000 in little memory`.
   - Add `should refuse a webp that ends before its picture is complete`: `Unreadable`, less than 10 MB, for this file of 100 bytes, which says 1200 by 900:
     `UklGRlwAAABXRUJQVlA4TFAAAAAvr8TgAP8nJEjw/3jrBEzA/Ce2e3gUAICQJNu2Yq2xjbbtLtu2ray0bdt22bZtd7Vt99hW/EZE/6MUxHeQvs8gGebvROUUNmiaFGSX+14YSQ==`
   - The PNG of 8000 by 8000 is still refused, and the tests of 7000 by 7000 for JPEG and PNG stay as they are.
2. A new file `photos/service/PhotoInput.kt` with `internal fun photoInputOf(bytes: ByteArray): ImageInputStream`. For a WebP (`PhotoFormat.of`) it gives a private subclass of `MemoryCacheImageInputStream` over the bytes with 16 zero bytes behind them. Its two `read` methods throw an `IIOException` when `super.read` returns less than 0. For any other format it gives `ImageIO.createImageInputStream(ByteArrayInputStream(bytes))`. Say in the comment why both halves are there: the zeros let a healthy file end, the exception stops a broken one. Use it in `PhotoRewriter.rewrite` and in `AiPictureMaker.pixelsOf`.
3. `PhotoRewriter.kt`: `MAX_WEBP_PIXELS = 4_000_000L`, with one line that gives the 28 bytes for each pixel. Choose the limit with `PhotoFormat.of(bytes)`, and put the limit that counted in the reason.
4. In `PhotoInput.kt`, `internal fun webpFrameFits(bytes: ByteArray): Boolean`: walk the RIFF chunks from byte 12 (four letters, a length of 4 bytes, lowest first, padded to an even length). `VP8X`: after 4 bytes come the width less one and the height less one, 3 bytes each. `VP8 `: after 6 bytes come the width and the height in the low 14 bits of 2 bytes each. `VP8L`: as in step 1. No `VP8X`: it fits. A length past the end of the file, or an `ANMF` chunk: it does not fit. `PhotoRewriter.rewrite` answers `Unreadable` and `AiPictureMaker.pixelsOf` `null` when it does not fit.
5. `domain/photo.md`: one line under Invariants with both limits.

When a healthy WebP of the tests is refused, or a figure is above its limit, stop and report it. Do not raise the limit of a test.

## Do not
- Do not add a library or another WebP reader.
- Do not read EXIF outside `PhotoExif.kt`. It reads JPEG only, on purpose.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
