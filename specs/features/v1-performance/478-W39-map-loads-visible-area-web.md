---
issue: 478
story: W39
title: "The portal's issue map loads the part that is on the screen"
platform: web
status: pending
depends_on: [472]
touches: [web/src/features/issues, web/src/test/mocks]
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

# W39 · The portal's issue map loads the part that is on the screen (Web)

Read `domain/README.md`, `domain/issue.md` (the map area) and `web/CLAUDE.md` first. This handoff is complete on its own.

Today the page asks for the 100 hottest issues of the pod and never again. With more issues than that, a street can look clean and be full of holes. `ui` is false: the markers, the map and the messages keep their look. The new look of this page comes later.

## Outcome
An administrator sees the issues of the part of the map that is on the screen.

## Acceptance criteria
- [ ] AC1 The map opens fitted on the hottest issues, as today.
- [ ] AC2 After a move or a zoom, the map shows the issues inside the part that is on the screen. The old markers stay until the new ones are there.
- [ ] AC3 The map does not move by itself after it has opened, also not when a type is switched off.
- [ ] AC4 When the first request fails, the page shows today's error message with Retry. When a later one fails, the markers stay.
- [ ] AC5 Lint, typecheck, tests and build pass.

## Contract
From B33 (#472): `GET /issues/map?west&south&east&north`, all four sides or none. It answers `{"items": IssueSummary[], "total": number}`, hottest first, at most 500 items.

## Steps
1. `web/src/features/issues/types.ts`: `interface MapArea { west; south; east; north }` and `interface IssueMapResult { items: IssueSummary[]; total: number }`.
2. `web/src/features/issues/api.ts`: replace `getAllForMap` with `getOnMap(area: MapArea | null)`. Without an area it sends no sides.
3. `web/src/features/issues/hooks.ts`: `useIssuesForMap(area: MapArea | null)`, key `['issues', 'map', area]`, `placeholderData: keepPreviousData`, `staleTime` as today. `useUpdateIssueState` already refreshes every key that starts with `issues`. Test: `hooks.test.tsx`: no sides for `null`; the four sides for an area; the old items stay while the next area loads.
4. `web/src/features/issues/mapArea.ts` (new): `toMapArea(bounds)` turns Leaflet's bounds into a `MapArea`, moved outwards to 3 decimals, so that a tiny move asks for nothing new, and kept within -180 to 180 and -90 to 90. Test: `mapArea.test.ts`.
5. `web/src/features/issues/components/IssueMapCard.tsx`: a new prop `onAreaChange(area: MapArea)`, called from `useMapEvents({ moveend })`. `FitBounds` moves the map once, for the first issues that are not empty, and never again. Test: `IssueMapCard.test.tsx` (new), with the `react-leaflet` mock of `LocationPickerDialog.test.tsx`.
6. `web/src/features/issues/IssueMapPage.tsx`: hold the area in state, starting at `null`. Draw the map as soon as there is data, and keep it mounted. Show the spinner only while there is no data, and the error only when there is an error and no data. Test: `IssueMapPage.test.tsx` (new): AC1 to AC4, with a second answer that fails for AC4.
7. `web/src/test/mocks/handlers.ts`: `GET */issues/map`, before the handler of one issue, whose path would also match.

## Do not
- Do not show `total` or a message that there are more issues. The new look decides where that goes.
- Do not group markers, and do not add a package.
- Do not send `sectorId`. Today the map shows the whole pod.
- Do not ask on `move` or `zoom`. They fire many times during one gesture; `moveend` fires once.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The map opens on the issues and follows a move
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/map
  steps:
    - Log in as the sector admin and open the issue map.
    - Zoom in on one street.
    - Drag the map to a place next to it.
    - Zoom out again until you see the whole town.
  expect: The map opens around the issues, and after each move the markers of the visible part are there.
  covers: [AC1, AC2]
- id: E2
  title: The map stands still when a type is switched off
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/map
  steps:
    - Zoom in on one street.
    - Switch one type of issue off, and on again.
  expect: Only the markers of that type go and come back. The map does not move.
  covers: [AC3]
- id: E3
  title: Markers stay when the connection drops
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/map
  steps:
    - Open the issue map and wait for the markers.
    - Switch off the network of your computer.
    - Drag the map a little.
    - Reload the page after you switch the network on again.
  expect: Without network the markers that were there stay, and after the reload the map works again.
  covers: [AC4]
```
