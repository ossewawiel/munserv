---
issue: 638
story: M55
title: "The goldens see every page of the app"
platform: mobile
status: pending
depends_on: [637]
touches: [mobile/test/goldens]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC2, AC3, AC4]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp, design/directions/signpost-phone-report-light.webp, design/directions/signpost-phone-report-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M55 · The goldens see every page of the app (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

M54 (#637) built the frame: `page_golden_helper.dart` and the fixed data. This story fills it, and closes the door behind it.

## Outcome
No page of the app can change without a picture that shows it.

## Acceptance criteria
- [ ] AC1 Each other page has a golden in light and in dark: the map of issues, the map of one issue, the photos, messages, one message, profile, the application to become a ground admin, the invitation, and the check of an issue.
- [ ] AC2 A test fails when a file `*_page.dart` in `mobile/lib/features` has no golden, and names the file.
- [ ] AC3 The pull request shows that test red with one golden taken out, and green with it.
- [ ] AC4 Each page shows real content from fixed data, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas. This story draws nothing new. The reviewer checks that each page is whole and has content.

The design reviewer looks first at the new pictures, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/test/goldens/pages/map_pages_golden_test.dart`, `message_pages_golden_test.dart`, `profile_page_golden_test.dart`, `ground_admin_pages_golden_test.dart` and `verification_page_golden_test.dart` (new), with the helper of M54 (#637).
2. `mobile/test/goldens/fixtures.dart`: messages of three types, one that waits for an answer and one that was answered; an invitation; a check of a new issue.
3. `mobile/test/goldens/every_page_has_a_golden_test.dart` (new): lists `lib/features/**/*_page.dart` with `dart:io`, and looks for `goldens/pages/<name>_light.png` and `_dark.png`, where `<name>` is the file's name without `_page.dart`, or starts with it. Rename pictures of M54 (#637) when they do not fit.
4. Plant the fault: take out one picture, keep the red lines for the summary, put it back.
5. Make the pictures anew with `flutter test test/goldens --update-goldens`, and look at each one before you commit it.

## Do not
- Do not write a list of exceptions in the test. A page without a picture is the defect.
- Do not fix a page that looks wrong. Say it in the summary: its own story follows.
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
  title: The new pictures are whole pages
  as: none
  services: [mobile]
  url: MessagesPage
  steps:
    - Open the files of the pull request.
    - Look at the pictures of messages, profile and the check of an issue.
  expect: Each picture shows a whole page with content, once light and once dark.
  covers: [AC1, AC4]
- id: E2
  title: The app is as it was
  as: member
  services: [db, backend, mobile]
  url: MessagesPage
  steps:
    - Log in and open messages, profile and the map.
  expect: Everything looks and works as before this change.
  covers: [AC4]
```
