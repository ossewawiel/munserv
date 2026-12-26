---
issue: 617
story: W97
title: "The visual gate sees every page of the portal"
platform: web
status: pending
depends_on: [616]
touches: [web/e2e/visual, web/src/routes.stories.tsx, web/src/routes.test.ts, web/src/test/mocks]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC2, AC3, AC5]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W97 · The visual gate sees every page of the portal (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

W96 (#616) built the frame: `routes.stories.tsx`, the helper `signedInAs`, the still clock and whole pages. This story fills it, and closes the door behind it. It also closes the second half of #141.

## Outcome
No page of the portal can change without a picture that shows it.

## Acceptance criteria
- [ ] AC1 Storybook has a story for every other route: `/`, `/reports/heat`, `/ground-admins`, `/admin-management`, `/settings/sector`, `/settings/ward`, `/settings/pod`, `/pod-administrators`, `/dashboard/ward/:wardId`, `/dashboard/sector/:sectorId`, `/reports/general`, `/reports/ward/:wardId` and `/reports/sector/:sectorId`. `/` has one for a sector and one for a pod chief.
- [ ] AC2 A test fails when `App.tsx` has a route without a story, and names the route.
- [ ] AC3 The pull request shows that test red with one story taken out, and green with it.
- [ ] AC4 Each page shows real content from the mock server, and no error or endless loading.
- [ ] AC5 Lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This story draws nothing new. The reviewer checks that each page is whole and has content.

The design reviewer looks first at the new pictures, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/routes.stories.tsx`: the stories of AC1, each with the lowest role that may open the page: `sector_chief`, `ward_chief`, `pod_admin` or `pod_chief`.
2. `web/src/test/mocks/handlers.ts`: `GET */pod/dashboard`, `*/pod/dashboard/wards/:wardId`, `*/pod/dashboard/sectors/:sectorId`, and whatever else a page asks for. Take the shapes from `web/src/features/pod-chief/types.ts`. Fixed dates only.
3. `web/src/routes.test.ts` (new): read `App.tsx` as text, collect every `path="…"` except `*`, and compare with the first `initialEntries` of each export of `routes.stories.tsx`, after a parameter such as `:id` matched any value. The message names the missing route.
4. Plant the fault: take out one story, keep the red lines for the summary, put it back.
5. `PodSettingsPage.stories.tsx` and `ReportsPage.stories.tsx` stay: they show other states.
6. Take the new baselines from CI, as `web/CLAUDE.md` says.

## Do not
- Do not write a list of exceptions in the test. A route without a picture is the defect.
- Do not fix a page that looks wrong. Say it in the summary: its own story follows.
- Do not touch the look of anything.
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
  title: The first page of a pod chief stands in Storybook
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/pages-routes--dashboard-pod-chief
  steps:
    - Open the page.
    - Switch the theme to dark in the bar on top.
  expect: The whole first page shows in both themes, with figures.
  covers: [AC4]
- id: E2
  title: The settings of a sector stand in Storybook
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/pages-routes--settings-sector
  steps:
    - Open the page.
    - Scroll to its end.
  expect: All settings of the sector show, down to the save button.
  covers: [AC4]
```
