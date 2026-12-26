---
issue: 539
story: W72
title: "Every administrator lands on a dashboard of their own area"
platform: web
status: pending
depends_on: [537, 624]
touches: [web/src/features/dashboard, web/src/features/pod-chief, web/src/locales, design/registry/web.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC7]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W72 · Every administrator lands on a dashboard of their own area (Web)

Read `domain/README.md`, `domain/dashboard.md`, `domain/admin-role.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

Today a pod admin, a ward admin and a ward chief see an empty page (#136), and a pod chief sees other figures than a sector admin. This story builds the frame and the panels d01, d02, d03, d09, d10 and d12. W73 (#540) adds the lists and the map. It closes #136: write `Closes #136` in the PR.

## Outcome
All six roles see a filled page after login.

## Acceptance criteria
- [ ] AC1 Each of the six roles, and a super user on a support grant, lands on the dashboard of their own area, and the page names that area.
- [ ] AC2 Fixed this month is the first figure on the page, for every role.
- [ ] AC3 Every role sees the open issues by state and by type, reported this week, the average days to fix and the unread action messages. The last one leads to Messages.
- [ ] AC4 A pod and a ward show a table of their child areas with the open issues and those fixed this month.
- [ ] AC5 When nothing was fixed in the last 90 days, the average says so in words. It shows no 0 and no empty space.
- [ ] AC6 The pod chief still sees the numbers of members, administrators, ground admins, wards and sectors, and the banners for an unfinished set-up.
- [ ] AC7 Loading, an error with Retry, and an area without issues each have their own state. The texts exist in English, Afrikaans and isiZulu, and lint, typecheck, tests, build, the budgets and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-dashboards/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the dashboard of a pod, a ward and a sector, each full, loading, with an error, and for an area without issues; no fix in 90 days; the pod chief's extra numbers and the set-up banners. Fixed this month stands on top. Leave room for the lists and the map of W73 (#540). Show it at desktop, tablet and phone width.

## Contract
Through `useAreaDashboard()` of W70 (#537). The five numbers for the pod chief come from `usePodDashboard`, which only a pod chief may call (#114).

## Steps
1. `web/src/features/dashboard/components/`: `FixedThisMonth.tsx`, `ChildAreasTable.tsx` and `UnreadMessages.tsx` (new), each with a test and a story for a number, for 0 and for a long isiZulu name. `ChildAreasTable` takes the rows and fetches nothing.
2. `web/src/features/dashboard/components/StatsGrid.tsx`: `avgResolutionDays` becomes optional in `types.ts`, and a missing one shows the text of AC5. **Keep the text** `value={stats.avgResolutionDays}` in this file and leave `StatsGrid.test.tsx` as it is: exit M9-3 names both. Put new cases into `StatsGrid.noFigure.test.tsx`.
3. `web/src/features/dashboard/components/AreaDashboard.tsx` (new): takes an `AreaDashboard` and draws the panels of its level in the order of the artboard. W74 (#541) uses it for other areas.
4. `web/src/features/dashboard/DashboardPage.tsx`: `useAreaDashboard()` for every role; the banners as today; below the panels, for a pod chief, the five numbers. Delete `useDashboardStats` and `dashboardApi.getStats`. Test: `DashboardPage.test.tsx`: one case for each of the six roles and the support grant with the mock answer of its level, fixed this month before every other figure in the page, an error, and still no request to `/pod/dashboard` for a pod admin.
5. `web/src/features/pod-chief/components/PodChiefWidgets.tsx`: keep only the five numbers. The four about issues are now in the panels. Update its test.
6. `web/src/locales/{en,af,zu}/translation.json` under `dashboard.*`; `design/registry/web.md`; the first journey in `scripts/console/smoke.yaml` names the new page. Take the baselines from CI, as `web/CLAUDE.md` says.
7. When `web/perf/` (W36, #473) is on master, run `pnpm budgets` and put the row of the dashboard in the summary.

## Do not
- Do not branch on the role to choose panels. The level in the answer decides.
- Do not add up or average anything in the portal.
- Do not draw a chart with a new package. The two charts are there.
- Do not send the pod chief's request for anybody else (#114).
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
  title: The pod admin's dashboard is no longer empty
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod admin.
  expect: The first figure is Fixed this month, and below it are open issues by state and type and a table with a ward and a sector.
  covers: [AC1, AC2, AC3, AC4]
- id: E2
  title: The ward admin sees the ward
  as: ward_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the ward admin.
    - Click the number of unread messages.
  expect: The page names Test Ward North and shows its figures, and the click opens Messages.
  covers: [AC1, AC3, AC4]
- id: E3
  title: The sector admin sees no made-up average
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the sector admin and look at the average days to fix.
    - Fix the street light issue on Doreen and Cross Roads, and open the dashboard again.
  expect: Before the fix it says that nothing was fixed, or gives a number above 0. After it there is a number, and Fixed this month is one higher.
  covers: [AC2, AC5]
- id: E4
  title: The pod chief keeps the numbers about people
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod chief.
  expect: The same page as for the pod admin shows, with members, administrators, ground admins, wards and sectors below it.
  covers: [AC1, AC6]
```
