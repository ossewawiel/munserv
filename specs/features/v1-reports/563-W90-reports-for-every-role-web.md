---
issue: 563
story: W90
title: "Ward and sector administrators open the report of their own area"
platform: web
status: pending
depends_on: [562]
touches: [web/src/features/reports, web/src/App.tsx, web/src/components/templates, web/src/locales]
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

# W90 · Ward and sector administrators open the report of their own area (Web)

Read `domain/README.md`, `domain/area-report.md`, `domain/admin-role.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

The three report pages ask for a pod admin in `App.tsx`. The menu of ward and sector roles has only the Heat Report under Reports. The server already lets them see their own area.

## Outcome
Each of the six roles finds a filled report in the menu.

## Acceptance criteria
- [ ] AC1 Each of the six roles, and a super user on a support grant, finds General under Reports. It opens the report of their own area, with all three tabs filled.
- [ ] AC2 A ward role can open the report of each sector in its ward from the table on the Performance tab. A pod role keeps its menu of wards and sectors.
- [ ] AC3 Somebody who opens the report of an area outside their own by its address reads that it is not theirs, and sees no figure of it.
- [ ] AC4 The Heat Report stays where it is for every role.
- [ ] AC5 The texts exist in three languages, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-reports/`. Draw it by `design/direction.md`. The build waits for an approved canvas. `design/canvases/pod-chief-mvp/ReportsMenuGeneral.dc.html` and `ReportsWardScope.dc.html` show the empty page of today, not the target. States needed: the menu of a sector and of a ward role with Reports open, and the page of a sector as its own administrator sees it.

## Contract
None new. `/reports/general` sends no parameter, so the server answers for the caller's own area.

## Steps
1. `web/src/App.tsx`: `/reports/general` and `/reports/sector/:sectorId` ask for `sector_admin` or higher, `/reports/ward/:wardId` for `ward_admin` or higher. Test: `web/src/App.test.tsx`, which page each role gets at each of the three addresses.
2. `web/src/components/templates/Sidebar.tsx`, `sectorNavItems`: General before the Heat Report. Test: `Sidebar.test.tsx`, the children of Reports as a whole set for each role.
3. `web/src/features/reports/ReportsPage.tsx`: the link Reports in the path at the top goes to `/reports/general`. Today it goes to `/reports`, which no route has. Test: `ReportsPage.test.tsx`, with that click, and a refusal for a sector role.
4. A story of the page as a sector admin and one as a ward admin. The three language files when a text changes, `design/registry/web.md`, and the baselines from CI: the menu of ward and sector roles changes on other pages too.

## Do not
- Do not decide in the portal whether an area is the caller's own, beyond the guard. The server answers `403`, and the page shows that.
- Do not fetch the wards and sectors for a ward or sector role. Those routes refuse them (#114).
- Do not send a person to their own report after a refusal without a word.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
pnpm test:visual
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The sector admin finds the own report
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the sector admin.
    - Open Reports in the menu and click General.
    - Click each of the three tabs.
  expect: The page is titled Ward 42 - Northcliff, and all three tabs are filled.
  covers: [AC1, AC4]
- id: E2
  title: The ward admin goes from the ward to a sector
  as: ward_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general?tab=performance
  steps:
    - Log in as the ward admin and open the address above.
    - Click Ward 42 - Northcliff in the table.
  expect: The first page is titled Test Ward North, and the click opens the report of Northcliff.
  covers: [AC1, AC2]
- id: E3
  title: Another sector is not mine
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/sector/550e8400-e29b-41d4-a716-446655440002
  steps:
    - Log in as the sector admin and open the address above.
  expect: The page says that this area is not yours and shows no number.
  covers: [AC3]
```
