---
issue: 510
story: M47
title: "The app shows a push in its own language and opens the right page"
platform: mobile
status: pending
depends_on: [502, 509]
touches: [mobile/pubspec.yaml, mobile/android, mobile/lib/main.dart, mobile/lib/features/push, mobile/lib/l10n, mobile/lib/routing]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M47 · The app shows a push in its own language and opens the right page (Mobile)

Read `domain/README.md`, `domain/message.md` (Push) and `domain/issue-state.md` first. This handoff is complete on its own.

The server sends only data, never a text, so nothing shows unless the app makes it. The notification itself is drawn by Android, so no canvas is needed; its words stand below. M7 adds the Afrikaans and isiZulu files.

## Outcome
A member sees on the locked phone that the pothole is fixed, and one tap shows it.

## Acceptance criteria
- [ ] AC1 A push about an issue shows what its new state is, for each of the seven states. A tap opens that issue.
- [ ] AC2 A push about a check shows that an issue needs the member's check, and any other push that there is a new message. A tap on either opens Messages.
- [ ] AC3 This works while the app is open, in the background and closed. A newer push about the same issue takes the place of the older one.
- [ ] AC4 The text is in the language the member chose in the app, or in the phone's language.
- [ ] AC5 An unknown state, an empty push or one with other keys never crashes the app. It shows the general text.
- [ ] AC6 When nobody is logged in, nothing is shown. When the app is open, the message list and the count of unread messages load again.

## Contract
What arrives: `data` with `issueId` and `state`, with `issueId` alone, or empty. All values are text; `state` is `reported`, `confirmed`, `in_progress`, `fixed`, `closed`, `rejected` or `reopened`.

| Case | Title | Text |
|---|---|---|
| both | News about your report | Your report was confirmed. / Work on your report has started. / Your report was marked as fixed. / Your report was closed. / Your report was not accepted. / Your report was opened again. / The state of your report has changed. |
| `issueId` | An issue needs your check | Open your messages to see it. |
| neither | You have a new message | Open MunServ to read it. |

The last text of the first row is for `reported` and for an unknown state. Package: `flutter_local_notifications: 22.3.3`, that version exactly; 23 needs a newer Android Gradle plugin.

## Steps
Write the tests of steps 2 and 4 first.
1. `mobile/pubspec.yaml` and `mobile/android/app/build.gradle.kts`: the package, `isCoreLibraryDesugaringEnabled = true` and `coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")`. Build once. If it needs a newer Android Gradle plugin, end with `BLOCKED` and name #334.
2. `mobile/lib/features/push/domain/push_content.dart` (new, pure): from the data map and an `S` to title, text, target and a stable notification id. Keep the state as text here: `IssueState.fromString` turns an unknown value into `reported` (#61). Test: `push_content_test.dart`, all rows, an unknown state, an `issueId` that is no UUID.
3. `mobile/lib/l10n/app_en.arb`: the texts, and a name and description for the Android channel `messages`.
4. `mobile/lib/features/push/data/push_display.dart` (new): shows a content through the package, with the channel `messages`, high importance, and the id of step 2, so that the newer one replaces the older. A white icon `ic_stat_munserv` in `res/drawable-*`, made from the shape of `ic_launcher_foreground.png`; Android draws only its outline.
5. `mobile/lib/features/push/data/push_background.dart` (new): the top-level handler with `@pragma('vm:entry-point')`. It runs outside the app: it reads the tokens from `SecureStorageService` and stops without them, reads the key `locale` from shared preferences, takes the texts with `lookupS`, and falls back to English for a language the app does not have. Register it in `main.dart` only after Firebase has started.
6. `mobile/lib/features/push/providers/push_router.dart` (new): while the app is open, show the push and load the messages and the unread count again. A tap opens `/issues/<id>` or `/messages`, also when the tap started the app (`getNotificationAppLaunchDetails`). Wait until `authProvider` is authenticated, and drop the target when it is not. Test: `push_router_test.dart`.

## Do not
- Do not call the server to make the text richer. The push must show without signal too.
- Do not open the page for a verification directly. The push does not say which check it is; the message does.
- Do not add buttons, pictures or sounds to the notification.
- Do not turn a push into a message in the app. The list comes from the server.
- Do not change `IssueState`. #61 does that.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A closed app says that the pothole moves
  as: member
  services: [db, backend, web, mobile]
  url: IssueDetailPage
  steps:
    - Log in on the phone as John, report a pothole, and close the app fully.
    - Log in to http://localhost:3000/issues as the sector admin, and confirm the issue.
    - Wait for the notification, then set the issue to in progress.
    - Tap the notification.
  expect: One notification stays, says that work on the report has started, and opens that issue.
  covers: [AC1, AC3]
- id: E2
  title: A ground admin is asked for a check
  as: ground_admin
  services: [db, backend, web, mobile]
  url: MessagesPage
  steps:
    - Log in on the phone as the ground admin and lock the phone.
    - In the portal, as the sector admin, ask for a verification of a reported issue.
    - Tap the notification on the phone.
  expect: It says that an issue needs your check, and opens Messages.
  covers: [AC2, AC3]
- id: E3
  title: The text follows the language of the app
  as: member
  services: [db, backend, web, mobile]
  url: MessagesPage
  steps:
    - Set the phone's language to French, and close the app fully.
    - Change the state of one of John's issues in the portal.
  expect: The notification is in English, because the app has no French.
  covers: [AC4]
```
