---
issue: 641
story: M58
title: "An issue on the phone is a clear row, and its way is a road"
platform: mobile
status: pending
depends_on: [640]
touches: [mobile/lib/shared, mobile/test/goldens, mobile/widgetbook, design/registry/mobile.md, mobile/lib/features/issues/presentation/widgets, mobile/lib/l10n]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp, design/directions/signpost-phone-report-light.webp, design/directions/signpost-phone-report-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M58 · An issue on the phone is a clear row, and its way is a road (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md`, with `domain/issue-state.md`, `domain/issue-type.md` and `domain/heat.md` first. This handoff is complete on its own.

The third part of the kit on the phone. The names of the widgets stay, so no page has to change.

## Outcome
The same mark means the same thing on every page, on the phone and in the portal.

## Acceptance criteria
- [ ] AC1 A state is its icon in the state's colour, then its name in the text colour. A type is its icon on a square of `tertiaryContainer` with radius 8. The icons are the ones of the portal. Their names are in sentence case: "Water leak", "In progress".
- [ ] AC2 An issue in a list is a row in a card: the type on its square, the name in bold, the state under it, and the age at the end. A name that is wider than its row breaks. Rows are divided by one thin line. The heat and the coordinates that a row shows today are gone.
- [ ] AC3 The way of an issue is a road from top to bottom. The stops it has passed are filled and checked, with the date and who did it when that is known. The next one says "Next".
- [ ] AC4 Choices are tiles, two in a row, with a large icon over a word. The chosen one has a dark border and a light green ground, and a screen reader says that it is chosen.
- [ ] AC5 Heat is a short bar with its number, and no text is set in the colour of a state, a type or a heat.
- [ ] AC6 `design/registry/mobile.md` and Widgetbook show all of it, the new texts stand in `app_en.arb`, and format, analysis, tests, goldens and the debug build pass.
- [ ] AC7 The small map has a dark green pin with its tip on the place, in light and in dark, and names OpenStreetMap.

## Visual (ui stories only)
No canvas. "Showing issues" in `design/direction.md` settles the marks. `signpost-phone-home` shows the row, `signpost-phone-report` the tiles, and `signpost-web-issue` the road, which here runs downwards.

The design reviewer looks first at `issue_card`, `issue_way`, `choice_tile`, `issue_location_map`, `pages/issue_list`, `pages/issue_detail`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/shared/theme/issue_type_icons.dart`: `IssueTypeVisuals` with the filled icons of the portal: pothole `warning`, water leak `water_drop`, sewage leak `plumbing`, traffic light `traffic`, street light `lightbulb`, illegal dumping `delete`, other `more_horiz`. New beside it, `issue_state_icons.dart`: reported `flag`, confirmed `verified`, in progress `construction`, fixed `check_circle`, rejected `block`, reopened `undo`, closed `lock`. In dark, in progress takes `TokensSemanticIssueStateDark`. Tests: `issue_type_icons_test.dart` and `issue_state_icons_test.dart`: every value has an icon, no two share one. The names: `displayName` in `mobile/lib/shared/models/issue_type.dart` and `issue_state.dart`, and of `VerificationResult` in `verification.dart` ("Not fixed"). Tests in `mobile/test/shared/models/`, `issue_state_test.dart`, `issue_type_test.dart` and `verification_test.dart`, new where they do not exist: only the first letter is a capital.
2. `mobile/lib/features/issues/presentation/widgets/issue_state_badge.dart`, `issue_type_icon.dart` and `issue_type_badge.dart`: as AC1. `IssueTypeIconCircle` is used nowhere: delete it.
3. `heat_indicator.dart`: a bar of 10 high in `secondaryContainer` on `outlineVariant`, with the number in the text colour. The muted colours go when nobody uses them.
4. `issue_card.dart`: `list` becomes a row without a card of its own, without heat and coordinates; `mapPreview` and `compact` keep their card. New `issue_rows.dart`: a `Card` around rows with one line between them. Test: `mobile/test/features/issues/presentation/widgets/`. `IssueListPage`, `MyReportsPage` and `HomePage` need only this wrapper now: change the one line.
5. `issue_timeline.dart`: becomes `issue_way.dart`, with `IssueWay` and a function `issueWay(history)` that follows the rule of W101 (#621): what is left after `reported` and `reopened` is confirmed, in progress, fixed; after `confirmed` in progress, fixed; after `in_progress` fixed; after the others nothing. Test: one case for each state. The page of an issue uses it.
6. `mobile/lib/shared/widgets/choice_tile.dart` (new): at least 98 high, icon at 34, `Semantics(selected: …)`.
7. `mobile/lib/shared/widgets/map_credit.dart` (new): `MapCredit`, the words "© OpenStreetMap" at 14 in `onSurfaceVariant` on the colour of a card, radius 4, 4 above and below, 8 at the sides. The licence of the map asks for it, and the portal shows it. `issue_location_map.dart`: the pin in `primaryContainer` in both themes, because the map stays light, with its tip on the place; `MapCredit` in the upper left corner, 8 from the edges, where "Tap to expand" never meets it; its words move to `app_en.arb`. Test: `issue_location_map_test.dart`: pin, tip and credit. M61 (#644) and M62 (#645) put `MapCredit` on the large maps.
8. `mobile/lib/l10n/app_en.arb`: "Next", "Not yet". Registry, use cases, `mobile/test/goldens/kit_guidelines_test.dart`.
9. Make the pictures anew with `flutter test test/goldens --update-goldens`, and look at each one before you commit it.

## Do not
- Do not change the value of a state, a type or a level of heat.
- Do not guess who did a step. Without a name, only the date shows.
- Do not move the choice of a type in the report form to tiles yet. M63 (#646) does that.
- Do not show a distance to the issue. The app has the place, but no story asks for it.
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
  title: The list reads without colour
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Log in and open Issues.
    - Read type, state and age of the first rows.
  expect: Each row has an icon on a cream square, a bold name, a state with icon and word, and an age at its end.
  covers: [AC1, AC2, AC5]
- id: E2
  title: The road of an issue
  as: member
  services: [db, backend, mobile]
  url: IssueDetailPage
  steps:
    - Open an issue that is confirmed.
  expect: The road runs downwards, the stops passed are filled with a date, and one stop says Next. The small map has a dark green pin and names OpenStreetMap.
  covers: [AC3, AC7]
- id: E3
  title: The tiles in the catalogue
  as: none
  services: [mobile]
  url: Widgetbook
  steps:
    - Open the files of the pull request.
    - Look at the pictures of the choice tile.
  expect: The chosen tile has a dark border and a light green ground, the others do not.
  covers: [AC4]
```
