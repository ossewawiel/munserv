---
issue: 540
story: W73
title: "Ward and sector dashboards show what needs attention"
platform: web
status: pending
depends_on: [536, 539, 478]
touches: [web/src/features/dashboard, web/src/features/issues/components, web/src/locales, design/registry/web.md]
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

# W73 · Ward and sector dashboards show what needs attention (Web)

Read `domain/README.md`, `domain/dashboard.md`, `domain/heat.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

W72 (#539) built the page and `AreaDashboard.tsx`. This story adds the panels d04, d05, d06, d07, d08 and d11.

## Outcome
The dashboard tells an administrator where to start.

## Acceptance criteria
- [ ] AC1 A ward and a sector show the five oldest and the five hottest open issues, with type, state, heat, days open and address. A click opens the issue. A ward also names the sector.
- [ ] AC2 A ward and a sector show the active ground admins against the minimum for each sector, and a sector below its minimum stands out by more than colour.
- [ ] AC3 A sector shows how many issues wait for a verification and how many members wait for approval. The second leads to the waiting members.
- [ ] AC4 A sector shows a map of its open issues. A click on one opens it. When there are more than the 500 that the server sends, the map says how many it leaves out.
- [ ] AC5 A pod shows none of these, and an empty panel says in words that nothing waits.
- [ ] AC6 The map's code loads after the page, the budget of the dashboard holds, the texts exist in three languages, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-dashboards/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: both lists full, with one issue and empty; ground admins above, at and below the minimum, for one sector and for eight; waiting counts at 0 and above; the map full, empty, loading, failed and cut at 500. Show the sector and the ward at desktop, tablet and phone width.

## Contract
The lists and counts come with `useAreaDashboard()` of W70 (#537). The map: `GET /issues/map?sectorId=…&open=true` (B33 #472, B97 (#536)) answers `{"items": IssueSummary[], "total": number}`, hottest first, at most 500.

## Steps
1. `web/src/features/dashboard/components/TopIssues.tsx` (new), used for both lists, with `IssueTypeBadge`, `IssueStateBadge` and `HeatIndicator`. `GroundAdminCoverage.tsx` and `WaitingCounts.tsx` (new). A test and stories for each: full, empty, below the minimum, a long address.
2. `web/src/features/issues/api.ts` and `hooks.ts`: `useOpenIssuesOnMap(sectorId)`, key `['issues', 'map', 'open', sectorId]`. W71 (#538) may have given `getOnMap` its filter already; if not, add it here. Test: `hooks.test.tsx`.
3. `web/src/features/dashboard/components/OpenIssuesMap.tsx` (new), on `IssueMapCard`, loaded with `lazy` and a placeholder of the same height, so that the page does not jump. A map that fails to load shows its own error and leaves the page standing. Test: with the `react-leaflet` mock of `IssueMapCard.test.tsx`.
4. `web/src/features/dashboard/components/AreaDashboard.tsx`: the panels at the level that has them, in the order of the artboard. Test: `AreaDashboard.test.tsx`: the panels of each level as a whole set.
5. `web/src/features/members/MembersPage.tsx`: open with the filter for waiting members when the address asks for it (`/members?status=pending_approval`). It does not read the address today. Test: `MembersPage.test.tsx`.
6. The three language files, `design/registry/web.md`, and the baselines from CI. Run `pnpm budgets` when it exists, and put the row in the summary.

## Do not
- Do not ask the server for each list on its own.
- Do not sort or cut a list in the portal.
- Do not import Leaflet in a file that the page loads at once. It would break the budget of milestone M3.
- Do not show who reported an issue.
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
  title: The sector admin sees where to start
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the sector admin.
    - Look at the oldest and the hottest issues, and click the hottest.
  expect: The street light is the oldest and the pothole on Beyers Naude Drive the hottest, and the click opens that pothole.
  covers: [AC1]
- id: E2
  title: The map shows only open issues of the sector
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Scroll to the map and count the markers.
    - Click a marker and follow it to the issue.
  expect: There are as many markers as open issues, none lies in Fairlands, and the click opens the issue.
  covers: [AC4]
- id: E3
  title: The people panels lead on
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Look at the ground admins and the two waiting counts.
    - Click the members who wait for approval.
  expect: The ground admins show as a number against 2, and the click opens Members with only the waiting ones.
  covers: [AC2, AC3]
- id: E4
  title: The pod has none of these
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod admin.
  expect: There is no list of issues, no ground admins panel and no map.
  covers: [AC5]
```
