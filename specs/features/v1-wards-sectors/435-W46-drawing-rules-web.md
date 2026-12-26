---
issue: 435
story: W46
title: "The drawing rules work without a map"
platform: web
status: pending
depends_on: []
touches: [web/src/shared/utils]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W46 · The drawing rules work without a map (Web)

Read `domain/README.md` and `domain/boundary.md` first. This handoff is complete on its own.

W47 (#436) builds the map on top of this. Nothing else uses it yet.

## Outcome
Everything that drawing a boundary decides can be tested without a map.

## Acceptance criteria
- [ ] AC1 Functions add a corner, move one, insert one between two others, remove one and undo the last change. None of them changes its input.
- [ ] AC2 A corner that lands within 12 pixels of a neighbour's corner takes exactly that corner's place.
- [ ] AC3 The same checks as on the server say whether a drawing can be saved: at least 3 corners, at most 500, no crossing lines, at least 1 hectare.
- [ ] AC4 Lint, typecheck, tests and build pass.

## Contract
None.

## Steps
Write each test before its code.
1. `web/src/shared/utils/boundaryDrawing.ts` (new): `interface Drawing { corners: readonly GeoPoint[]; past: readonly (readonly GeoPoint[])[] }` and `drawingReducer(state, action)`. The actions are `add`, `move` (index, point), `insert` (after index, point), `remove` (index), `clear`, `undo` and `load`.
   - Every action but `undo` and `load` puts the old corners in `past`. `undo` without a past changes nothing.
   - An index that does not exist changes nothing.
   Test: `boundaryDrawing.test.ts`, one case per action, `undo` after each, and that the input is still equal to a frozen copy.
2. `web/src/shared/utils/boundarySnap.ts` (new): `snapToCorner(point, candidates, toPixels, distance = SNAP_DISTANCE_PX)`. `toPixels` comes from the caller, so no map is needed. It returns the nearest candidate within 12 pixels, or the point itself. Test: at 12 and 13 pixels, two candidates in reach, none.
3. `web/src/shared/utils/boundaryChecks.ts` (new): `getDrawingProblem(corners): DrawingProblem | null`, with `too_few_corners`, `too_many_corners`, `crosses_itself` and `too_small`, checked in that order.
   - Lines cross when two that are not neighbours share a point. Touching counts.
   - For the surface, turn degrees into metres around the first corner: 111,320 m per degree of latitude, and that times the cosine of the latitude per degree of longitude. The limit is 10,000 square metres. The server counts the same way.
   Test: 2, 3, 500 and 501 corners, a bow tie, a horseshoe, a triangle that passes, and a square of 90 m and one of 110 m.

## Do not
- Do not import Leaflet or React here.
- Do not check overlap or the outer boundary. The server does, and the page shows its answer.
- Do not add a geometry library. These three files are all that the drawing needs.
- Do not repeat the first corner at the end.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
