---
issue: 637
story: M54
title: "The goldens see the first nine pages, whole and in both themes"
platform: mobile
status: completed
depends_on: [480, 719]
touches: [mobile/test/goldens, mobile/lib/features/issues/presentation/widgets]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC2, AC3, AC4]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp, design/directions/signpost-phone-report-light.webp, design/directions/signpost-phone-report-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed:
  - mobile/lib/features/home/presentation/pages/home_page.dart
  - mobile/lib/features/issues/presentation/pages/issue_list_page.dart
  - mobile/lib/features/issues/presentation/pages/my_reports_page.dart
  - mobile/lib/features/issues/presentation/widgets/issue_card.dart
  - mobile/test/goldens/fixtures.dart
  - mobile/test/goldens/goldens/page_*.png
tests_added:
  - mobile/test/goldens/pages/page_golden_helper.dart
  - mobile/test/goldens/pages/auth_pages_golden_test.dart
  - mobile/test/goldens/pages/home_page_golden_test.dart
  - mobile/test/goldens/pages/issue_pages_golden_test.dart
  - mobile/test/goldens/pages/report_page_golden_test.dart
---

# M54 · The goldens see the first nine pages, whole and in both themes (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The goldens draw single widgets. From here on they draw pages. The pages keep the look they have today: this story records it, so that the next stories show what they change. M55 (#638) adds the other pages.

## Outcome
A reviewer can look at nine whole pages without a phone.

## Acceptance criteria
- [ ] AC1 Each of these pages has a golden in light and in dark: email login, PIN login, change password, PIN set-up, home, issues, My Reports, the page of an issue, and the report form with one for each of its four steps.
- [ ] AC2 Each page shows real content from fixed data, with the head and, where the app shows them, the tabs. No golden shows an error or a page that still loads.
- [ ] AC3 The goldens are the same on every day and on every machine: the clock, the place and the pictures are fixed.
- [ ] AC4 Format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas. This story draws nothing new. The reviewer checks that each page is whole, has content, and uses the two typefaces.

The design reviewer looks first at all new pictures, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/test/goldens/pages/page_golden_helper.dart` (new): `pumpPage(tester, page, dark: …, overrides: […], height: 844)`, on top of `pumpGolden`. It gives the page a `GoRouter` that knows only this page, the phone's safe area, and overrides for `authProvider` with a member of the sector Fairlands. A long page gets a taller surface, so that the golden shows all of it.
2. `mobile/test/goldens/fixtures.dart`: a page of five issues in different states and types with fixed dates, the detail of one with a history of three states and two photos, and a member. Widgetbook shares this file: keep what it uses.
3. `mobile/test/goldens/pages/auth_pages_golden_test.dart`, `home_page_golden_test.dart`, `issue_pages_golden_test.dart` and `report_page_golden_test.dart` (new). Override the providers, not the repositories. For the report form, go to each step as a user does.
4. Ages such as "2 days ago" come from `DateTime.now()`. Give the widgets that write them an optional parameter `now`, which the golden sets. That is the only change in `mobile/lib`.
5. Photos use the package `network_image_mock`, which is there. A map draws no tiles in a test: that is fine, its pin shows.
6. Make the pictures anew with `flutter test test/goldens --update-goldens`, and look at each one before you commit it.

## Do not
- Do not fix a page that looks wrong. Say it in the summary: its own story follows.
- Do not start the whole app in a golden. One page at a time keeps a picture stable.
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
  url: HomePage
  steps:
    - Open the files of the pull request.
    - Look at the pictures of home and of the report form.
  expect: Each picture shows a whole page with letters, icons and content, once light and once dark.
  covers: [AC1, AC2]
- id: E2
  title: The app is as it was
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Log in and open home, issues and the report form.
  expect: Everything looks and works as before this change.
  covers: [AC3]
```
