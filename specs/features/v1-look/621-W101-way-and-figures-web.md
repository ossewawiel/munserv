---
issue: 621
story: W101
title: "The way of an issue is a road, and figures are large"
platform: web
status: pending
depends_on: [620]
touches: [web/src/components, web/src/theme, web/e2e/visual, design/registry/web.md, web/src/features/issues, web/src/features/dashboard/components, web/src/features/pod-chief/components, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp, design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W101 · The way of an issue is a road, and figures are large (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md`, with `domain/issue-state.md` first. This handoff is complete on its own.

The fourth part of the kit. It replaces `HorizontalTimeline`, and dresses `StatCard` and the two charts of the dashboard. The first page itself is built anew by W72 (#539), which then uses these parts. The bar that compares two numbers has no user yet: the first story that needs it builds it.

## Outcome
The way of an issue and the figures on every page have the look of the reference screens.

## Acceptance criteria
- [ ] AC1 The way of an issue is a road with a stop for each state it has passed, filled and checked, with the date and who did it when that is known. The next stop says "Next", and the ones after it "Not yet".
- [ ] AC2 An issue that was rejected or closed shows no next stop. One that was reopened shows each stop it passed, and then the way that is left.
- [ ] AC3 On a narrow screen the road runs from top to bottom. A person who uses a screen reader hears it as a list with the state, the date and which stop is now.
- [ ] AC4 A figure is large, with its meaning under it in words. The coloured tiles are gone.
- [ ] AC5 Shares of a whole are one bar, with a legend that has icon, name and number. The bar of open issues by state and by type is drawn so.
- [ ] AC6 `design/registry/web.md` is up to date, the gate checks these parts, the new texts exist in English, Afrikaans and isiZulu, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. Match `signpost-web-issue` for the road, and `signpost-web-today` for the large figure and for the bar with its legend. The exact sizes are in `design/directions/look.css`, under `.way`, `.big` and `.stk`.

The design reviewer looks first at `features-issues-issueway`, `molecules-statcard`, `molecules-sharebar`, the first page and the page of an issue, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/issues/components/issueWay.ts` (new): `issueWay(history)` returns the stops, each `passed`, `next` or `later`. Passed: the entries of the history, in order. What is left after the last state: `reported` and `reopened` have confirmed, in progress, fixed; `confirmed` has in progress, fixed; `in_progress` has fixed; `fixed`, `rejected` and `closed` have nothing. Test: `issueWay.test.ts`, one case for each state, and an empty history.
2. `web/src/features/issues/components/IssueWay.tsx` (new): an ordered list; `aria-current="step"` on the last passed stop; a stop of 34 on a road of 8, `primaryContainer` in light and `primary` in dark, what is left in `divider`; the note under the date. Vertical below `md`. A word that is wider than its place breaks (`overflow-wrap: anywhere`, `hyphens: auto`, `min-width: 0` on its box), and the letters do not get smaller. A story with a short way, a rejected one and a reopened one. Test: `IssueWay.test.tsx`.
3. `web/src/features/issues/IssueDetailPage.tsx`: use it. Delete `HorizontalTimeline.tsx` with its test, and `StateHistory.tsx`, which nobody uses.
4. `web/src/components/molecules/StatCard.tsx`: a card with the value in the variant `figure`, then `title` as text and `subtitle` as second line. The prop `colored` goes. `trend` keeps its arrow, in the text colour. Its users are `StatsGrid.tsx`, `PodChiefWidgets.tsx`, `WardWidgets.tsx` and `SectorWidgets.tsx`: only take out `colored`. Test: `StatCard.test.tsx` (new).
5. `web/src/components/molecules/ShareBar.tsx` (new): one bar of 52 with a part per value, a gap of 2 between parts, a legend as a list, and a sentence as accessible name. A part with 0 is left out of the bar and stays in the legend. Story and test.
6. `web/src/features/dashboard/components/IssuesByStateChart.tsx` and `IssuesByTypeChart.tsx`: `ShareBar` in place of the rows with `LinearProgress`.
7. `web/src/locales/{en,af,zu}/translation.json`: `issues.way.*`. `design/registry/web.md`. `web/e2e/visual/kit.spec.ts`: `features-issues-issueway`, `molecules-statcard`, `molecules-sharebar`.
8. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Keep the text `value={stats.avgResolutionDays}` in `StatsGrid.tsx`, and leave `StatsGrid.test.tsx` as it is. Exit M9-3 names both.
- Do not add a package for charts.
- Do not guess who did a step. Without a name, only the date shows.
- Do not arrange the first page anew. W72 (#539) does that.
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
  title: The road of an issue
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin and open an issue that is confirmed.
    - Look at the road.
    - Make the window as narrow as a phone.
  expect: The stops passed are filled and checked with a date, the next one says Next, and on a narrow window the road runs downwards.
  covers: [AC1, AC3]
- id: E2
  title: The first page has large figures and two bars
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Open the first page.
    - Look at the figures and at the two bars.
  expect: Each figure is large with words under it, and each bar has a legend with icon, name and number.
  covers: [AC4, AC5]
```
