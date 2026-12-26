---
issue: 623
story: W103
title: "Tables are calm on a wide screen and lists on a narrow one"
platform: web
status: pending
depends_on: [622]
touches: [web/src/components, web/src/theme, web/e2e/visual, design/registry/web.md, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [WebTableMedium, WebTableMediumDark, WebTablet, WebTabletDark, WebTableAll, WebTableAllDark, WebTableMembers, WebTableMembersDark, WebTableSearch, WebTableSearchDark, WebTableFilters, WebTableFiltersDark, WebTableFiltersSet, WebTableFiltersSetDark, WebTableNoMatch, WebTableNoMatchDark, WebTableEmpty, WebTableEmptyDark, WebTableLoading, WebTableLoadingDark, WebTableError, WebTableErrorDark, WebNarrowTable, WebNarrowTableDark, WebNarrowTableTools, WebNarrowTableToolsDark, WebNarrowTableTabs, WebNarrowTableTabsDark, WebNarrowTableFilters, WebNarrowTableFiltersDark, WebNarrowTableNoMatch, WebNarrowTableNoMatchDark, WebNarrowTableEmpty, WebNarrowTableEmptyDark, WebNarrowTableLoading, WebNarrowTableLoadingDark, WebNarrowTableError, WebNarrowTableErrorDark]
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W103 · Tables are calm on a wide screen and lists on a narrow one (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md`, and the skill `web-data-table` first. This handoff is complete on its own.

The sixth part of the kit. Seven pages and sections use `DataTableCard`, so one change reaches them all.

## Outcome
All lists of the portal look and work the same, on every screen.

## Acceptance criteria
- [ ] AC1 A table is one card, with the names of the columns at 14 in the second text colour, and rows of at least 56, each with one bold name and one thin line between them.
- [ ] AC2 On a narrow screen each row is a row of a list, with the bold name, a second line and what waits. Nothing scrolls sideways.
- [ ] AC3 Search, filters, tabs, sorting, choosing a page and the actions of a row work as today, and each is at least 48 high.
- [ ] AC4 A table that loads shows grey rows, an empty one says why with one sentence, and one that fails says what went wrong with a button to try again. All three stay inside the card.
- [ ] AC5 `design/registry/web.md` is up to date, the gate checks these parts, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`. Each has a light one and a dark one, with `Dark` at the end of its name. Their order is in `WebCanvas.json`, on the page W103.

| Artboard | Shows |
|---|---|
| `WebTableAll` | Tabs, search, filters, sorting and pages in one card. A story in Storybook, not a page |
| `WebTableMembers` | Tabs, the actions of a row with a hint, pages |
| `WebTableSearch` | Search, filters, sorting, and the keyboard on an action |
| `WebTableFilters`, `WebTableFiltersSet` | The panel of filters, nothing set and two set |
| `WebTableNoMatch`, `WebTableEmpty`, `WebTableLoading`, `WebTableError` | The four states, inside the card |
| `WebTableMedium`, `WebTablet` | At 1024 and at 820: the list in a card below 960, with search and sorting, and with tabs and pages |
| `WebNarrowTable` | At 390: the list, down to the choice of page |
| `WebNarrowTableTools`, `WebNarrowTableTabs` | At 390: search, one filter set and sorting, and the tabs as one choice |
| `WebNarrowTableFilters`, `WebNarrowTableNoMatch`, `WebNarrowTableEmpty`, `WebNarrowTableLoading`, `WebNarrowTableError` | At 390: the panel, and the four states |

What the direction leaves open, and what the artboards settle:
- **Table:** the head is 48 high and a row about 65. The name is 16/700, every other cell 14. A column that sorts shows two small arrows, and one arrow when it is the order. The row under the mouse takes `surfaceContainerLow` in light and `surfaceContainer` in dark.
- **Actions:** buttons of 48 on `primaryLight`, with the name as a hint and as the accessible name. The way of today, one icon per action, stays.
- **Tabs:** 56 high, with a line of 4 in `primary` below the open one.
- **Form:** the width of the card chooses it, not the width of the window. From 960 the card holds a table, below it a list. So a table never leaves its card. When the tabs do not fit on one line of the card, they become the choice "Show" of the list form, also above a table: the seven tabs of Members in isiZulu need a window of about 1240. A list of the rail that docks beside the page (from `lg`) can turn a table into a list. Below `lg` that list lies over the page, and the card keeps its width (W102).
- **List:** the tabs become one choice, named "Show". The names of the columns are gone, so sorting gets a line of its own below the filters: a choice with the name "Sort by" above it, and a button that turns the order around. A second line that is only a number or a date gets the name of its column before it. The mark stands left and the actions right, on the last line. The choice of page is back, "Page 1 of 10", next. From `sm` the search, the filters and the main button share one line, and a choice is at most 360 wide. Below `sm` each takes the whole width, and so does the panel of filters.
- **States:** tabs, search and filters stay in place. A loading table keeps the names of its columns. No match offers "Clear search", or "Clear filters" when one is set. The error offers "Try again", so `DataTableCard` needs two optional props, `error` and `onRetry`, handed to `ErrorState`.

The design reviewer looks first at `organisms-datatablecard`, then the pages with a table, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/components/organisms/DataTable.tsx`: the look of the rows and the names of the columns. A new optional field `Column.mobile`: `title`, `second`, `mark` or `hidden`. In a card below 960 each row becomes a list row from it: a list for a screen reader too, with the actions at its end. Without the field the first column is the title and the others are second lines, so no page has to change now. Measure the card with a `ResizeObserver` before the first paint, and draw one form only. Where nothing can be measured, as in jsdom, it is the table. Test: `DataTable.test.tsx`, both forms, with a card of 959 and of 960.
2. `web/src/components/organisms/DataTableCard.tsx`: the bar with tabs, search and filters; the panel of filters; the choice of page. The state in the address stays as it is. Measure the tabs as step 1 measures the card, again after a change of language. Test: all of `DataTableCard.test.tsx` stays green, and tabs wider than the card become the choice.
3. Same file: loading, empty and error inside the card, with `TableSkeleton`, `EmptyState` and `ErrorState`.
4. `web/src/components/molecules/Pagination.tsx` is used by no page: delete it with its story, unless the card of step 2 uses it.
5. Give the seven tables their `mobile` fields only when the plain rule reads badly. That is one line per column in `web/src/features/*`. The page stories do the rest.
6. `web/e2e/visual/kit.spec.ts`: add `organisms-datatablecard`. Add a story with a card of 358, one of 872, and one of 960 with seven long tabs. Update `design/registry/web.md`.
7. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Do not sort, search or filter in the browser what the server does.
- Do not change the name of a parameter in the address.
- Do not hide an action or a column on a phone without a place where it still is.
- Do not draw stripes, or boxes around rows.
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
  title: The members in a table and as a list
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Open Members.
    - Sort by a column, search for a name, and set a filter.
    - Make the window as narrow as a phone.
  expect: Everything works as before, and on the narrow window each member is a row of a list without scrolling sideways.
  covers: [AC1, AC2, AC3]
- id: E2
  title: A search without a match says so
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Search for letters that no name has.
  expect: The card stays, and one sentence says that nobody matches.
  covers: [AC4]
```
