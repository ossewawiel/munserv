---
issue: 629
story: W109
title: "The heat report leads with the hottest issue"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/dashboard/HeatReportPage.tsx, web/src/features/dashboard/components/HeatReportTable.tsx]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W109 · The heat report leads with the hottest issue (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The folder `dashboard` also holds the first page. W72 (#539) and W73 (#540) build that one anew, so this story leaves it alone.

## Outcome
The heat report follows the look.

## Acceptance criteria
- [ ] AC1 Each row has the type as bold name with its icon, then the state, the heat as a bar with its number, and how many members reported it.
- [ ] AC2 One sentence above the table says in plain words what heat is.
- [ ] AC3 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC4 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: the table of W103 (#623), the marks of W100 (#620), and one sentence that says what a figure shows.

The design reviewer looks first at `pages-routes--reports-heat`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/dashboard/components/HeatReportTable.tsx`: it draws a table of its own. Draw it with `DataTable` or `DataTableCard`, with the `mobile` fields; `IssueTypeBadge`, `IssueStateBadge` and `HeatIndicator` in the cells. The order stays as the server gives it. Test: `HeatReportTable.test.tsx` (new): the rows, the link to an issue, an empty list.
2. `web/src/features/dashboard/HeatReportPage.tsx`: loading, empty and error inside the card, and the sentence of AC2.
3. `web/src/locales/{en,af,zu}/translation.json`, `heatReport.*`: the sentence, from `domain/heat.md`.
4. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--reports-heat` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not touch `DashboardPage.tsx`, `StatsGrid.tsx` or the two charts.
- Do not add or take away an action, a column or a field.
- Do not change a file under `web/src/components` or `web/src/theme`. A shared part that does not fit is a finding for the summary: other pages are being built at the same time.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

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
  title: The heat report
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/heat
  steps:
    - Log in as the sector admin and open the heat report.
    - Open the first issue and go back.
    - Make the window as narrow as a phone.
  expect: The hottest issue is on top with a bar and a number, one sentence says what heat is, and nothing scrolls sideways.
  covers: [AC1, AC2, AC3]
- id: E2
  title: The heat report in dark
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/heat
  steps:
    - Switch to dark in the menu of your profile.
  expect: Bars, icons and words are all easy to see on the dark card.
  covers: [AC1]
```
