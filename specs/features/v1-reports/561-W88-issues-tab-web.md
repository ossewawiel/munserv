---
issue: 561
story: W88
title: "The Issues tab lists the issues of an area with their age"
platform: web
status: pending
depends_on: [560]
touches: [web/src/features/reports, web/src/locales, design/registry/web.md]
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

# W88 · The Issues tab lists the issues of an area with their age (Web)

Read `domain/README.md`, `domain/area-report.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

W87 (#560) brought the frame of the page. The tab still shows the empty state.

## Outcome
The second tab shows which issues wait, and whether fixes hold.

## Acceptance criteria
- [ ] AC1 The tab lists the issues with type, state, sector, address and age in days, the oldest first, twenty on a page. It starts with the open ones. It names no reporter.
- [ ] AC2 The list can be limited by state and by type. Filters and page stand in the address, so a link opens the same list.
- [ ] AC3 A click on a row opens the issue, and the back button returns to the same page of the list.
- [ ] AC4 It shows how many fixes of the last twelve months reopened, out of how many. Without a fix it says so in words.
- [ ] AC5 Loading, an error with Retry and an empty result each have their own state. The texts exist in three languages, no other tab's request goes out, and lint, typecheck, tests, build, the budgets and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-reports/`. Draw it by `design/direction.md`. The build waits for an approved canvas. `design/canvases/pod-chief-mvp/ReportsMenuGeneral.dc.html` and `ReportsWardScope.dc.html` show the empty page of today, not the target. States needed: a full page of twenty, the filter panel open, a filter that finds nothing, an area without issues, a long isiZulu address, no sector column on a sector's report, fixes with some and none reopened and no fix at all; loading; an error. Show it at desktop, tablet and phone width.

## Contract
`useReportIssues(target, filter)` of W86 (#559). `address` can be missing.

## Steps
1. `web/src/features/reports/components/IssuesTab.tsx` (new) on `DataTableCard`, with `filterPanel`, `IssueTypeBadge` and `IssueStateBadge`. The server cuts the pages. A sector's own report has no column for the sector. Test: each filter and the next page as clicks, with the request that follows; the row; a missing address.
2. `web/src/features/reports/components/ReopenedFixes.tsx` (new). Test and stories: some, none reopened, no fix at all.
3. `web/src/features/reports/reportIssueFilter.ts` (new, pure): reads the filter from the address and writes it. An unknown value is ignored. A new filter goes back to page 1. Test: `reportIssueFilter.test.ts`.
4. `web/src/features/reports/ReportsPage.tsx`: the tab. Changing the tab takes the filter out of the address.
5. The three language files, `design/registry/web.md`, and the baselines from CI. Run `pnpm budgets`.

## Do not
- Do not load all issues and filter in the portal.
- Do not work out the age or a percentage of reopened fixes.
- Do not add columns, sorting or an export.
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
  title: The list starts with the oldest open issue
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general?tab=issues
  steps:
    - Log in as the pod admin and open the address above.
  expect: Open issues with type, state, sector, address and days stand there, the one with the most days first, and no person's name.
  covers: [AC1, AC4]
- id: E2
  title: A filter stays when I come back
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general?tab=issues
  steps:
    - Limit the list to potholes that are reported.
    - Click the first row.
    - Press the back button of the browser.
  expect: The issue opened, and going back shows the same list of reported potholes.
  covers: [AC2, AC3]
```
