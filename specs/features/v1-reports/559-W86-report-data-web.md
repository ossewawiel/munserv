---
issue: 559
story: W86
title: "The portal can load the reports of any area"
platform: web
status: pending
depends_on: [552, 555, 556, 557, 537]
touches: [web/src/features/reports, web/src/features/dashboard, web/src/shared, web/src/test/mocks]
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

# W86 · The portal can load the reports of any area (Web)

Read `domain/README.md`, `domain/area-report.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

No screen calls the hooks yet; W87 (#560), W88 (#561) and W89 (#562) do. W70 (#537) brings `DashboardTarget` and `toDashboardProblem` for the same areas and the same refusals.

## Outcome
Each tab has one hook, with types that say what can be missing.

## Acceptance criteria
- [ ] AC1 Each hook asks one route. Without a target it sends no parameter, and the server answers for the caller's own area.
- [ ] AC2 A hook asks only when a component that uses it is on the page.
- [ ] AC3 The types say what can be missing: the members of a month, a median, an address, the list of sectors. Reading one without a check fails the typecheck.
- [ ] AC4 The next page of issues keeps the old rows on the screen until the new ones are there.
- [ ] AC5 The mock server answers for a pod, a ward and a sector, and `403` for a sector that is not the caller's. Lint, typecheck, tests and build pass.

## Contract
From B110 (#551), B111 (#552) and B114 (#555), `GET /admin/reports/summary`:
```json
{"area": {"level": "ward", "id": "…", "name": "…"}, "membersSince": "…",
 "months": [{"month": "2026-12", "opened": 6, "fixed": 3, "closed": 1, "rejected": 0,
   "openAtEnd": {"total": 4, "byState": {"reported": 4}, "byType": {"pothole": 4}},
   "members": {"joined": 2, "waiting": 1, "suspended": 0}}]}
```
B115 (#556), `GET /admin/reports/issues?state=…&state=…&type=…&page=1&limit=20`: `{"area", "fixes": {"total", "reopened"}, "items": [{"id", "type", "state", "sectorName", "address", "createdAt", "ageDays"}], "pagination": {"page", "limit", "totalItems", "totalPages"}}`.
B116 (#557), `GET /admin/reports/performance`: `{"area", "confirm": {"medianDays", "issues"}, "fix": {…}, "sectors": [{"id", "name", "open", "opened", "fixed", "confirm", "fix"}]}`.
All take `wardId` or `sectorId` or neither. Compare with `specs/contracts/openapi.json` before you write the types.

## Steps
1. `web/src/shared/area/` (new): move `DashboardTarget` here as `AreaTarget`, `DashboardProblem` as `AreaProblem`, and `toDashboardProblem` as `toAreaProblem`, with its test. The dashboard uses them from here.
2. `web/src/features/reports/types.ts`: `AreaSummary`, `ReportIssuePage`, `AreaPerformance`, all `readonly`. `REPORT_SCOPES` and `REPORT_TABS` stay.
3. `web/src/features/reports/api.ts` (new): three functions. Test: `api.test.ts`, the requests with a ward, a sector and neither, and a repeated `state`.
4. `web/src/features/reports/hooks.ts` (new): `useReportSummary(target?)`, `useReportIssues(target, filter)` with `placeholderData: keepPreviousData`, `useReportPerformance(target?)`. Keys `['reports', <tab>, target ?? 'own', …]`. No second try after `403` or `404`. Test: `hooks.test.tsx`.
5. `web/src/test/mocks/handlers.ts`: the three routes, with the examples in `web/src/test/mocks/reports.ts` (new). The figures of the examples agree with each other: by state adds up to the total.

## Do not
- Do not work out a total, a median or a share in the portal.
- Do not turn a missing `members` into zeros.
- Do not change a page or a text.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
