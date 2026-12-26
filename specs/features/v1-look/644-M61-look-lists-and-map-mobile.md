---
issue: 644
story: M61
title: "The lists and the map of issues read at a glance"
platform: mobile
status: pending
depends_on: [642, 668]
touches: [mobile/lib/features/issues/presentation/pages/issue_list_page.dart, mobile/lib/features/issues/presentation/pages/my_reports_page.dart, mobile/lib/features/issues/presentation/pages/issue_map_page.dart, mobile/lib/features/issues/presentation/widgets/issue_filter_bar.dart, mobile/lib/features/issues/presentation/widgets/issue_card.dart, mobile/lib/features/issues/providers/issue_providers.dart]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [PhoneIssueListOpenLight, PhoneIssueListOpenDark, PhoneIssueListFilteredLight, PhoneIssueListFilteredDark, PhoneIssueListSheetLight, PhoneIssueListSheetDark, PhoneIssueListEndLight, PhoneIssueListEndDark, PhoneMyReportListLight, PhoneMyReportListDark, PhoneMyReportsEmptyLight, PhoneMyReportsEmptyDark, PhoneIssueMapPinsLight, PhoneIssueMapPinsDark, PhoneIssueMapChosenLight, PhoneIssueMapChosenDark, PhoneIssueListLargeText]
design_approved: true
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
- [ ] AC4 Everything a member can do and read here today is still there, except the heat and the coordinates in the rows, which M58 (#641) takes out.
- [ ] AC5 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`, light and dark. Their order is in `PhonePagesCanvas.json`, in the group M61. The rows are those of M58 and `signpost-phone-home`.

| Artboard, `Light` and `Dark` | Shows |
|---|---|
| `PhoneIssueListOpen`, `PhoneIssueListFiltered` | Issues without a filter, and with a state set |
| `PhoneIssueListSheet` | The sheet to choose a state |
| `PhoneIssueListEnd` | The end of the list, on its last page |
| `PhoneMyReportList`, `PhoneMyReportsEmpty` | My reports, full and empty |
| `PhoneIssueMapPins`, `PhoneIssueMapChosen` | The map, and one pin chosen |
| `PhoneIssueListLargeText` (light only) | Letters at 200% |

What the direction leaves open, and what the artboards settle:
- **Report:** "Report an issue" is the `StepActionBar` of M57, above the tabs, or at the edge where a page has no tabs. It takes the place of the floating button, so it never lies on a row. On the map it stays when a pin is chosen, so the map does not jump. The empty page has no second button: its sentence points to this one.
- **Nothing found:** with a state or a type set, the list uses `EmptyState.noResults` without its button, because "Clear filters" stands above it. Today it says that nothing was reported, which is not true then.
- **Filters:** state, type and order are three buttons of 48 that say what is set: "Reported", "All types", "Hottest first" or "Newest first". They wrap to the next line and never move sideways, so "Clear filters" is always in view. Open: a card with a border of 1 in `outline`. Set: `primaryLight` with a border of 2 in `primary`. "Clear filters" shows when a state or a type is set, takes both away, and leaves the order alone. The order is no filter: it keeps the plain look, also at "Newest first".
- **Sheet:** a question as title ("Which state?", "Which type?", "Which first?"), rows of 56 in the order of `IssueState.values` and `IssueType.values`, with the icon of the state or the type, and the chosen row in `primaryLight` with a check. It lies over the tabs, is as high as its rows need, and scrolls when that is more than the screen (`isScrollControlled`, `useRootNavigator`).
- **Scrolling:** head, report bar and tabs stay. The filters and the pages scroll away with the rows.
- **Pages:** a card of its own under the rows, with "Page 2 of 2" between two buttons of 48. A button that leads nowhere is `onSurfaceVariant` on `surfaceContainerHighest`.
- **Pins:** a round pin of 48 with the icon of its type in `text.onDark` on `primaryContainer`, and a ring of 3 in `text.onDark`. The chosen one is 60, in `secondaryContainer` with a ring in `primaryContainer`. Both themes use these colours, because the street map stays light. Heat no longer colours a pin: its number stands on the small card. The own place is a dot of 20 without an icon.
- **Small card:** the photo at 64, or the type on its square of 44 without one, then type, state, "5 days ago", the coordinates and the heat. A button of 48 closes it. "See this issue" and a tap on the card open the issue. With large letters it is at most as high as the map, and scrolls.
- **On the map:** the button for the own place is 48, radius 8, `primaryLight` with a border of 2 in `primary`, in the upper right corner. `MapCredit` of M58 stands in the upper left one. Both are 16 from the edges.
- **Later:** M25 (#418) puts its line and the waiting reports above the rows of My reports. Leave no empty place for it.

The design reviewer looks first at `pages/issue_list`, `pages/my_reports`, `pages/issue_map`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/issues/presentation/widgets/issue_filter_bar.dart`: as the artboard; its private chip and sheet use the theme. Test: `issue_filter_bar_test.dart` (new): choose a state, a type and an order, and clear. `clearFilters` in `mobile/lib/features/issues/providers/issue_providers.dart` keeps the order; today it resets it. #668 made every new filter and order start on page 1: keep that, also when the filters are cleared. Test: `issue_providers_test.dart`.
2. `mobile/lib/features/issues/presentation/pages/issue_list_page.dart`: the rows, the bar to report, the pages at the end with buttons of 48. `_PaginationFooter` takes a typed value in place of `dynamic`.
3. `mobile/lib/features/issues/presentation/pages/my_reports_page.dart`: the rows, the bar to report and the empty state.
4. `mobile/lib/features/issues/presentation/pages/issue_map_page.dart`, 352 lines: move the pins to `widgets/issue_pin.dart`, with the icon of the type on a pin of 48 and no literal white or black; `MapCredit` on the map; the small card is `IssueCard` with `mapPreview`, which gets the age, the button that opens the issue, and a close button of 48. No other variant changes. Tests of the folder stay green.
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
