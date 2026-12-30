---
issue: 730
story: FIX730
title: "Reading a large WebP upload takes little memory"
platform: backend
status: pending
depends_on: [726, 399, 583]
touches: [backend/src/main/kotlin/com/munserv/photos/service, backend/src/main/kotlin/com/munserv/ai/service/AiPictureMaker.kt, backend/src/test/kotlin/com/munserv/photos/service, backend/src/test/kotlin/com/munserv/ai/service, domain/photo.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2, AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2026-12-29"
files_changed: []
tests_added: []
---

# FIX730 · Reading a large WebP upload takes little memory (Backend)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own. Title `fix(backend): a large WebP upload is refused before it is read (#730)`; the PR body says `Plan step: none` and `Closes #730`.

`PhotoRewriter.render` skips pixels while it reads, so a JPEG or PNG of 7000 by 7000 stays under 100 MB. The WebP reader makes the whole picture first: the same size took 232 MB, about 5 bytes for each pixel, from a file of 36 bytes. So a WebP needs a lower limit on its pixels. A photo of 12 megapixels (4032 by 3024) must still pass. The app sends JPEG, so no member meets this limit.

A WebP can also name two sizes. The `VP8X` chunk holds the size of the canvas, which `reader.getWidth(0)` returns; the picture itself, a `VP8 ` or `VP8L` chunk, holds its own, and that one costs the memory. A file of 1.4 MB with a canvas of 100 by 100 and a picture of 7600 by 7600 passes every limit today (measured in the review of PR #762).

## Outcome
No WebP upload makes the server use more than 100 MB.

## Acceptance criteria
- [ ] AC1 A WebP of more than 13,000,000 pixels is refused in the same way as any picture with too many pixels, before its pixels are read.
- [ ] AC2 A WebP of 4032 by 3024 is read, and takes less than 100 MB.
- [ ] AC3 JPEG and PNG keep the limit of 60,000,000 pixels.
- [ ] AC4 A WebP whose picture is larger than its canvas is refused before its pixels are read, for a photo, for a logo and in `AiPictureMaker.pixelsOf`.

## Contract
None. The refusal is the 400 that exists today.

## Steps
Write step 1 first and see the first test fail.
1. `backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt`: a private helper `webpOf(width, height)`. It takes the 1 by 1 WebP of `should read a webp` and writes the new size into its header. After the byte `0x2F` come 14 bits for the width less one, then 14 bits for the height less one, lowest bit first. Tests, with `allocatedMegabytes`:
   - `should refuse a webp of 7000 by 7000 in little memory`: `Unreadable`, less than 10 MB
   - `should read a webp of 4032 by 3024 in little memory`: a success of 2048 by 1536, less than 100 MB
   - the PNG of 8000 by 8000 is still refused, and the two tests of 7000 by 7000 stay as they are
2. `PhotoRewriter.kt`: `MAX_WEBP_PIXELS = 13_000_000L`, with one line that says why. Choose the limit with `PhotoFormat.of(bytes)`, and put the limit that counted in the reason.
3. A small function in `photos/service`, `webpFrameFits(bytes): Boolean`: walk the RIFF chunks from byte 12 (four letters, a length of 4 bytes, lowest first, padded to an even length). `VP8X`: after 4 bytes come the width less one and the height less one, 3 bytes each. `VP8 `: after 6 bytes come the width and the height in the low 14 bits of 2 bytes each. `VP8L`: as in step 1. No `VP8X`: it fits. A length past the end of the file, or an `ANMF` chunk: it does not fit. `PhotoRewriter.rewrite` answers `Unreadable` and `AiPictureMaker.pixelsOf` `null` when it does not fit. Tests: the picture of step 1 behind a `VP8X` of 100 by 100 is refused in less than 10 MB, and one behind a `VP8X` of its own size is read.
4. `domain/photo.md`: one line under Invariants with both limits.

When the second test takes more than 100 MB, stop and report the number. Do not raise the limit of the test.

## Do not
- Do not add a library or another WebP reader.
- Do not read EXIF outside `PhotoExif.kt`.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
