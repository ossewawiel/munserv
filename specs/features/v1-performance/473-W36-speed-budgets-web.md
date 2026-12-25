---
issue: 473
story: W36
title: "One command checks the portal against its speed budgets"
platform: web
status: pending
depends_on: []
touches: [web/perf, web/package.json, web/pnpm-lock.yaml, web/tsconfig.node.json, web/CLAUDE.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W36 · One command checks the portal against its speed budgets (Web)

Read `web/CLAUDE.md` first. This handoff is complete on its own.

This story adds the tool only. CI starts it in I16 (#477), after W37 (#474), W38 (#475) and I17 (#476) bring the portal under its budgets. So today the command must say `fail` and exit 1.

Measured today with the planner's trial of the same method: login LCP 46.8 s, dashboard LCP 89.5 s, CLS 0 on both, login download 385 KB. With a small map and split pages the trial gave 2.0 s and 1.9 s.

## Outcome
One command says whether the first visit is still quick.

## Acceptance criteria
- [ ] AC1 `pnpm budgets` in `web/` prints one Markdown table with the budget, the limit, the measured value, and pass or fail: the login download, and LCP and CLS for the login page and the dashboard.
- [ ] AC2 It exits 0 when every row passes, and 1 when a row is over its limit or a page could not be measured.
- [ ] AC3 The login download is the gzip size of every script and style file that the browser asks for when it opens `/login`.
- [ ] AC4 LCP and CLS are the median of three Lighthouse runs on the mobile profile against a production build. The command needs no backend and no internet.
- [ ] AC5 Lint, typecheck, tests and build pass.

## Contract
The table, on standard output. Progress goes to standard error.
```
| Budget | Limit | Measured | Result |
|---|---|---|---|
| Login download, gzip | 200 KB | 179.1 KB | pass |
| Login LCP | 2.5 s | 2.0 s | pass |
| Login CLS | 0.1 | 0.000 | pass |
| Dashboard LCP | 2.5 s | 1.9 s | pass |
| Dashboard CLS | 0.1 | 0.000 | pass |
```
1 KB is 1,000 bytes. A value equal to its limit passes. The result compares the exact value, not the rounded one.

## Steps
1. `web/package.json`: dev dependencies `size-limit` and `@size-limit/file` 14, `lighthouse` 13 and `chrome-launcher`; script `"budgets": "node perf/run-budgets.ts"`. Node 24 runs TypeScript files as they are; import with the `.ts` ending, as `vite.config.ts` does. `web/tsconfig.node.json`: add `perf` to `include`.
2. `web/perf/budgets.ts` (new): the limits as one `as const` list, `evaluate(measurements)` and `toMarkdown(rows)`. A missing measurement gives the result `fail` and the text `not measured`. Test: `web/perf/budgets.test.ts`, below, at and above a limit, a value that rounds to the limit but is above it, and a missing one.
3. `web/perf/portal-server.ts` (new): a `node:http` server on a free port.
   - It serves a build folder. Scripts, styles and HTML go out with gzip. An unknown path without a file ending answers `index.html`.
   - It answers `/api/v1/*` from a small fixed list, `web/perf/stub-answers.ts`, with shapes from `specs/contracts/openapi.json`. An unknown API path answers `501` and is remembered; the run then fails and names it.
   - Every page except `/login` gets a script at the start of `<head>` that puts `accessToken` (a JWT that expires in 2100), `refreshToken` and `admin` (a `sector_admin`) in `localStorage`. The keys are those of `features/auth/hooks.ts`.
   - It remembers which files each page asked for.
   Test: `portal-server.test.ts` with `// @vitest-environment node` and a small folder made by the test.
4. `web/perf/measure.ts` (new): `buildPortal()` runs Vite's `build` with `VITE_API_URL=/api/v1` into `node_modules/.cache/budgets`. `measurePortal(folder)` starts the server and Chrome, runs Lighthouse three times on `/login` and on `/` with only the category `performance` and its default mobile settings, and takes the median. A `runtimeError` counts as not measured.
   - The download: the `.js` and `.css` files that `/login` asked for, given to size-limit as `sizeLimit([filePlugin], {checks: [{files, gzip: true}]})`. This API answers `[{size}]` in bytes.
   - Chrome: `CHROME_PATH`, else `chromium.executablePath()` of `playwright` when that file exists, else what `chrome-launcher` finds. Flags `--headless=new --no-sandbox`.
5. `web/perf/run-budgets.ts` (new): build, measure, print, exit 0 or 1. Close Chrome and the server in `finally`, then call `process.exit`. An open Chrome handle can keep Node alive.
6. `web/CLAUDE.md`, Commands: one line for `pnpm budgets`.
7. Run `pnpm budgets` and put its table in the summary of your changes. It must exit 1, unless the stories named above have merged.

## Do not
- Do not edit a file in `.github/workflows/`. I16 (#477) does.
- Do not raise a limit, and do not take the best of the three runs.
- Do not take the file list from the Vite manifest. A renamed page would drop out of the sum without a sound.
- Do not start the backend or the mock service worker, and do not commit a report or a build.
- Do not add a test that starts Chrome to `pnpm test:run`. PROOF-M3-1 (#481) brings the one that does.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
