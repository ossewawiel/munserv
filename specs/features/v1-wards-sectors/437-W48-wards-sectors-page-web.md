---
issue: 437
story: W48
title: "Pod admins create, rename and draw wards and sectors in the portal"
platform: web
status: pending
depends_on: [428, 429, 430, TD338W, 434, 436]
touches: [web/src/features/wards-sectors, web/src/features/pod-chief, web/src/components/templates, web/src/locales, web/src/App.tsx, scripts/console/smoke.yaml]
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

# W48 · Pod admins create, rename and draw wards and sectors in the portal (Web)

Read `domain/README.md`, `domain/ward.md`, `domain/sector.md` and `domain/boundary.md` first. This handoff is complete on its own.

It uses the hooks of W45 (#434) and the `BoundaryEditor` of W47 (#436). Archiving is W50 (#439).

## Outcome
A pod admin can build the pod's wards and sectors in the portal, without a developer.

## Acceptance criteria
- [ ] AC1 Pod admins and pod chiefs reach the page `Wards and sectors` from the menu and from the setup banner. Other roles do not see it.
- [ ] AC2 The page shows every active ward and sector, in a list and on the map, and marks a sector without a boundary.
- [ ] AC3 A pod admin creates a sector with a name, a boundary and an optional ward, and it shows in the list and on the map.
- [ ] AC4 A pod admin creates a ward with or without a boundary, and renames or redraws a ward or a sector.
- [ ] AC5 When the server refuses, the page says why, names the ward or sector in the way, and keeps the drawing.
- [ ] AC6 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-wards-sectors/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: an empty pod, a pod without wards, a pod with wards, a sector without a boundary, creating a sector, creating a ward, changing one, each refusal of the server, loading, and the error state. The artboard decides how the list and the map share the page.

## Contract
Through W45: `useBoundaries`, `useCreateWard`, `useUpdateWard`, `useCreateSector`, `useUpdateSector` and `toSaveProblem`. A name has 2 to 100 characters. A sector needs a boundary, a ward does not. A `PUT` replaces everything, so a change of name must send the `boundary`, `wardId` and `archived` that were read.

## Steps
1. `web/src/features/wards-sectors/WardsSectorsPage.tsx` (new) in `DashboardLayout`, with one `PageHeader`. It lists the active wards and sectors with `DataTableCard`, and shows their outlines in a read-only `BoundaryEditor`. A sector without a boundary carries a mark and an action to draw it. Test: `WardsSectorsPage.test.tsx` for the empty pod, both kinds of pod, loading and error.
2. `web/src/features/wards-sectors/components/SectorForm.tsx` (new): name, ward (optional, active ones only) and boundary, with `react-hook-form`. The neighbours are the pod's outline, the chosen ward's outline and the other active sectors. Test: a create sends what was drawn, and a change of name keeps the boundary and the ward.
3. `web/src/features/wards-sectors/components/WardForm.tsx` (new): name and an optional boundary. The neighbours are the pod's outline and the other active wards. Test: a create without a boundary, and a redraw.
4. `web/src/features/wards-sectors/components/SaveProblemAlert.tsx` (new): one translated text per `SaveProblem`, with the names in it, as an inline `Alert` at the top of the form. The form keeps the drawing. Test: each kind.
5. `web/src/App.tsx`: the route `/wards-sectors`, behind `RoleGuard` with `pod_admin`. `Sidebar.tsx`: the item `nav.wardsSectors` for pod level, before Pod Administrators and visible before the setup is complete. Tests: the item shows for `pod_admin` and not for `ward_chief`.
6. `web/src/features/pod-chief/components/SetupBanner.tsx`: `wards_sectors` leads to `/wards-sectors`. Test: `SetupBanners.test.tsx`.
7. `web/src/locales/{en,af,zu}/translation.json` under `wardsSectors.*`, stories for the page and each form, and rows in `design/registry/web.md`. `scripts/console/smoke.yaml`: a journey that opens the page. Take the baselines from CI.

## Do not
- Do not add archiving. W50 does.
- Do not say on the page that a report outside a sector is refused, or that an issue goes to the sector it lies in. Neither is true (`domain/boundary.md`).
- Do not call Leaflet from the page. `BoundaryEditor` is the only way to a drawn outline.
- Do not hide a sector that has no boundary. Sectors from before boundaries still work.
- Do not check overlap in the browser. Show the server's answer.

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
  title: A new sector can be drawn and shows for new members
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/wards-sectors
  steps:
    - Log in as the pod admin and open Wards and sectors from the menu.
    - Create a sector, give it a name, and draw its outline on free ground.
    - Save it, and look at the list and the map.
    - Log out and open the sector list on http://localhost:3000/register.
  expect: The sector is in the list, on the map, and in the registration form.
  covers: [AC1, AC2, AC3]
- id: E2
  title: A ward can be made without an outline, and renamed
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/wards-sectors
  steps:
    - Create a ward with only a name.
    - Change its name, then draw an outline for it and save.
  expect: The ward shows with its new name and its outline.
  covers: [AC4]
- id: E3
  title: The page says why a drawing is refused
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/wards-sectors
  steps:
    - Create a sector and draw it over the one from E1.
    - Save it.
  expect: The page names the sector that is in the way, and your drawing is still there.
  covers: [AC5]
- id: E4
  title: A sector admin has no such page
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/wards-sectors
  steps:
    - Log in as the sector admin and open the address above.
  expect: The dashboard opens, and the menu has no item Wards and sectors.
  covers: [AC1]
```
