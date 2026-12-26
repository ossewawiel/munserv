---
issue: 479
story: M27
title: "The app's issue map loads the part that is on the screen"
platform: mobile
status: pending
depends_on: [472]
touches: [mobile/lib/features/issues, mobile/test/features/issues]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M27 · The app's issue map loads the part that is on the screen (Mobile)

Read `domain/README.md`, `domain/issue.md` (the map area) and `mobile/CLAUDE.md` first. This handoff is complete on its own.

Today the map draws `allIssuesListProvider`: the 20 issues of the list page that was open last. #413, #416, #417 and #418 also change `issue_providers.dart` or the pages of this feature; keep what they left. `ui` is false: the markers, the map and the card keep their look.

## Outcome
A member sees the issues around the place that they look at.

## Acceptance criteria
- [ ] AC1 The map opens at the middle of the member's sector's issues, as today.
- [ ] AC2 After a move or a zoom, the map shows the sector's issues inside the part that is on the screen, not only the 20 of the list page.
- [ ] AC3 A type or a state that is chosen on the list also holds on the map.
- [ ] AC4 The markers, the position of the map and the chosen issue stay while new issues load, and when loading fails.
- [ ] AC5 Format, analysis, tests and the debug build pass.

## Contract
From B33 (#472): `GET /issues/map` with `west`, `south`, `east` and `north`, all four or none, and optional `sectorId`, `state` and `type` in wire form (`water_leak`, `in_progress`). It answers `{"items": [IssueSummary], "total": 812}`, hottest first, at most 500 items.

## Steps
1. `mobile/lib/features/issues/domain/map_area.dart` (new, Freezed): `MapArea(west, south, east, north)`, with `MapArea.around(...)`, which moves the four sides outwards to 3 decimals, so that a tiny move asks for nothing new. `mobile/lib/features/issues/domain/issue_map_result.dart` (new, Freezed): `items`, `total`, `fromJson`. Tests: `map_area_test.dart`, `issue_map_result_test.dart`.
2. `issue_api.dart`: `getIssuesOnMap({required String sectorId, MapArea? area, IssueState? state, IssueType? type})`. Use `toApiString()` of both enums. `IssueFilter.toQueryParameters` sends `.name`, which the server refuses for `waterLeak`; do not reuse it. Test: `issue_api_test.dart`, the query for no area, for an area and for `water_leak` with `in_progress`.
3. `issue_repository.dart`: `getIssuesOnMap`, a `Result`, with the thumbnail links through `_urlTransformer`, as in `getIssues`. Test: `issue_repository_test.dart`.
4. `issue_providers.dart`: a notifier `IssuesOnMap` in place of `allIssuesList`.
   - `build()` loads without an area for the sector, state and type of `issueFilterStateProvider`. It watches only those three, not the page.
   - `showArea(MapArea area)` loads that area. Until the answer is there, and when it fails, the state keeps the old issues.
   - An answer that arrives after a newer request was sent is dropped.
   Test: `issue_providers_test.dart`: each of these rules, and that a new list page asks for nothing.
5. `issue_map_page.dart`: watch the new provider. In `MapOptions.onPositionChanged`, wait 300 ms after the last change with a `Timer?`, then call `showArea` with `camera.visibleBounds`. Cancel the timer in `dispose`. The map stays mounted once it is drawn: take `initialCenter` from the first issues only. Retry invalidates the new provider.
   Test: `mobile/test/features/issues/presentation/pages/issue_map_page_test.dart` (new): opens in the middle of the first issues; one call after a drag, not one for each frame; the chosen issue's card stays while new issues load; the markers stay after a failure.

## Do not
- Do not raise the limit of the list, and do not change the list page.
- Do not show `total` or a message that there are more issues, and do not group markers. The new look decides that.
- Do not store issues of the map on the phone. The map stays blank without signal (`v1.md`, Offline).
- Do not change `IssueFilter.toQueryParameters`. The wrong wire values of the list are a bug of their own.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The map follows the member
  as: member
  services: [db, backend, mobile]
  url: IssueMapPage
  steps:
    - Log in as the member and open the issue map.
    - Zoom in on one street.
    - Drag the map to a place next to it.
    - Zoom out until you see the whole sector.
  expect: The map opens at the issues of the sector, and after each move the markers of the visible part are there.
  covers: [AC1, AC2]
- id: E2
  title: A chosen type also holds on the map
  as: member
  services: [db, backend, mobile]
  url: IssueMapPage
  steps:
    - Open the issue list and choose the type Pothole.
    - Open the map from the list.
    - Drag the map a little.
  expect: The map shows potholes only, before and after the drag.
  covers: [AC3]
- id: E3
  title: Nothing disappears when the signal drops
  as: member
  services: [db, backend, mobile]
  url: IssueMapPage
  steps:
    - Open the map and tap a marker.
    - Switch the phone to airplane mode.
    - Drag the map a little.
  expect: The markers and the card of the issue stay on the screen.
  covers: [AC4]
```
