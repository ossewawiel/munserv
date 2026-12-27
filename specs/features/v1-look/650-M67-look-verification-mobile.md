---
issue: 650
story: M67
title: "A check on site is one question with two answers"
platform: mobile
status: pending
depends_on: [642, 663]
touches: [mobile/lib/features/verification/presentation]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [PhoneCheckNewLight, PhoneCheckNewDark, PhoneCheckFixLight, PhoneCheckFixDark, PhoneCheckFilledLight, PhoneCheckFilledDark, PhoneCheckKeyboardLight, PhoneCheckKeyboardDark, PhoneCheckReasonLight, PhoneCheckReasonDark, PhoneCheckReasonFixLight, PhoneCheckReasonFixDark, PhoneCheckSendingLight, PhoneCheckSendingDark, PhoneCheckFailedLight, PhoneCheckFailedDark, PhoneCheckLargeText]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M67 · A check on site is one question with two answers (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

After this story, M53 (#593) puts the photos of the issue on this page, for a ground admin who checks a new report.

## Outcome
The page for a check on site follows the look.

## Acceptance criteria
- [ ] AC1 The page opens with one question that says what to check: is the issue there, or is the fix good.
- [ ] AC2 Below it lie the type, the place with its map, and what was reported. Then come the photo and the note, which stay optional.
- [ ] AC3 Yes is the main button and no the second one, both at the bottom and as wide as the screen whenever the keyboard is closed. The second one opens the choices of #663, and at a check of a fix "Not fixed" is the first.
- [ ] AC4 Everything a member can do and read here today is still there.
- [ ] AC5 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`, light and dark. Their order is in `PhonePagesCanvas.json`, in the group M67.

| Artboard, `Light` and `Dark` | Shows |
|---|---|
| `PhoneCheckNew` | A check of a new issue, with a known address |
| `PhoneCheckFix` | A check of a fix, with coordinates only |
| `PhoneCheckFilled`, `PhoneCheckKeyboard` | A photo and a note, scrolled to the end, and with the keyboard open |
| `PhoneCheckReason`, `PhoneCheckReasonFix` | The choices after the second button: five for a new issue, six for a fix |
| `PhoneCheckSending`, `PhoneCheckFailed` | While the answer is sent, and when that failed |
| `PhoneCheckLargeText` (light only) | Letters at 200% |

What the direction leaves open, and what the artboards settle:
- **Question:** it is the title in the head: "Is the issue there?", or "Is the fix good?".
- **Answers:** a `StepActionBar` with "Yes, it is there" or "Yes, it is fixed" lowest, and "No, or I can't check" above it. The second one says both, for a new issue and for a fix, because its choices hold both: "Not fixed" is a no, and "I am busy right now" is not.
- **Scrolling:** the head and the two answers stay, and the cards scroll.
- **Keyboard:** while it is open, the bar with the answers is gone, because a small phone has no room for both. The field stands above the keyboard with its name. The key with the check or a tap beside the field closes the keyboard, and the bar comes back.
- **First card:** the type on its square as card title (a name that is wider than its row breaks), then `IssueLocationMap`, which brings its own margin of 16, the address or else the coordinates, and "What was reported" with the description. A tap on the map opens the large one, so the button "View on map" goes. Without a description that part is gone. The map comes from M58 (#641): a difference inside it is no finding.
- **Second card:** "Your photo and note", and "Both are optional. They help the municipality." Camera and Gallery stand beside each other, or below each other when their words do not fit. A photo is 200 high, with a button of 48 to remove it, `primaryLight` with a border of 2 in `primary`.
- **Room for M53 (#593):** the photos of the report get a card of their own between these two. Leave no empty place for it.
- **Choices:** a dialog with a title, one row of 56 for each of `VerificationAnswer.noAnswers(type)` from #663, in its order, then "Cancel" and the main button below each other, the main one last. A new issue asks "What is the reason?", with "Send the reason". A fix asks "What is your answer?", with "Send your answer", because "Not fixed" is no reason. The chosen row is `primaryLight`. Until a row is chosen, the main button is `onSurfaceVariant` on `surfaceContainerHighest`. With large letters the rows scroll, and the title and the buttons stay.
- **Sending:** the main button keeps its colours and says "Sending your answer" beside the ring. The second one is off.
- **Failure:** `FormErrorBanner` above the cards, and the page scrolls up to it. It says what went wrong and that photo and note are still there, and stays until the next try. It has no button, because the answers are there. When the check itself is not found, it says so in the same place.
- **Loading, and an issue that does not load:** the same head, `LoadingRows` or `ErrorDisplay`, and no bar.

The design reviewer looks first at `pages/verify_issue_*`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/verification/presentation/pages/verify_issue_page.dart`, about 400 lines: move the facts to `widgets/verification_subject_card.dart`, the photo and the note to `widgets/verification_evidence_card.dart`, and the dialog with the choices to `widgets/verification_answer_dialog.dart`. The page keeps the data and the sending as #663 left them.
2. The two answers in a `StepActionBar`: the main button, and the second one above it. Busy keeps the words. The bar is gone while `MediaQuery.viewInsetsOf(context).bottom` is above 0. The field gets `TextInputAction.done`, because a field of three lines has no key that closes the keyboard.
3. `ErrorDisplay` in place of the text `Error: …`, `LoadingRows` while it loads, and `FormErrorBanner` in place of the message after a failed answer.
4. Test: `mobile/test/features/verification/presentation/pages/verify_issue_page_test.dart` (from #663): its tests stay, with the new words. Add: the rows, the title and the main button of the dialog, no sending before a row is chosen, a failure that keeps the note, and the bar that goes with the keyboard and comes back; for a new issue and for a fix.
5. `mobile/lib/l10n/app_en.arb`: English texts that are left in these files.
6. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `verify_issue_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not make the photo or the note required.
- Do not change which answer a choice sends (#663), or what it does to the state of an issue. The server decides that.
- Do not add or take away an action or a fact.
- Do not change a file under `mobile/lib/shared` or `mobile/lib/shell`. A shared widget that does not fit is a finding for the summary: other pages are being built at the same time.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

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
```yaml
- id: E1
  title: A check of a new issue
  as: ground_admin
  services: [db, backend, mobile]
  url: VerifyIssuePage
  steps:
    - Log in as the ground admin and open a message that asks for a check.
    - Tap the button to check it.
    - Tap the button "No, or I can't check", look at the choices, and cancel.
  expect: One question stands on top, the facts follow, and two wide buttons are at the bottom.
  covers: [AC1, AC3, AC4]
- id: E2
  title: A photo and a note
  as: ground_admin
  services: [db, backend, mobile]
  url: VerifyIssuePage
  steps:
    - Take a photo and type a note.
    - Scroll up and down.
  expect: Both show on their card. The two buttons go while the keyboard is open, and come back when it closes.
  covers: [AC2]
```
