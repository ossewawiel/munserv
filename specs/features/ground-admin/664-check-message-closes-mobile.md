---
issue: 664
story: FIX664M
title: "The app stops asking for a check that has its answer"
platform: mobile
status: completed
depends_on: [663, FIX664B, 719]
touches: [mobile/lib/features/verification, mobile/lib/features/messages, mobile/lib/shared/models]
ui: false
user_facing: true
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-26"
files_changed:
  - mobile/lib/shared/models/message.dart
  - mobile/lib/features/verification/providers/verification_providers.dart
  - mobile/lib/features/verification/providers/verification_providers.g.dart
  - mobile/lib/features/messages/presentation/pages/message_detail_page.dart
  - mobile/lib/features/messages/presentation/widgets/message_action_buttons.dart
  - mobile/lib/l10n/app_en.arb
  - mobile/lib/l10n/app_localizations.dart
  - mobile/lib/l10n/app_localizations_en.dart
tests_added:
  - mobile/test/shared/models/message_test.dart
  - mobile/test/features/messages/presentation/pages/message_detail_page_test.dart
  - mobile/test/features/verification/providers/verification_providers_test.dart
---

# #664 · The app stops asking for a check that has its answer (Mobile)

Read `domain/README.md`, `domain/message.md`, `domain/verification.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own. The evidence is in `663-verification-answers-investigation.md`; read it only if a step surprises you.

It needs `FIX664B`, which closes the messages on the server, and #663, which makes the answer arrive. It merges before M65 (#648), which draws these pages anew. `ui` is false: no part and no text is new.

## Outcome
After an answer, the ground admin comes back to a message that shows the answer and asks for nothing.

## Acceptance criteria
- [ ] AC1 After an accepted answer, the message behind the check page shows the answer and no button, without a restart. The list and the count of unread messages are fresh too.
- [ ] AC2 The answer shows in words: "Confirmed", "Not Found", "Not Fixed" or "Cannot Verify".
- [ ] AC3 A `dismissed` message shows no button.
- [ ] AC4 When somebody else answered first, the page says so as it does today, and the message then shows no button.

## Contract
From `FIX664B`, on a `verify_new_issue` or `verify_fix` message:

| Reader | `status` | `actionResult` |
|---|---|---|
| The ground admin who answered | `actioned` | `confirmed`, `not_found`, `not_fixed` or `cannot_verify` |
| Every other one, and all of them when the check expired | `dismissed` | none |

`POST /messages/{id}/action` refuses `confirm` and `cannot_verify` with `400`.

## Steps
Write each test before its code, and see it fail.
1. `mobile/lib/shared/models/message.dart`, `hasActions`: false for `dismissed` as well as for `actioned`. Test: `mobile/test/shared/models/message_test.dart` (new), one case for each status.
2. `mobile/lib/features/verification/providers/verification_providers.dart`, `submit`: when it has finished, invalidate `messagesProvider` and the whole family `messageDetailProvider`, and refresh `unreadCountProvider`. Do it after success, after "not found" and after a failure, because a `409` means that somebody else answered. Test: `verification_providers_test.dart`, one case for each of the three.
3. `mobile/lib/features/messages/presentation/pages/message_detail_page.dart`, `_buildActionedStatus`: `not_found`, `not_fixed` and `cannot_verify` show the `displayName` of `VerificationResult`. `confirmed` has its text already. Test: `mobile/test/features/messages/presentation/pages/message_detail_page_test.dart` (new): each of the four outcomes; an open check with "Verify Now"; a `dismissed` one without a button.
4. `mobile/lib/features/messages/presentation/widgets/message_action_buttons.dart`: delete the branch `confirm_verify`. The page never shows it, and the server refuses it.

## Do not
- Do not answer a check from the message page. "Verify Now" opens the check page, and that is the only way.
- Do not add a text that says who answered. New words need a canvas, and M65 (#648) can bring them.
- Do not mark a message on the phone. The server decides, and the app loads it again.
- Do not change what the buttons of an invitation or a notice send.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` before each check. It leaves one check of a new issue for Sipho.

```yaml
- id: E1
  title: The message shows the answer
  as: ground_admin
  services: [db, backend, mobile]
  url: MessageDetailPage
  steps:
    - Log in to the app as the ground admin and open the newest message.
    - Tap Verify Now, then Cannot Verify, choose I am busy right now and tap Submit.
    - Look at the message that is behind it.
  expect: The message says Cannot Verify as the action taken, and the button Verify Now is gone.
  covers: [AC1, AC2]
- id: E2
  title: A message whose check ended asks for nothing
  as: ground_admin
  services: [db, backend, mobile]
  url: MessageDetailPage
  steps:
    - Open the newest message in the app and go back without an answer.
    - Copy the id of that issue from http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications.
    - 'As the sector chief, send {"state": "confirmed"} for it at http://localhost:8080/swagger-ui/index.html#/Verifications/overrideIssueState.'
    - Open the same message in the app again.
  expect: The message is still there to read, and it has no button.
  covers: [AC3]
```
