---
issue: 436
story: W47
title: "A map on which a boundary can be drawn"
platform: web
status: pending
depends_on: [435, 624]
touches: [web/src/components/molecules, web/src/locales, design/registry]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W47 · A map on which a boundary can be drawn (Web)

Read `domain/README.md` and `domain/boundary.md` first. This handoff is complete on its own.

No page uses the editor yet, so a tester sees it in Storybook. W48 (#437) and W49 (#438) put it on a page. It uses the three files of W46 (#435): `boundaryDrawing.ts`, `boundarySnap.ts` and `boundaryChecks.ts` in `web/src/shared/utils`.

## Outcome
A pod admin can draw an outline on the map, correct it, and sees what is still wrong with it.

## Acceptance criteria
- [ ] AC1 A click on the map adds a corner, a corner can be dragged, and a handle between two corners adds one.
- [ ] AC2 The last change can be undone, a chosen corner removed, and the drawing cleared.
- [ ] AC3 The outlines of the pod, wards and other sectors show under the drawing, and a new corner snaps to theirs.
- [ ] AC4 The map says why a drawing cannot be saved yet.
- [ ] AC5 Every action can be done with the keyboard, and the corners can be typed as coordinates.
- [ ] AC6 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-wards-sectors/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: empty map, one or two corners, a closed outline, a chosen corner, a corner that snaps, an outline that crosses itself, neighbours in view, read only, and the list of coordinates. Show it at desktop and tablet width. The three kinds of outline (pod, ward, sector) must differ by more than colour.

## Contract
No route. The component:
```ts
interface BoundaryEditorProps {
  value: readonly GeoPoint[]; onChange: (corners: readonly GeoPoint[]) => void;
  neighbours: readonly { id: string; name: string; kind: 'pod' | 'ward' | 'sector'; corners: readonly GeoPoint[] }[];
  readOnly?: boolean; tileUrl?: string;
}
```

## Steps
1. `web/src/components/molecules/BoundaryEditor.tsx` (new), on `react-leaflet`, after the pattern of `LocationPickerDialog.tsx` in the same folder: `useMapEvents` for clicks and a draggable `Marker` per corner. Leaflet takes `[latitude, longitude]`.
   - A click adds a corner. The handle halfway between two corners inserts one there. A drag moves one. Every new place goes through `snapToCorner`, with the corners of `neighbours` and `map.latLngToContainerPoint`.
   - Undo, remove and clear are `Button`s beside the map. They call the reducer of W46.
   - The map opens on the outline, else on the neighbours, else on the default centre of `LocationPickerDialog`. Move that default to a shared constant.
   - `readOnly` shows the outlines and no handles.
   Test: `BoundaryEditor.test.tsx`, with the mock of `react-leaflet` from `LocationPickerDialog.test.tsx`: a click, a drag, a handle, undo, remove, clear, and a snap each give the right corners to `onChange`.
2. `web/src/components/molecules/BoundaryCornerList.tsx` (new): the corners as a list of latitude and longitude fields, to add, change and remove by keyboard. It is the way to draw without a mouse. Test: a boundary made with the keyboard only.
3. The reason from `getDrawingProblem` shows in a live region beside the map, and only once there are 3 corners or the person tries to go on. Test: a bow tie shows the reason, and a repair takes it away.
4. `web/src/locales/{en,af,zu}/translation.json`: the texts under `boundaryEditor.*`.
5. `BoundaryEditor.stories.tsx`: one story per state on the canvas, with a `tileUrl` that is a plain data image. Real tiles change, and then the visual gate fails.
6. `design/registry/web.md`: a row for `BoundaryEditor`, and in the row of `LocationPickerDialog` change "the only map picker" to "the only picker of one point". Take the baselines from CI, as `web/CLAUDE.md` says.

## Do not
- Do not add a drawing library. This needs a few actions, and a library brings its own look and its own texts.
- Do not fetch or save in the component. A molecule takes values and gives them back.
- Do not repeat the rules of W46 here, and do not check overlap. The server answers that when the page saves.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: An outline can be drawn and corrected
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-boundaryeditor--empty
  steps:
    - Click four places on the map.
    - Drag one of the corners.
    - Drag the handle between two corners.
    - Press Undo, then choose a corner and press Remove.
  expect: The outline follows every action, and Undo takes back only the last one.
  covers: [AC1, AC2]
- id: E2
  title: A corner snaps to the neighbour
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-boundaryeditor--with-neighbours
  steps:
    - Click very close to a corner of the outline that is already there.
  expect: The new corner lands exactly on the neighbour's corner, and you can tell the pod, ward and sector outlines apart.
  covers: [AC3]
- id: E3
  title: The map says what is wrong
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-boundaryeditor--crosses-itself
  steps:
    - Read the text beside the map, then drag a corner until the lines no longer cross.
  expect: The text says that the outline crosses itself, and it goes away after the repair.
  covers: [AC4]
- id: E4
  title: It works without a mouse
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-boundaryeditor--empty
  steps:
    - Use only the Tab, arrow, Enter and number keys.
    - Type the coordinates of three corners in the list.
  expect: The outline shows on the map, and you never needed the mouse.
  covers: [AC5]
```
