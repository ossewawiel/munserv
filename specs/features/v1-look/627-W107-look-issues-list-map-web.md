---
issue: 627
story: W107
title: "The list and the map of issues read at a glance"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/issues]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W107 · The list and the map of issues read at a glance (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The marks come from W100 (#620), the table from W103 (#623). The list and the map stay two pages. A map tied to the list was an idea of another look, and the owner has not picked it.

## Outcome
Both pages about issues follow the look.

## Acceptance criteria
- [ ] AC1 In the list each issue has its type as bold name with its icon, then the place, the state, the heat and the age, and on a narrow screen it is a row of a list with the same facts.
- [ ] AC2 The filters say in words which ones are set, and one button takes them all away.
- [ ] AC3 On the map each pin has the icon of its type, and does not depend on its colour. The small card of a pin shows type, state and heat as the marks, with the way to the issue.
- [ ] AC4 The map fills the height that is left, and the buttons for the types stay in reach on a narrow screen.
- [ ] AC5 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC6 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-look/`. The rows follow "Waiting longest" on `signpost-web-today`. No reference screen shows a list with filters, or a map with pins. Needed, in light and dark: the list, wide and narrow; filters set; the map with pins, one chosen with its card; the map on a phone.

The design reviewer looks first at `pages-routes--issues`, `pages-routes--issues-map`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/issues/components/IssuesTable.tsx` and `IssuesPage.tsx`: the columns with their `mobile` fields. Test: `IssuesTable.test.tsx`.
2. `web/src/features/issues/components/IssueFilters.tsx`: as the artboard. Test: `IssueFilters.test.tsx`.
3. `web/src/features/issues/components/issuePin.ts` (new): makes the `L.divIcon` for a type, with the icon of `marks.ts` in a pin of 44, and `aria-label` with type and state. Test: `issuePin.test.ts`: every type gives another pin.
4. `web/src/features/issues/components/IssueMapCard.tsx`: the pins, a `MainCard` in place of the `Paper` with a border, and the card of a pin with `IssueTypeBadge`, `IssueStateBadge` and `HeatBadge`. Keep how W39 (#478) loads the part that is on the screen.
5. `web/src/features/issues/IssueMapPage.tsx`: the height without `calc(100vh - 220px)`: a column that fills the page.
6. `web/src/locales/{en,af,zu}/translation.json`, `issues.*`: only what the artboards add.
7. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--issues`, `pages-routes--issues-map` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not tie the map to the list, and do not put a map on the page of the list.
- Do not touch the page of one issue. W108 (#628) does that.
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
  title: The list, wide and narrow
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin and open Issues.
    - Set a filter for the state, and take it away again.
    - Make the window as narrow as a phone.
  expect: Each issue shows icon, name, place, state, heat and age on both widths, and the page says which filter is set.
  covers: [AC1, AC2, AC5]
- id: E2
  title: The map shows types without colour
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/map
  steps:
    - Open the map.
    - Press a pin.
    - Make the window as narrow as a phone.
  expect: Every pin has the icon of its type, the small card leads to the issue, and the buttons for the types stay in reach.
  covers: [AC3, AC4, AC5]
```
