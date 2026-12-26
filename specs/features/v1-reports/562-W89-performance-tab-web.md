---
issue: 562
story: W89
title: "The Performance tab shows how long issues wait and compares sectors"
platform: web
status: pending
depends_on: [561]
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

# W89 · The Performance tab shows how long issues wait and compares sectors (Web)

Read `domain/README.md`, `domain/area-report.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

W87 (#560) brought the frame of the page, W88 (#561) the second tab. This is the last tab; with it the text "No report data yet" goes.

## Outcome
The third tab shows where the time goes.

## Acceptance criteria
- [ ] AC1 The tab shows the median days from reported to confirmed and from confirmed to fixed over twelve months, each with the number of issues behind it.
- [ ] AC2 When no issue counts, it says so in words. It shows no 0 and no empty space.
- [ ] AC3 A pod and a ward show their sectors side by side, with open, opened, fixed and both medians. A sector shows no such table.
- [ ] AC4 The name of a sector opens the report of that sector.
- [ ] AC5 Loading and an error with Retry have their own state. A short sentence says what a median is, in three languages. No other tab's request goes out, and lint, typecheck, tests, build, the budgets and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-reports/`. Draw it by `design/direction.md`. The build waits for an approved canvas. `design/canvases/pod-chief-mvp/ReportsMenuGeneral.dc.html` and `ReportsWardScope.dc.html` show the empty page of today, not the target. States needed: both medians, one missing, both missing; the comparison with one, two and eight sectors, one without any issue; a sector without the table; loading; an error. Show it at desktop, tablet and phone width.

## Contract
`useReportPerformance(target)` of W86 (#559). `medianDays` and `sectors` can be missing.

## Steps
1. `web/src/features/reports/components/PerformanceTab.tsx`, `MedianDays.tsx` and `SectorComparison.tsx` (new), each with a test and stories. The table stays readable with eight sectors on a phone.
2. `web/src/features/reports/ReportsPage.tsx`: the tab. Remove `REPORT_COLUMNS`, `REPORT_DATA` and the texts `reports.empty.*` when nothing uses them. Test: `ReportsPage.test.tsx`, the third tab for a pod, a ward and a sector.
3. The three language files, `design/registry/web.md`, and the baselines from CI. Run `pnpm budgets`.

## Do not
- Do not rank the sectors or mark a worst one.
- Do not compare with a target. The pod has none.
- Do not call the median an average. The dashboard has the average, and the two differ.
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
  title: The pod's days and sectors
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general?tab=performance
  steps:
    - Log in as the pod admin and open the address above.
  expect: Two numbers of days stand there with the issues behind them, or words that none counted, and a table has Northcliff and Fairlands.
  covers: [AC1, AC2, AC3]
- id: E2
  title: From the table to the sector
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general?tab=performance
  steps:
    - Click Ward 42 - Northcliff in the table.
    - Open the tab Performance.
  expect: The page is titled Ward 42 - Northcliff and has no table of sectors.
  covers: [AC3, AC4]
```
