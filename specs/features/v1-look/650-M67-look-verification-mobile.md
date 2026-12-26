---
issue: 650
story: M67
title: "A check on site is one question with two answers"
platform: mobile
status: pending
depends_on: [642]
touches: [mobile/lib/features/verification/presentation]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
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
- [ ] AC3 Yes is the main button and no the second one, both at the bottom and as wide as the screen. Saying no asks for the reason, as today.
- [ ] AC4 Everything a member can do and read here today is still there.
- [ ] AC5 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-look/`. No reference screen shows a check. Needed, in light and dark: a check of a new issue, a check of a fix, with a photo and a note filled in, the reason after a no, and a failure. Leave room for the photos of M53 (#593).

The design reviewer looks first at `pages/verify_issue_*`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/verification/presentation/pages/verify_issue_page.dart`, 404 lines: move the facts to `widgets/verification_subject_card.dart`, the photo and the note to `widgets/verification_evidence_card.dart`, and the dialog for the reason to `widgets/cannot_verify_dialog.dart`. The page keeps the data and the sending.
2. The two answers in a `StepActionBar`: the main button and the second one above or below it, as the artboard shows. Busy keeps the words.
3. `ErrorDisplay` in place of the text `Error: …`, and `LoadingRows` while it loads.
4. Test: `mobile/test/features/verification/presentation/pages/verify_issue_page_test.dart` (new): yes, no with a reason, no without one, a failure that keeps the note; for a new issue and for a fix.
5. `mobile/lib/l10n/app_en.arb`: English texts that are left in these files.
6. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `verify_issue_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not make the photo or the note required.
- Do not change what an answer does to the state of an issue. The server decides that.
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
    - Tap no, look at the reasons, and cancel.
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
  expect: Both show on their card, and the two buttons stay in reach.
  covers: [AC2]
```
