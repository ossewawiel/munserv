---
issue: 438
story: W49
title: "The pod chief draws the pod's outline in Pod Settings"
platform: web
status: pending
depends_on: [428, TD338W, 434, 436, 437, 636]
touches: [web/src/features/pod-settings, web/src/features/wards-sectors, web/src/locales, design/registry]
ui: true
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

# W49 · The pod chief draws the pod's outline in Pod Settings (Web)

Read `domain/README.md`, `domain/pod.md` and `domain/boundary.md` first. This handoff is complete on its own.

It uses `useBoundaries` and `useSavePodBoundary` of W45 (#434), `BoundaryEditor` of W47 (#436) and `SaveProblemAlert` of W48 (#437).

## Outcome
A pod chief can finish the step on the pod's outline in the portal.

## Acceptance criteria
- [ ] AC1 Pod Settings shows the pod's outline on the map in place of the `Coming soon` cards, or says that none is drawn.
- [ ] AC2 The pod chief draws or changes the outline and saves it, and the setup banner drops that step.
- [ ] AC3 When the server refuses, the page says why, names the wards or sectors that fall outside, and keeps the drawing.
- [ ] AC4 The page no longer says that reports from outside the outline are refused. It links to `Wards and sectors`.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-wards-sectors/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed in Pod Settings: no outline yet, an outline that is drawn, drawing, unsaved changes, a refusal with names, loading, and the error state.

## Contract
Through W45: `useBoundaries` reads the outline, and `useSavePodBoundary` sends `PUT /pod/boundary`, pod chief only. A refusal is a `SaveProblem`; `excludes` carries the names of the wards and sectors that would fall outside.

## Steps
1. `web/src/features/pod-settings/components/PodBoundarySection.tsx` (new), with `id="boundaries"`: the read-only `BoundaryEditor` with the outline, or a text that none is drawn, and an action to draw or change it. The neighbours are the active wards and sectors. Save and Reset follow "Undoing an edit" in `design/registry/web.md`. A save shows a message through `useFeedback`. Test: `PodBoundarySection.test.tsx`: no outline, a save sends the drawn corners, a refusal keeps them, Reset brings back the saved ones.
2. `web/src/features/pod-settings/PodSettingsPage.tsx`: put the section in the place of both `BoundaryPlaceholderCard`s, with a link to `/wards-sectors`. The address `/settings/pod#boundaries`, which the setup banner uses, scrolls to the section. Test: `PodSettingsPage.test.tsx`; the three tests on the placeholder cards go.
3. Delete `BoundaryPlaceholderCard.tsx`, its test, its story, its baselines and the texts under `podSettings.boundaries` that nobody uses any more. Those texts promise that reports from outside are refused and that an issue goes to the sector it lies in. Neither is true.
4. `web/src/locales/{en,af,zu}/translation.json`, stories for each state, and a row in `design/registry/web.md`. Take the baselines from CI.

## Do not
- Do not let a pod admin reach this. Pod Settings stays behind the pod chief's guard.
- Do not promise what the outline does to a report. It only holds the wards and sectors together.
- Do not make a second editor for wards or sectors here. The link leads to their page.
- Do not mark the setup step in the browser. The server does that on a save.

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
  title: The pod chief draws the outline of the pod
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod#boundaries
  steps:
    - Log in as the pod chief and open the address above.
    - Draw or change the outline so that it holds every sector, then save.
    - Load the page again.
  expect: The outline is still there, and the page shows no "Coming soon" card.
  covers: [AC1]
- id: E2
  title: The banner goes away after the outline is saved
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "DELETE FROM pod_setup_steps WHERE step = ''pod_boundaries''"`'
    - Log in as the pod chief, and press Configure on the banner about boundaries.
    - Change the outline a little, save it, and go back to the dashboard.
  expect: The banner led to the map, and it is gone after the save.
  covers: [AC2]
- id: E3
  title: An outline that leaves a sector outside is refused
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod#boundaries
  steps:
    - Move the outline so that one sector falls outside it, then save.
    - Read the text at the top of the section, then press Reset.
  expect: The page names that sector and keeps your drawing, and Reset brings back the old outline.
  covers: [AC3]
- id: E4
  title: The page makes no false promise
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod#boundaries
  steps:
    - Read all the text about boundaries.
    - Follow the link to Wards and sectors.
  expect: Nothing says that reports are refused, and the link opens the page Wards and sectors.
  covers: [AC4]
```
