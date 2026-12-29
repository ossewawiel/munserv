---
issue: 730
story: FIX730
title: "Reading a large WebP upload takes little memory"
platform: backend
status: pending
depends_on: [726, 399]
touches: [backend/src/main/kotlin/com/munserv/photos/service, backend/src/test/kotlin/com/munserv/photos/service, domain/photo.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2, AC3]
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

## Outcome
No WebP upload makes the server use more than 100 MB.

## Acceptance criteria
- [ ] AC1 A WebP of more than 13,000,000 pixels is refused in the same way as any picture with too many pixels, before its pixels are read.
- [ ] AC2 A WebP of 4032 by 3024 is read, and takes less than 100 MB.
- [ ] AC3 JPEG and PNG keep the limit of 60,000,000 pixels.

## Contract
None. The refusal is the 400 that exists today.

## Steps
Write step 1 first and see the first test fail.
1. `backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt`: a private helper `webpOf(width, height)`. It takes the 1 by 1 WebP of `should read a webp` and writes the new size into its header. After the byte `0x2F` come 14 bits for the width less one, then 14 bits for the height less one, lowest bit first. Tests, with `allocatedMegabytes`:
   - `should refuse a webp of 7000 by 7000 in little memory`: `Unreadable`, less than 10 MB
   - `should read a webp of 4032 by 3024 in little memory`: a success of 2048 by 1536, less than 100 MB
   - the PNG of 8000 by 8000 is still refused, and the two tests of 7000 by 7000 stay as they are
2. `PhotoRewriter.kt`: `MAX_WEBP_PIXELS = 13_000_000L`, with one line that says why. Choose the limit with `PhotoFormat.of(bytes)`, and put the limit that counted in the reason.
3. `domain/photo.md`: one line under Invariants with both limits.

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
