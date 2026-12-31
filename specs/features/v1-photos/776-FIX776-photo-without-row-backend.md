---
issue: 776
story: FIX776
title: "A photo that cannot be recorded leaves no files behind"
platform: backend
status: pending
depends_on: [412]
touches: [backend/src/main/kotlin/com/munserv/photos, backend/src/test/kotlin/com/munserv/photos]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2026-12-30"
files_changed: []
tests_added: []
---

# FIX776 · A photo that cannot be recorded leaves no files behind (Backend)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own. Branch `fix/776-photo-without-row`. Title `fix(backend): a photo that cannot be recorded leaves no files behind (#776)`; the PR body says `Plan step: S28` and `Closes #776`.

`IssuePhotoService.uploadPhoto` stores the photo and the thumbnail first, and inserts the row after that. When the insert throws, the two files stay in the bucket and belong to no photo. One way to get there is a `submittedAt` that PostgreSQL cannot hold: `-5000-01-01T00:00:00Z` gives `timestamp out of range` and a 500.

## Outcome
Every file in the bucket belongs to a photo or a logo, also after a failed upload.

## Acceptance criteria
- [ ] AC1 A `submittedAt` before `1970-01-01T00:00:00Z` gets `400` with the code `VALIDATION_ERROR` and the message for a value that is not a time, and stores no row and no file.
- [ ] AC2 When the insert of the row throws, the photo file and the thumbnail are deleted, and the caller gets the same answer as today.

## Contract
None. The `400` of `submittedAt` exists.

## Steps
Write the tests of steps 1 and 2 first and see them fail.
1. `PhotoSubmittedAtTest.kt`: one test for AC1 with the year -5000 and with `1969-12-31T23:59:59Z`. `PhotoController.uploadPhoto`: `takeIf { !it.isBefore(Instant.EPOCH) }` behind the parse.
2. `IssuePhotoServiceTest.kt`: `insertIfAbsent` throws a `DataIntegrityViolationException`; `storageService.delete` gets both names, and the exception goes on. `IssuePhotoService.uploadPhoto`: catch the `DataAccessException` around the insert only, delete the two files, throw the same exception again. `GlobalExceptionHandler` already makes the 500 of it.

## Do not
- Do not store the row before the files. A row without a file shows a broken picture.
- Do not refuse a `submittedAt` that is weeks old. Reports wait for signal.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
