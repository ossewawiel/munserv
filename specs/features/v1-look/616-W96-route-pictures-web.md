---
issue: 616
story: W96
title: "The visual gate sees the first eleven pages, whole and in both themes"
platform: web
status: pending
depends_on: [615]
touches: [web/e2e/visual, web/src/routes.stories.tsx, web/src/test/mocks, web/.storybook]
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

# W96 · The visual gate sees the first eleven pages, whole and in both themes (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The gate draws single parts and two pages. From here on it draws pages. The pages keep the look they have today: this story records it, so that the next stories show what they change. W97 (#617) adds the other routes.

## Outcome
A reviewer can look at eleven whole pages without starting the portal.

## Acceptance criteria
- [ ] AC1 Storybook has one story for each of these routes, drawn through the real routes of the portal: `/login`, `/register`, `/bootstrap/create-pod-chief`, `/onboarding/change-password`, `/onboarding/complete-profile`, `/issues`, `/issues/map`, `/issues/:id`, `/members`, `/messages` and `/messages/:id`.
- [ ] AC2 The gate takes a picture of the whole page, to its last line, in light and in dark.
- [ ] AC3 The pictures are the same on every day and without a network: the clock stands still, and a request to another host gets an empty answer.
- [ ] AC4 Each page shows real content from the mock server, and no error or endless loading.
- [ ] AC5 Lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This story draws nothing new. The reviewer checks that each page is whole, has content, and uses the two typefaces.

The design reviewer looks first at all eleven new pictures, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/routes.stories.tsx` (new), title `Pages/Routes`, `tags: ['page']`: every story renders `App` from `web/src/App.tsx` and sets `parameters.router.initialEntries`. So the real guards and layouts are in the picture, and a lazy page of W37 (#474) works too. Name a story after its route: `Issues`, `IssuesMap`, `IssueDetail`.
2. The login of a story: a helper `signedInAs(role)` in the same file, used in `beforeEach`. It writes `accessToken` and `admin` to `localStorage`, as `PodSettingsPage.stories.tsx` does, and returns a function that removes them. Pages of a sector use `sector_chief`.
3. `web/e2e/visual/stories.spec.ts`: read `tags` from `index.json`; a story with the tag `page` gets `toHaveScreenshot(name, { fullPage: true })`. Before `goto`, for every story: `page.clock.setFixedTime('2026-06-15T10:00:00+02:00')`, and `page.route` answers each request to a host other than `localhost` with an empty 200, and an image with one blank pixel. So a map shows its pins on a plain ground.
4. `web/src/test/mocks/handlers.ts`: `GET */issues/map`; `mockIssues` gets a second and a third issue in other states, with fixed dates in place of `new Date()`, a photo from `/assets/app-mark.png`, and a history of three states. Tests that count one issue need the new number.
5. When a page asks for something the mock server does not know, add the handler. Look at every picture with your own eyes before you commit it.
6. `web/CLAUDE.md`, the paragraph on the visual gate: a page story lives in `routes.stories.tsx`.
7. Take the new baselines from CI, as `web/CLAUDE.md` says. The fixed clock can also change older pictures that show an age.

## Do not
- Do not write a second layout around a page. `App` brings it.
- Do not fix a page that looks wrong. Say it in the summary: its own story follows.
- Do not skip a page because it has a map.
- Do not raise the allowed difference of the gate.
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
  title: The page of an issue stands in Storybook
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/pages-routes--issue-detail
  steps:
    - Open the page.
    - Scroll to its end.
    - Switch the theme to dark in the bar on top.
  expect: The whole page of one issue shows in both themes, with a photo, a map and its history.
  covers: [AC4]
- id: E2
  title: The members page has people in it
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/pages-routes--members
  steps:
    - Open the page.
  expect: A table with several members shows, and no error.
  covers: [AC4]
```
