---
issue: 646
story: M63
title: "A report asks one question at a time"
platform: mobile
status: pending
depends_on: [642, 400]
touches: [mobile/lib/features/issues/presentation/pages/report_issue_page.dart, mobile/lib/features/issues/presentation/widgets/location_step.dart, mobile/lib/features/issues/presentation/widgets/report]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC7]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [PhoneReportPhotoEmptyLight, PhoneReportPhotoEmptyDark, PhoneReportPhotoThreeLight, PhoneReportPhotoThreeDark, PhoneReportTypeOpenLight, PhoneReportTypeOpenDark, PhoneReportTypeChosenLight, PhoneReportTypeChosenDark, PhoneReportPlaceLight, PhoneReportPlaceDark, PhoneReportPlaceBusyLight, PhoneReportPlaceBusyDark, PhoneReportPlaceRefusedLight, PhoneReportPlaceRefusedDark, PhoneReportCheckLight, PhoneReportCheckDark, PhoneReportCheckKeyboardLight, PhoneReportCheckKeyboardDark, PhoneReportSendingLight, PhoneReportSendingDark, PhoneReportFailedLight, PhoneReportFailedDark, PhoneReportLargeText, PhoneReportTypeLargeText]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M63 · A report asks one question at a time (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The frame of a step comes from M59 (#642) and the tiles from M58 (#641). M10 (#400) has made the photo step camera only. After this story, M25 (#418), M26 (#419) and M52 (#592) build on these steps: waiting without signal, correcting a refused report, and the suggestion of a type.

## Outcome
The report form looks and feels like the reference screen, on all four steps.

## Acceptance criteria
- [ ] AC1 Each of the four steps opens with one question as its title and has one main button at the bottom that says what comes next, such as "Next: where is it?".
- [ ] AC2 The type is chosen from tiles, two in a row, with a large icon over a word. The chosen one has a dark border and a light green ground.
- [ ] AC3 The photo step shows the photos taken and how to take another. The step for the place shows the map with the pin, and the coordinates below it.
- [ ] AC4 The last step shows everything that will be sent, with a way to change each part, and the main button sends it.
- [ ] AC5 While the report is being sent the button says so, and a failure keeps all that was entered.
- [ ] AC6 Everything a member can do and read here today is still there.
- [ ] AC7 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`, light and dark. Their order is in `PhonePagesCanvas.json`, in the group M63. The type step follows `signpost-phone-report`, without "From your photo", which M52 (#592) brings.

| Artboard, `Light` and `Dark` | Shows |
|---|---|
| `PhoneReportPhotoEmpty`, `PhoneReportPhotoThree` | Step 1 without a photo, and with three |
| `PhoneReportTypeOpen`, `PhoneReportTypeChosen` | Step 2 before and after the choice |
| `PhoneReportPlace`, `PhoneReportPlaceBusy`, `PhoneReportPlaceRefused` | Step 3 with the place, while it looks for it, and without permission |
| `PhoneReportCheck`, `PhoneReportCheckKeyboard` | Step 4, and with the keyboard open |
| `PhoneReportSending`, `PhoneReportFailed` | While it is sent, and when that failed |
| `PhoneReportLargeText`, `PhoneReportTypeLargeText` (light only) | Letters at 200% |

What the direction leaves open, and what the artboards settle:
- **Questions and buttons:** "What does it look like?" leads to "Next: what is wrong?", "What is wrong?" to "Next: where is it?", "Where is it?" to "Next: check your report", and "Is this right?" to "Send report".
- **Main button:** without a photo it says "Take a photo" and opens the camera, so an empty step 1 has one button. On steps 2 and 3 it is off until there is a type or a place: `onSurfaceVariant` on `surfaceContainerHighest`, so its words stay readable.
- **Scrolling:** the frame of M59. The arrow row and the main button stay, the question goes with the cards. The field scrolls above the keyboard.
- **Photos:** squares, two in a row in one card, each with a button of 48 to remove it, `primaryLight` with a border of 2 in `primary`. The last square is "Take another", and it is gone at five.
- **Types:** two tiles in a row. When the phone's letters are larger than 130%, one in a row, because the longest words do not fit in half the width.
- **Place:** `IssueLocationMap` without a tap, which brings its own margin of 16, below it "Where you are now" with the coordinates. The app has no address before a report is sent. The map comes from M58 (#641): a difference inside it is no finding. Without permission it says "The app is not allowed to see where you are". The other failure of today, no place found, looks the same and says "We could not find where you are".
- **Last step:** "Change" leads to that step, and the main button goes on from there step by step. It stands below its text when both do not fit beside each other.
- **Sending:** the main button keeps its colours and says "Sending your report" beside the ring. "Change", the arrow back and the field are off, and so is the back gesture.
- **Failure:** `FormErrorBanner` above the cards, and the page scrolls up to it. It says what went wrong and that nothing is lost, and stays until the next try. It has no button, because "Send report" is there.
- **Later:** M52 marks a tile, and puts its text between "Description" and the field. Leave no empty place for it.

The design reviewer looks first at `pages/report_issue_*` against `signpost-phone-report`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/issues/presentation/pages/report_issue_page.dart` has 725 lines. Move its private steps to `mobile/lib/features/issues/presentation/widgets/report/`: `photo_step.dart`, `type_step.dart` and `review_step.dart`, and `location_step.dart` beside them. The page keeps the data, the order and the sending.
2. `type_step.dart`: `ChoiceTile`s from `IssueType.values`, "other" last, one in a row above 130%. Test: `type_step_test.dart` (new): choose one, choose another, and a screen reader hears which one is chosen.
3. `photo_step.dart`: as the artboard. The number of photos, their size and the camera stay as they are. Literal black and white go.
4. `location_step.dart`: as the artboards, with an `ErrorDisplay` with its own icon and title (M57) for each of the two failures that it knows today. The sentence that one can adjust the place goes: only "Refresh location" can.
5. `review_step.dart`: rows with a button to change, which leads back to that step. Test: `review_step_test.dart` (new).
6. The page: the main button says what comes next; after sending, the message says "Your report was sent"; a failure shows in the banner, also the one of a member without a sector; `debugPrint` goes. Test: `report_issue_page_test.dart`: from the first step to a sent report, a failure that keeps the type, and while it is sent, no way back.
7. `mobile/lib/l10n/app_en.arb`: every English text of these files, with the four questions.
8. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `report_issue_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not add a step, and do not make a field required that is not.
- Do not bring the choice of a photo from the phone's gallery back. M10 (#400) took it out.
- Do not build the suggestion from a photo, or a report that waits.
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
  title: A report from start to end
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Start a report and take a photo.
    - Choose a type, confirm the place, and look at the last step.
    - Change the type from there, and send.
  expect: Each step asks one question with one wide button, and the report shows in My Reports with the changed type.
  covers: [AC1, AC2, AC3, AC4, AC6]
- id: E2
  title: A failure keeps the report
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Fill in a report up to the last step.
    - Switch on airplane mode and send.
  expect: A sentence says what went wrong, and photo, type and place are still there.
  covers: [AC5]
```
