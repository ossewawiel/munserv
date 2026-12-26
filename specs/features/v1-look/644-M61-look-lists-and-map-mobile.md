---
issue: 644
story: M61
title: "The lists and the map of issues read at a glance"
platform: mobile
status: pending
depends_on: [642]
touches: [mobile/lib/features/issues/presentation/pages/issue_list_page.dart, mobile/lib/features/issues/presentation/pages/my_reports_page.dart, mobile/lib/features/issues/presentation/pages/issue_map_page.dart, mobile/lib/features/issues/presentation/widgets/issue_filter_bar.dart]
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

# M61 · The lists and the map of issues read at a glance (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The rows come from M58 (#641). M27 (#479) loads the part of the map that is on the screen, and M23 (#416) opens My Reports from a copy on the phone: keep both. After this story, M25 (#418) and M26 (#419) add waiting and refused reports to My Reports.

## Outcome
The two lists and the map follow the look.

## Acceptance criteria
- [ ] AC1 Both lists show their issues as rows of the kit, and the button to report stays in reach without hiding a row.
- [ ] AC2 The filters say in words what is set. Each is at least 48 high, and one tap takes them all away.
- [ ] AC3 On the map each pin has the icon of its type and does not depend on its colour. The small card of a pin shows type, state and age, with the way to the issue.
- [ ] AC4 Everything a member can do and read here today is still there.
- [ ] AC5 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-look/`. `signpost-phone-home` shows the row. No reference screen shows filters, pages of a list or a map. Needed, in light and dark: issues with filters set, and the sheet to choose one; the end of the list; My Reports full and empty; the map with pins and one chosen.

The design reviewer looks first at `pages/issue_list`, `pages/my_reports`, `pages/issue_map`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/issues/presentation/widgets/issue_filter_bar.dart`: as the artboard; its private chip and sheet use the theme. Test: `issue_filter_bar_test.dart` (new): choose a state, a type and an order, and clear.
2. `mobile/lib/features/issues/presentation/pages/issue_list_page.dart`: the rows, the pages at the end with buttons of 48. `_PaginationFooter` takes a typed value in place of `dynamic`.
3. `mobile/lib/features/issues/presentation/pages/my_reports_page.dart`: the rows and the empty state.
4. `mobile/lib/features/issues/presentation/pages/issue_map_page.dart`, 352 lines: move the pins to `widgets/issue_pin.dart`, with the icon of the type on a pin of 48 and no literal white or black; the small card is `IssueCard` with `mapPreview`. Tests of the folder stay green.
5. `mobile/lib/l10n/app_en.arb`: every English text of these files.
6. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `issue_list_*`, `my_reports_*` and `issue_map_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not tie the map to the list. That was an idea of another look, and the owner has not picked it.
- Do not touch the page of one issue or the report form. M62 (#645) and M63 (#646) do that.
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
  title: The list and its filters
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Log in and open Issues.
    - Set a filter for the state, and take it away again.
  expect: Each issue is a clear row, and the page says in words which filter is set.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The map shows types without colour
  as: member
  services: [db, backend, mobile]
  url: IssueMapPage
  steps:
    - Open the map from Issues.
    - Tap a pin, then its card.
  expect: Every pin has the icon of its type, and the small card leads to the issue.
  covers: [AC3, AC4]
```
