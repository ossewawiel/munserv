---
issue: 627
story: W107
title: "The list and the map of issues read at a glance"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/issues, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [WebIssues, WebIssuesDark, WebIssuesFilters, WebIssuesFiltersDark, WebIssuesNoMatch, WebIssuesNoMatchDark, WebIssuesPhone, WebIssuesPhoneDark, WebIssuesPhoneFilters, WebIssuesPhoneFiltersDark, WebIssuesTablet, WebIssuesTabletDark, WebIssueMap, WebIssueMapDark, WebIssueMapPin, WebIssueMapPinDark, WebIssueMapPhone, WebIssueMapPhoneDark, WebIssueMapPhonePin, WebIssueMapPhonePinDark]
design_approved: true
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
- [ ] AC1 In the list each issue has its type as bold name with its icon, then the place (not before the server sends one, see Visual), the state, the heat and the age, and on a narrow screen it is a row of a list with the same facts.
- [ ] AC2 The filters say in words which ones are set, and one button takes them all away.
- [ ] AC3 On the map each pin has the icon of its type, and does not depend on its colour. The small card of a pin shows type, state and heat as the marks, with the way to the issue.
- [ ] AC4 The map fills the height that is left, and the buttons for the types stay in reach on a narrow screen.
- [ ] AC5 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise. Three things change: the age stands above the date, an empty list without a filter says "No issues reported yet" in place of "No results found", and the hint of a pin is a card that opens by a press.
- [ ] AC6 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`. Each has a light one and a dark one, with `Dark` at the end of its name. Their order is in `WebPagesCanvas.json`, on the page W107.

| Artboard | Shows |
|---|---|
| `WebIssues`, `WebIssuesTablet`, `WebIssuesPhone` | The list at 1440, 820 and 390. The first has the mouse on a row and the keyboard on a name |
| `WebIssuesFilters`, `WebIssuesPhoneFilters` | Two filters set |
| `WebIssuesNoMatch` | Filters set, and no issue matches |
| `WebIssueMap`, `WebIssueMapPin` | The map with the keyboard on a pin, and with one pin chosen and two types off |
| `WebIssueMapPhone`, `WebIssueMapPhonePin` | The same at 390 |

What the direction leaves open, and what the artboards settle:
- **Columns:** photo of 48, type, state, heat, created. The second line of "Created" is the date, below the age. An issue without a photo leaves its cell empty. The name of the type is a link to the issue, so the keyboard reaches it. Its accessible name starts with the type and adds state and date. A click on the row stays.
- **Age:** whole days between two dates of the calendar, without an upper limit: "Today", "1 day ago", "12 days ago". `formatRelativeTime` cannot make it: after 7 days it gives a date. The list and the card of a pin use the same helper of step 1.
- **List form:** type is `title`, heat and created are `second`, state is `mark`. The photo is `hidden`: its place is the page of the issue.
- **Filters:** "State" and "Type" are two choices with their names above them, which share the line with "Map", up to 304 each. A value that does not fit ends in an ellipsis (the fields need `min-width: 0`), because the line below spells it out. "Map" stands right, in the second style, with an arrow after its word. Below them one line of 14 says "Showing only: Reported, Pothole", with the button "Clear" of today. It stays when nothing matches, so the empty state has no button. When no filter is set and the list is empty, only "No issues reported yet" stands there.
- **Pin:** 48 square with the icon of the type, on `primaryContainer`, with the icon and a border in `common.white`. The streets stay light in both themes. The chosen pin is 60, on `secondaryContainer`, with its icon in `onSecondaryContainer`. The pin with the keyboard, the mouse or the choice lies above the others. The gap of 2 between a pin and its ring is filled with `primaryContainer`, so the ring shows on the light streets.
- **Card of a pin:** a press or Enter opens it, in place of the hint under the mouse. The word "Heat" stands before its bar, and its button is "Open issue". When it opens, the focus goes into it. It closes by its button of 48, by Escape and by a press on the map, and the focus goes back to the pin. From `sm` it is 264 wide above the pin, and the map moves until all of it shows. The map also moves below `sm`, so the chosen pin stays above the card. Below `sm` it lies at the bottom, 8 from each side, above the name of the map's source. The buttons for the types go away while it is open.
- **Types:** the bar stands 24 right of the map. Below `sm` it lies on the map, 8 from the top right corner. The map is at least 468 high, so all seven buttons show, and a lower window scrolls. The first view leaves room for the bar. Each button keeps its name as a hint.
- **Map buttons:** zoom is 48 square, and "© OpenStreetMap" is 14 and stays a link. While the map loads, one grey block fills its place. A failure shows `ErrorState` there.
- **Open:** the list gets no address from the server, so the artboards draw no place. When the summary carries one, it is the second line under the type.

The design reviewer looks first at `pages-routes--issues`, `pages-routes--issues-map`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/issues/IssuesPage.tsx`: the columns with their `mobile` fields, and the two empty states. Test: `IssuesPage.test.tsx` (new). `web/src/features/issues/components/issueAge.ts` (new): the whole days since a date. Test: `issueAge.test.ts`: the same day, one day over midnight, and 12 days. No page uses `components/IssuesTable.tsx`: delete it with its test.
2. `web/src/features/issues/components/IssueFilters.tsx`: as the artboard. Test: `IssueFilters.test.tsx`.
3. `web/src/features/issues/components/issuePin.ts` (new): makes the `L.divIcon` for a type, with the icon of `marks.ts` in a pin of 48, and `aria-label` with type and state. Test: `issuePin.test.ts`: every type gives another pin.
4. `web/src/features/issues/components/IssueMapCard.tsx`: the pins, a `MainCard` in place of the `Paper` with a border, and the card of a pin with `IssueTypeBadge`, `IssueStateBadge`, `HeatBadge`, the date of today and the button to the issue. Test: `IssueMapCard.test.tsx` (new): Enter opens the card, Escape closes it. Keep how W39 (#478) loads the part that is on the screen.
5. `web/src/features/issues/IssueMapPage.tsx`: the height without `calc(100vh - 220px)`: a column that fills the page.
6. `web/src/locales/{en,af,zu}/translation.json`, `issues.*`: only what the artboards add, with "No issues reported yet" and the age in its plural forms.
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
  expect: Each issue shows icon, name, state, heat and age on both widths, and the page says which filter is set.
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
