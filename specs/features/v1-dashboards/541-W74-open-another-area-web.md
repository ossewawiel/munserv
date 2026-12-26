---
issue: 541
story: W74
title: "Pod and ward administrators open the dashboard of an area below theirs"
platform: web
status: pending
depends_on: [540]
touches: [web/src/features/dashboard, web/src/features/pod-chief, web/src/App.tsx, web/src/components/templates, web/src/locales]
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

# W74 · Pod and ward administrators open the dashboard of an area below theirs (Web)

Read `domain/README.md`, `domain/dashboard.md`, `domain/admin-role.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

`/dashboard/ward/:wardId` and `/dashboard/sector/:sectorId` exist. Their data comes from routes that only a pod chief may call, so a pod admin gets a refusal there, and a ward role cannot open them at all.

## Outcome
A row in the table of areas opens the same dashboard that the people of that area see.

## Acceptance criteria
- [ ] AC1 A click on a row in the table of child areas opens that area's dashboard, with the same panels that its own administrators see.
- [ ] AC2 A pod role can open every ward and sector, and a ward role the sectors of the ward. The menu lists the wards and sectors for a pod role as today.
- [ ] AC3 Somebody who opens an area outside their own by its address reads that it is not theirs, and sees no figure of it.
- [ ] AC4 The path at the top leads back to the caller's own dashboard. An address of an area that does not exist says so.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-dashboards/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the dashboard of a ward and of a sector as somebody from above sees it, with the path back; the page for an area that is not yours; the page for an area that does not exist. The panels are those of W72 (#539) and W73 (#540).

## Contract
Through `useAreaDashboard({ wardId })` and `useAreaDashboard({ sectorId })` of W70 (#537). The problems are `not_your_area` (`403`), `not_found` (`404`) and `unknown`.

## Steps
1. `web/src/features/dashboard/WardDashboardPage.tsx` and `SectorDashboardPage.tsx`: move them here from `web/src/features/pod-chief/`. Each reads the id from the address, calls the hook and draws `AreaDashboard`. Test for both: an answer, each problem, loading.
2. `web/src/App.tsx`: the two pages ask for `ward_admin` or higher in `RoleGuard`. After W37 (#474) they load lazily. Test: `web/src/App.test.tsx` (new): a sector admin gets neither page.
3. `web/src/features/dashboard/components/ChildAreasTable.tsx`: the name is a link to the page of that area, by its level.
4. `web/src/components/templates/Sidebar.tsx`: nothing new for ward roles; the table is their way in. Check that the entries for a pod role still open the pages.
5. Delete `WardWidgets.tsx`, `SectorWidgets.tsx`, `useWardDashboard`, `useSectorDashboard`, their part of `api.ts` and `types.ts`, their tests, their mocks and their texts. `domain/language.yaml` names `WardDashboardStats` and `SectorDashboardStats`: replace them with what is there.
6. The three language files, `design/registry/web.md`, and the baselines from CI.

## Do not
- Do not decide in the portal whether somebody may see an area, beyond the guard. The server answers `403`, and the page shows that.
- Do not send a person to their own dashboard after a refusal without a word.
- Do not touch the backend routes under `/pod/dashboard`. The plan says what happens to them.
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
  title: The pod admin opens a ward and then a sector
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod admin.
    - Click Test Ward North in the table, and there Ward 42 - Northcliff.
    - Use the path at the top to go back to the first page.
  expect: Each click opens the dashboard with the name of that area, and the last one shows the whole pod again.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The ward admin cannot open a sector outside the ward
  as: ward_admin
  services: [db, backend, web]
  url: http://localhost:3000/dashboard/sector/550e8400-e29b-41d4-a716-446655440002
  steps:
    - Log in as the ward admin and open Ward 42 - Northcliff from the table.
    - Then paste the address above.
  expect: Northcliff opens, and the pasted address says that this area is not yours, without a number.
  covers: [AC2, AC3]
```
