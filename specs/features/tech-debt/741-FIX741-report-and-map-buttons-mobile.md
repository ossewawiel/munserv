---
issue: 741
story: FIX741
title: "The Report and map buttons on Issues and My Reports open their pages"
platform: mobile
status: completed
depends_on: []
touches: [mobile/lib/features/issues/presentation/pages, mobile/test/features/issues/presentation/pages]
ui: false
user_facing: true
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
files_changed:
  - mobile/lib/features/issues/presentation/pages/issue_list_page.dart
  - mobile/lib/features/issues/presentation/pages/issue_map_page.dart
  - mobile/lib/features/issues/presentation/pages/my_reports_page.dart
tests_added:
  - mobile/test/features/issues/presentation/pages/issue_list_page_test.dart
  - mobile/test/features/issues/presentation/pages/issue_map_page_test.dart
  - mobile/test/features/issues/presentation/pages/my_reports_page_test.dart
  - mobile/test/features/issues/presentation/pages/routed_page_helper.dart
---

# FIX741 · The Report and map buttons on Issues and My Reports open their pages (Mobile)

Read `domain/README.md` and `domain/issue.md` first. This handoff is complete on its own. Title `fix(mobile): the Report and map buttons open their pages (#741)`; the PR body says `Plan step: none` and `Closes #741`.

Four buttons push `/issues/report` and one pushes `/issues/map`. The router (`mobile/lib/routing/app_router.dart`) matches both with `/issues/:id`, so the page of an issue called "report" or "map" opens and never gets past its spinner. Seen on a test phone at `322f8de`. The pages are at `/report` and `/map`; the buttons on Home use those and work.

## Outcome
A member who presses Report gets the report form from every page, and the map button on Issues opens the map of issues.

## Acceptance criteria
- [ ] AC1 Report on Issues, on My Reports, in the empty state of My Reports and on the map of issues opens the report form.
- [ ] AC2 The map button on Issues opens the map of issues.
- [ ] AC3 A tap on an issue still opens the page of that issue.

## Contract
None. No address in the router changes.

## Steps
Write step 1 first and see it fail.
1. Tests in `mobile/test/features/issues/presentation/pages/`: `my_reports_page_test.dart`, `issue_list_page_test.dart` and `issue_map_page_test.dart`. Pump each page in a `GoRouter` with the real paths `/issues/:id`, `/report` and `/map`, each with a page that shows a text of its own, as `verify_issue_page_test.dart` and `mobile/test/goldens/pages/page_golden_helper.dart` do. One test for each button of AC1 and AC2, and one for AC3.
2. `my_reports_page.dart` (two places), `issue_list_page.dart` and `issue_map_page.dart`: push `/report`.
3. `issue_list_page.dart`, the button with the tooltip "Map View": push `/map`.
4. Search `mobile/lib` for other pushes that match no page of their own. Name what you find in the summary.

## Do not
- Do not change a path, an order or a name in `app_router.dart`.
- Do not change how a button looks. No golden image changes.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Report opens the form from every page
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Log in and press Report on Issues, and then on My Reports.
    - Open the map of issues and press the button with the camera.
  expect: Each time the form opens at "Take a Photo".
  covers: [AC1]
- id: E2
  title: The map button on Issues opens the map
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Press the map button at the top of Issues.
    - Go back and tap an issue.
  expect: First the map with the issues shows, and then the page of that issue.
  covers: [AC2, AC3]
```
