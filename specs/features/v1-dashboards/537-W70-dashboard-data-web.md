---
issue: 537
story: W70
title: "The portal can load the dashboard of any area"
platform: web
status: pending
depends_on: [530, 531]
touches: [web/src/features/dashboard, web/src/test/mocks, web/perf]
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

# W70 · The portal can load the dashboard of any area (Web)

Read `domain/README.md`, `domain/dashboard.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

No screen calls the new hook yet; W72 (#539) does. `useDashboardStats` and the page stay as they are until then, so that nothing changes for a person.

## Outcome
A screen gets everything about an area from one hook, with types that say which level has which panel.

## Acceptance criteria
- [ ] AC1 Without an argument the hook asks for the caller's own area and sends no parameter. With a ward or a sector it sends that id.
- [ ] AC2 The type of the answer differs by level: a pod has no lists, and only a sector has the two waiting counts. Reading a panel that the level does not have fails the typecheck.
- [ ] AC3 A `403` and a `404` become typed problems, so that a screen can tell "not your area" from "does not exist" and from an outage.
- [ ] AC4 The mock server answers with one example for each level, and lint, typecheck, tests and build pass.

## Contract
From B91 (#530) and B92 (#531), `GET /admin/dashboard?wardId=…` or `?sectorId=…` or without either:
```json
{"area": {"level": "sector", "id": "…", "name": "Ward 42 - Northcliff"}, "fixedThisMonth": 3,
 "stats": {"totalOpen": 4, "byState": {"reported": 2}, "byType": {"pothole": 1}, "avgResolutionDays": 9.0, "reportedThisWeek": 2},
 "unreadActionMessages": 2,
 "childAreas": [{"level": "sector", "id": "…", "name": "…", "open": 4, "fixedThisMonth": 1}],
 "oldestIssues": [{"id": "…", "type": "pothole", "state": "reported", "heat": 45, "reportCount": 1, "address": "…", "daysOpen": 7, "sectorName": "…"}],
 "hottestIssues": [], "groundAdmins": [{"sectorId": "…", "sectorName": "…", "active": 1, "minimum": 2}],
 "issuesAwaitingVerification": 1, "membersAwaitingApproval": 0}
```
Pod and ward have `childAreas`. Ward and sector have the two lists and `groundAdmins`. Only a sector has the last two. `address` and `avgResolutionDays` can be missing.

## Steps
1. `web/src/features/dashboard/types.ts`: `AreaDashboard`, a union on `area.level` of `PodDashboard`, `WardDashboard` and `SectorDashboard`, with `readonly` fields, and `DashboardProblem` with `not_your_area`, `not_found` and `unknown`. In `DashboardStats`, `area` replaces `sectorId` and `sectorName`. Leave `DashboardStats['stats']` as it is: a test of exit M9-3 builds one, and W72 (#539) deals with a missing average.
2. `web/src/features/dashboard/api.ts`: `getArea(target?: DashboardTarget)`, where `DashboardTarget` is `{ wardId: string } | { sectorId: string }`. Test: `api.test.ts` (new), the three requests.
3. `web/src/features/dashboard/dashboardProblem.ts` (new): `toDashboardProblem(error: unknown)`, with a type guard and no cast. Test: `dashboardProblem.test.ts`.
4. `web/src/features/dashboard/hooks.ts`: `useAreaDashboard(target?: DashboardTarget)`, key `['dashboard', 'area', target ?? 'own']`, not tried again after a `403` or a `404`. Test: `hooks.test.tsx` (new): the own area, a ward, a refusal that is asked once.
5. `web/src/test/mocks/handlers.ts`: `GET */admin/dashboard` answers by its parameter, and by the stored role without one, with a pod, a ward and a sector next to `mockDashboardStats` in the same file. When `web/perf/stub-answers.ts` (W36, #473) is on master, give it the new shape too.

## Do not
- Do not work out the caller's own area in the portal. The server knows it.
- Do not change `DashboardPage`, `StatsGrid` or a text.
- Do not remove the hooks for `/pod/dashboard`. Three pages still use them.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
