---
issue: 620
story: W100
title: "States, types and heat are marks you can read without colour"
platform: web
status: pending
depends_on: [619]
touches: [web/src/components, web/src/theme, web/e2e/visual, design/registry/web.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W100 · States, types and heat are marks you can read without colour (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md`, with `domain/issue-state.md`, `domain/issue-type.md` and `domain/heat.md` first. This handoff is complete on its own.

The third part of the kit. The names of the parts and their props stay, so no page has to change. The app gets the same icons in M58 (#641).

## Outcome
The same mark means the same thing on every page.

## Acceptance criteria
- [ ] AC1 A state is its icon in the state's colour, then its name in the text colour. All seven states have their own icon.
- [ ] AC2 A type is its icon on a square of `tertiaryContainer` with radius 8, in the same place wherever a type shows, and all seven types have their own icon.
- [ ] AC3 The status of a member is an icon and a word in the same way. No text anywhere is set in the colour of a state, a status or a heat.
- [ ] AC4 Heat is a short bar with its number beside it in the text colour.
- [ ] AC5 A button that filters by type is 48 high, and the chosen one has a dark border and a light green ground.
- [ ] AC6 `design/registry/web.md` is up to date, the gate checks these parts, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. "Showing issues" in `design/direction.md` settles the marks, and all four reference screens show them. The page of one issue shows the bar for heat.

The design reviewer looks first at `molecules-issue*`, `molecules-memberstatusbadge`, `molecules-heatindicator`, the issues and members pages, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/theme/marks.ts` (new): two `Record`s with the filled icon of `@mui/icons-material` for each value. States: `reported` Flag, `confirmed` Verified, `in_progress` Construction, `fixed` CheckCircle, `rejected` Block, `reopened` Undo, `closed` Lock. Types: `pothole` Warning, `water_leak` WaterDrop, `sewage_leak` Plumbing, `traffic_light` Traffic, `street_light` Lightbulb, `illegal_dumping` Delete, `other` MoreHoriz. Test: `marks.test.ts`: every value has an icon, and no two share one.
2. `web/src/components/molecules/IssueStateBadge.tsx`: icon at 20 in the state's colour, then the name in `text.primary` at weight 600. In dark, `in_progress` takes `semanticIssueStateDark`. Test: `IssueStateBadge.test.tsx`.
3. `web/src/components/molecules/IssueTypeBadge.tsx`: a square of 44 with the icon, in `primary` in light and `onPrimary` in dark, on `tertiaryContainer`, then the name. The size `sm` has a square of 32. The drawn svg paths go.
4. `web/src/components/molecules/MemberStatusBadge.tsx`: `active` CheckCircle, `pending_approval` HourglassEmpty, `suspended` PauseCircle, `deleted` RemoveCircle, drawn as in step 2. Test: `MemberStatusBadge.test.tsx`.
5. `web/src/components/molecules/HeatIndicator.tsx`: a bar of 10 high in `secondaryContainer` on `divider`, with the number in `text.primary`. `HeatBadge`: the same bar at 48 wide. Both keep an accessible name with the number.
6. `web/src/components/atoms/IssueTypeFilterButton.tsx`: icons from `marks.ts`, 48 by 48, chosen with a border of 2 in `primary` on `primaryLight`, and `aria-pressed`. Test: `IssueTypeFilterButton.test.tsx`.
7. `web/src/components/atoms/Badge.tsx`: a prop `appearance` for `filled` and `outlined`, with a story each. That is the first half of #141. Text in `text.primary`.
8. `web/e2e/visual/kit.spec.ts`: add `molecules-issuestatebadge`, `molecules-issuetypebadge`, `molecules-memberstatusbadge`, `molecules-heatindicator`, `molecules-issuetypefilterbar`, `atoms-badge`. Update `design/registry/web.md`.
9. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Do not change the value of a state, a type or a level of heat.
- Do not work out a level of heat anew. `getHeatLevel` stays the only place.
- Do not bring in Material Symbols or another icon font. The icons of MUI are there.
- Do not touch the pins on the map. W107 (#627) does that.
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
  title: Every state has an icon and a word
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-issuestatebadge--reported
  steps:
    - Open the page.
    - Click through all stories of IssueStateBadge in the list on the left.
  expect: Seven different icons show, each with a word in dark ink.
  covers: [AC1]
- id: E2
  title: A list reads without colour
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin and open Issues.
    - Read type, state and heat of the first rows.
  expect: Each row has an icon on a cream square, a state with icon and word, and a bar with a number.
  covers: [AC2, AC4]
- id: E3
  title: The status of a member is a word
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Open Members.
  expect: Each status shows an icon and a word in dark ink.
  covers: [AC3]
- id: E4
  title: The filter by type shows what is chosen
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/map
  steps:
    - Open the map of the issues.
    - Click two of the type buttons.
  expect: The chosen buttons have a dark border and a light green ground, the others do not.
  covers: [AC5]
```
