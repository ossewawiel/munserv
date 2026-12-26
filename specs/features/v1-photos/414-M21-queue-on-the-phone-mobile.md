---
issue: 414
story: M21
title: "The phone keeps a report and its photos until they are sent"
platform: mobile
status: pending
depends_on: []
touches: [mobile/lib/features/report_queue, mobile/lib/shared/services, mobile/test, mobile/pubspec.yaml, domain/language.yaml]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M21 · The phone keeps a report and its photos until they are sent (Mobile)

Read `domain/README.md`, `domain/queued-report.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

This story builds the model and the store. M22 (#415) sends the queue, and M25 (#418) connects the report page. The camera plugin keeps photos in a temporary folder that Android may empty, so the store copies them.

## Outcome
The app can save a report with its photos on the phone and find it whole after a restart.

## Acceptance criteria
- [ ] AC1 A saved report holds its type, location, sector, description, time and one to five photos, each with the time it was submitted, and a new store on the same folder reads it back equal.
- [ ] AC2 The photos are copies. Deleting the camera's file does not lose a photo.
- [ ] AC3 The report and each photo get a UUID when they are saved. Saving again with a new status keeps the ids.
- [ ] AC4 Each member has their own folder. A load for one member never returns another member's report.
- [ ] AC5 A save that stopped halfway leaves no report. The next load removes what it left, and every whole report still loads.
- [ ] AC6 A removed report leaves no file behind.

## Contract
No API change. `submittedAt` is the time of `add` in UTC. A photo that replaces a refused one later gets its own time. The ids of this story are the `id` and `photoId` that B29 (#411) and B28 (#410) accept. Names that M22 (#415), M25 (#418) and M26 (#419) use:
```dart
enum QueuedReportStatus { waiting, refused }
QueuedReport(id, memberId, sectorId, type, location, description?, createdAt, photos, status, issueConfirmed, refusal?)
QueuedPhoto(id, fileName, submittedAt, confirmed)
ReportRefusal(code, message, photoId?)
```

## Steps
1. `mobile/pubspec.yaml`: add `path_provider`, `path` and `uuid` under a `# Report queue` comment, each at its newest version that resolves.
2. `mobile/lib/features/report_queue/domain/queued_report.dart` (new): the three Freezed models above with `fromJson`, and the enum with `@JsonEnum(fieldRename: FieldRename.snake)`. On `QueuedReport` add `refused(ReportRefusal)`, `confirmIssue()`, `confirmPhoto(String photoId)`, and the getters `photosToSend` and `isComplete` (issue confirmed and no photo to send). Test: `mobile/test/features/report_queue/domain/queued_report_test.dart`, with the JSON round trip and the wire values `waiting` and `refused`.
3. `mobile/lib/shared/services/member_files.dart` (new): `class MemberFiles` over a root `Directory`.
   - `Directory folder(String memberId, String name)` gives `<root>/members/<memberId>/<name>`. It throws an `ArgumentError` when the member id holds anything but letters, digits, `-` and `_`, because the id becomes a path.
   - `writeJson(File, Map<String, Object?>)` writes to `<file>.tmp`, flushes, then renames. `readJson(File)` returns null for a missing or broken file.
   - A `keepAlive` provider `memberFiles` builds it on `getApplicationSupportDirectory()`. M23 (#416) uses the same class.
   - Test: `mobile/test/shared/services/member_files_test.dart`, on `Directory.systemTemp.createTemp()`.
4. `mobile/lib/features/report_queue/data/report_queue_store.dart` (new): `class ReportQueueStore(MemberFiles files, {String Function() newId, DateTime Function() now})`. One folder per report under `folder(memberId, 'report_queue')`: `report.json` and one file per photo, named `<photo id><extension>`.
   - `add({memberId, ReportIssueRequest request, List<String> photoPaths})` returns `Result<QueuedReport>`. It writes everything into `<report id>.tmp`, then renames the folder. No photos or more than five: `Failure(AppError.validation)`. A full disk: `Failure`, and no folder stays.
   - `load(memberId)` returns the reports, oldest first. It deletes `.tmp` folders and skips a folder without a readable `report.json`.
   - `save(QueuedReport)`, `remove(QueuedReport)` and `photoFile(QueuedReport, QueuedPhoto)`.
   - A `keepAlive` provider `reportQueueStore`.
   - Test: `mobile/test/features/report_queue/data/report_queue_store_test.dart`, one test for each criterion, with real files in a temporary folder.
5. `domain/language.yaml`, `queued-report`: `dart: [QueuedReport, QueuedReportStatus]`. `domain/queued-report.md`: the Dart row gets `QueuedReport`, `QueuedReportStatus`, `QueuedPhoto`, `ReportRefusal`, `ReportQueueStore`.

## Do not
- Do not add a database package. A few reports in plain files need none.
- Do not store the queue in `shared_preferences` or in secure storage.
- Do not send anything, listen to the network or change a page. Those are other stories.
- Do not delete the queue at logout (`domain/queued-report.md`).
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
