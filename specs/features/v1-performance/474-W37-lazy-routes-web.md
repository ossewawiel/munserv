---
issue: 474
story: W37
title: "Each page loads its own code, and a crash stays on its page"
platform: web
status: pending
depends_on: []
touches: [web/src/App.tsx, web/src/main.tsx, web/src/components/guards]
ui: false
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

# W37 · Each page loads its own code, and a crash stays on its page (Web)

Read `domain/README.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

Measured today: one script of 379 KB gzip holds all 23 pages, and every visitor downloads it. No error boundary exists, so a crash in one page leaves a white screen. A trial build with lazy pages: login 263 KB, dashboard 255 KB. W38 (#475) brings the login page under 200 KB.

`ui` is false: the spinner, the error message and the Retry button exist, with their texts in three languages. This story adds no new look, so no canvas is needed.

## Outcome
A visitor downloads the page that they open, and a crash stays on that page.

## Acceptance criteria
- [ ] AC1 Every page of `App.tsx` loads its code when it is opened, and opening one page runs no other page's code.
- [ ] AC2 While a page loads, the portal shows the spinner that it shows today at the start.
- [ ] AC3 When a page crashes or its code cannot be loaded, the portal shows the existing error message with a Retry button in place of a white page. Retry loads the page again.
- [ ] AC4 After a crash, another page opens normally.
- [ ] AC5 Lint, typecheck, tests and build pass, and no visual baseline changes.

## Contract
None.

## Steps
1. `web/src/components/guards/PageLoading.tsx` (new): move the centred `CircularProgress` out of `web/src/main.tsx` as it is, and use it there.
2. `web/src/components/guards/RouteBoundary.tsx` (new): one component for the routes to sit in. React needs a class to catch an error; keep that class private in this file, with a comment that says so. It is the one exception to the rule against class components.
   - It holds a `Suspense` with `PageLoading`, and `ErrorState` when something was thrown, with `description={t('errors.serverError')}`.
   - Retry calls `window.location.reload()`. React keeps a failed import, so drawing the page again cannot help. After a new release, old file names are gone, and a reload gets the new ones.
   - It forgets the error when `location.pathname` changes. It does not give the page a new `key`, because going from one issue to the next must not start the page again.
   Test: `RouteBoundary.test.tsx`: a page that throws; a lazy page whose import fails; Retry calls reload; going to another path after a crash shows that page; a change from `/issues/1` to `/issues/2` keeps the page mounted.
3. `web/src/features/placeholder/PlaceholderPage.tsx` (new): move `PlaceholderPage` out of `App.tsx`. In `App.tsx` it keeps `DashboardLayout` in the first download.
4. `web/src/App.tsx`: every page through `lazy(() => import('…').then((m) => ({ default: m.LoginPage })))`, at the top of the file. Put all routes inside one `<Route element={<RouteBoundary />}>` that draws an `<Outlet />`. `ProtectedRoute` and `RoleGuard` stay static imports.
   Test: `web/src/App.test.tsx` (new): `/login` shows the login page, and the module of `IssueMapPage` is not loaded (a `vi.mock` factory that sets a flag). Then `/issues/map` loads it.
5. Run `pnpm build` and put the list of files in the summary of your changes. There must be one file for each page.

## Do not
- Do not make a component inside a page lazy. W38 (#475) and W39 (#478) look at those.
- Do not add texts, a new error page or a story. The look waits for the owner's pick.
- Do not catch errors of requests. React Query and the pages show those already.
- Do not send the crash anywhere. Error reports are milestone M5.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Every page of the menu opens
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the sector admin.
    - Open each item of the menu, one after the other.
    - Press Back in the browser three times.
  expect: Each page opens, at most after a short spinner, and no page stays white.
  covers: [AC1, AC2]
- id: E2
  title: A page that cannot load says so and recovers
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the sector admin and stay on the dashboard.
    - Switch off the network of your computer.
    - Open a page of the menu that you did not open yet.
    - Switch the network on again.
    - Press Back, and look at the dashboard.
    - Press Forward, then press Retry if the message shows.
  expect: Without network an error message with Retry shows, the dashboard still works, and Retry opens the page.
  covers: [AC3, AC4]
- id: E3
  title: The dashboard opens after login
  as: sector_admin
  auto: true
  services: [db, backend, web]
  url: http://localhost:3000/issues
  page:
    expect_text: [Issues]
  steps:
    - Log in as the sector admin.
    - Open Issues.
  expect: The issue list shows.
  covers: [AC1]
```
