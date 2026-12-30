---
issue: 781
story: FIX781
title: "Only a few photos are decoded at the same moment"
platform: backend
status: completed
depends_on: [730]
touches: [backend/src/main/kotlin/com/munserv/photos/service, backend/src/main/kotlin/com/munserv/ai, backend/src/test/kotlin/com/munserv/photos/service, backend/src/test/kotlin/com/munserv/ai]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2026-12-30"
files_changed:
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoTurns.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoRewriter.kt
  - backend/src/main/kotlin/com/munserv/photos/service/S3PhotoStorageService.kt
  - backend/src/main/kotlin/com/munserv/photos/config/StorageConfig.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiPictureMaker.kt
  - backend/src/main/kotlin/com/munserv/ai/suggestion/ReportSuggester.kt
  - backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt
  - backend/src/test/kotlin/com/munserv/photos/service/IssuePhotoServiceTest.kt
tests_added:
  - backend/src/test/kotlin/com/munserv/photos/api/PhotoTurnsSharedTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoTurnsTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/PhotoRewriterTest.kt
  - backend/src/test/kotlin/com/munserv/photos/service/S3PhotoStorageServiceTest.kt
  - backend/src/test/kotlin/com/munserv/ai/service/AiPictureMakerTest.kt
  - backend/src/test/kotlin/com/munserv/ai/suggestion/ReportSuggesterTest.kt
---

# FIX781 · Only a few photos are decoded at the same moment (Backend)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own. Branch `fix/781-photos-in-turn`. Title `fix(backend): only a few photos are decoded at the same moment (#781)`; the PR body says `Plan step: S28` and `Closes #781`.

One photo costs up to about 115 MB of heap while `PhotoRewriter` reads it, and a crafted WebP of 1 by 1 pixel 342 MB. Every request decodes at once today, so a few of them together can fill the heap of 1 GB that #441 plans. `ReportSuggester` already gives turns with a `Semaphore`, but only to suggestions.

## Outcome
However many photos arrive at the same moment, at most two are decoded, and the others wait.

## Acceptance criteria
- [ ] AC1 Issue photos, logos and suggestions share two turns. Six uploads at the same moment are all stored, and never more than two are decoded at once.
- [ ] AC2 An issue photo or a logo waits at most 20 seconds for its turn. After that it gets the `500` that a storage error gives today, and nothing is stored. The app sends such a report again by itself.
- [ ] AC3 A suggestion waits at most 2 seconds, as today, and then gives no suggestion.

## Contract
None.

## Steps
Write step 1 first and see it fail.
1. Tests. `PhotoTurnsTest.kt` (new): with two turns taken, a third caller gets `null` after its wait, and gets its turn when one comes free; a turn comes free when the work throws. `PhotoRewriterTest.kt`: without a free turn the answer is `RewriteResult.Busy`. `S3PhotoStorageServiceTest.kt`: `Busy` becomes `UploadResult.StorageError`, and nothing is put in the bucket. The test of `ReportSuggester` for a full house stays, with the new class.
2. `photos/service/PhotoTurns.kt` (new, a Spring `@Component`): a fair `Semaphore(2)` and `fun <T : Any> take(wait: Duration, work: () -> T): T?`. A thread that is interrupted while it waits gets `null` and keeps its interrupted flag. One line says why two: two photos of the most expensive kind still fit in 1 GB.
3. `PhotoRewriter` gets the turns and its wait in the constructor; no default for the turns, so that nobody makes a second set by accident. `rewrite` does all its work inside a turn. `RewriteResult.Busy` is a new `data object`.
4. `S3PhotoStorageService`: take the `PhotoTurns` from Spring, wait 20 seconds, and turn `Busy` into `UploadResult.StorageError("Too many photos at the same moment")`.
5. `AiPictureMaker` takes the `PhotoTurns` and waits 2 seconds. `make` returns a sealed result with the picture, not a picture, or busy. `ReportSuggester` loses its own `Semaphore` and `WAIT_FOR_TURN`; busy is `SuggestionResult.Nothing`.

## Do not
- Do not take a turn for `pixelsOf`. It reads the header alone.
- Do not hold a turn while something is sent to the bucket or to the AI service.
- Do not make the number of turns a setting. #441 sets the heap; a second knob has no owner.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
