---
issue: 415
story: M22
title: "The queue sends itself when the signal comes back"
platform: mobile
status: pending
depends_on: [410, 411, 413, 414]
touches: [mobile/lib/features/report_queue, mobile/lib/features/issues/data, mobile/lib/shared/services, mobile/lib/app.dart, mobile/test, mobile/pubspec.yaml]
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

# M22 · The queue sends itself when the signal comes back (Mobile)

Read `domain/README.md`, `domain/queued-report.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

Nothing fills the queue until M25 (#418) connects the report page, so a member sees no change yet. The model and the store come from M21 (#414).

## Outcome
A report in the queue reaches the server without help, once, also after a lost answer or a restart.

## Acceptance criteria
- [ ] AC1 A waiting report is sent as one issue, then photo by photo, with the ids it got when it was saved. It leaves the queue only after the server confirmed the issue and every photo.
- [ ] AC2 After a stop at any point (a lost answer, a closed app), the next try goes on with the first part that is not confirmed.
- [ ] AC3 After no signal, a timeout, `408`, `429` or a 5xx, the report stays waiting. The next tries come after 2, 5, 15, 30, 60 and 120 seconds, then every 300 seconds.
- [ ] AC4 A returning connection, the app coming to the front and a new report each start a try at once and start the waits again from 2 seconds.
- [ ] AC5 After a `401` the app renews the session once and tries again. When the server refuses the renewal, the queue waits for the member's next login and loses nothing.
- [ ] AC6 After `400`, `403`, `404`, `409`, `413` or `422`, the report is refused with the server's code and message, and with the photo's id when it was a photo. It is not tried again by itself, and the next report still goes.
- [ ] AC7 One try runs at a time, oldest report first. When a report is confirmed, the issue lists load again.

## Contract
Built by B29 (#411) and B28 (#410); `201` and `200` are both success, and the app needs no other field.
- `POST /issues` with `{"id": "<report id>", "type": "pothole", "sectorId": "...", "latitude": -26.1, "longitude": 28.0, "description": "..."}`.
- `POST /issues/{report id}/photos`, multipart, with `file`, `photoId` and `submittedAt` (UTC, `2026-12-25T08:15:00Z`). B30 (#412) reads `submittedAt`; until it is built, the server ignores the field.
- A refusal has the body `{"error": {"code": "FORBIDDEN", "message": "You can only report issues in your own sector"}}`.

## Steps
Write each test before its code.
1. `mobile/pubspec.yaml`: add `connectivity_plus`, and `fake_async` as a dev dependency.
2. `mobile/lib/features/issues/data/issue_api.dart`: add `createIssue({required String id, required ReportIssueRequest request})` and `uploadPhoto({required String issueId, required String photoId, required DateTime submittedAt, required String path})`. Move the shared parts of `reportIssue` into them. `reportIssue` itself stays until M25 (#418). Tests in `issue_api_test.dart`: both calls carry the ids, and the photo carries its time.
3. `mobile/lib/features/report_queue/domain/retry_schedule.dart`: a pure `Duration retryWait(int failures)` with the waits of AC3.
4. `mobile/lib/features/report_queue/data/report_sender.dart`: `Future<SendOutcome> send(QueuedReport)`. `SendOutcome` is sealed: `Sent`, `Refused`, `TryLater`, `LoginNeeded`, each with the report as it is now. After every confirmation, call `store.save` before the next request. Read the refusal from `DioException.response`, not from `AppError`, which drops the message of a `403`. A photo file that is gone is a refusal with the code `PHOTO_MISSING`. Test: `report_sender_test.dart` with a fake `HttpClientAdapter`, so that real requests are checked: every status of AC3, AC5 and AC6, and a lost answer after the server stored the issue.
5. `mobile/lib/shared/services/connectivity_service.dart`: `Stream<void> get onBackOnline`, one event each time the phone goes from no network to a network. Test with a fake stream.
6. `mobile/lib/features/report_queue/providers/report_queue_providers.dart`: a `keepAlive` notifier `ReportQueue` with `Future<List<QueuedReport>> build()`, which loads the queue of the member in `authProvider` and starts it. Methods: `add(request, photoPaths)`, `remove(id)`, `sendNow()`.
   - One `Timer` for the next wait, cancelled in `ref.onDispose`. A `sendNow` during a try sets a flag, and the try starts again when it ends.
   - `LoginNeeded`: call `AuthNotifier.renewSession()` (M20 (#413)). `renewed`: one more try. `unreachable`: as AC3. `refused`: stop until `authProvider` is authenticated again.
   - `Sent` and complete: `store.remove`, then invalidate `issuesProvider` and `myIssuesProvider`.
   - Test: `report_queue_providers_test.dart` with `fakeAsync` and a fake store and sender: AC3 to AC5 and AC7, and a change of member during a wait.
7. `mobile/lib/app.dart`: listen to `reportQueueProvider` so that the queue runs from the start of the app, and call `sendNow()` from an `AppLifecycleListener` on resume. Keep both in a small private widget around the router. `mobile/test/widget_test.dart` must still pass.

## Do not
- Do not send in the background while the app is closed. v1 sends when the app is open (`spec.md`, decision 9).
- Do not trust the connectivity plugin to say that the server can be reached. It only starts a try.
- Do not log the description, the location or a file path.
- Do not show anything: no snackbar, badge or banner.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
