---
issue: 475
story: W38
title: "The login page downloads 200 KB or less"
platform: web
status: pending
depends_on: [473, 474]
touches: [web/src/lib/i18n.ts, web/src/features/auth, web/src/components/atoms/Input.tsx, web/src/components/molecules/LoginForm.tsx, web/src/components/organisms]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W38 · The login page downloads 200 KB or less (Web)

Read `domain/README.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

W36 (#473) gives `pnpm budgets`, and W37 (#474) makes the pages lazy. #401 (W34) changes the login page too; keep what it left.

Measured in a trial build, gzip, for the login page: lazy pages alone 263 KB; after step 1 218 KB (this counts W37's placeholder page too); after steps 2 and 3 202 KB; after steps 4 and 5 179 KB. All five are needed.

## Outcome
The login page downloads 200 KB or less.

## Acceptance criteria
- [ ] AC1 `pnpm budgets` says that the login download is 200 KB or less.
- [ ] AC2 Login, a wrong password, quick login in a demo build and the message about an expired session work as before.
- [ ] AC3 After a reload the portal opens in the chosen language, and a change of language works as before.
- [ ] AC4 Every form field keeps its label, its error text and its look, and no visual baseline changes.
- [ ] AC5 Lint, typecheck, tests and build pass.

## Contract
None.

## Steps
1. `web/src/lib/i18n.ts`: keep English in the first download, because it is the fallback. Load `af` and `zu` when they are chosen: a small backend plugin (`type: 'backend'`, `read(language, namespace, callback)`) that calls `import('@/locales/af/translation.json')` or the one for `zu`, and `partialBundledLanguages: true`. `useSuspense` is on, so the portal waits with its spinner and shows no English first. `ProfileMenu.tsx` needs no change. Test: `web/src/lib/i18n.test.ts` (new): the stored language `af` gives an Afrikaans text once i18next is ready; a change to `zu` works; an unknown stored language gives English.
2. `web/src/components/atoms/Input.tsx`: `TextField` brings the select, the menu and the popover with it. Build the same field from `FormControl`, `InputLabel`, `OutlinedInput` and `FormHelperText`.
   - Same output as `TextField`: `size="small"`, `fullWidth`, the `id` that ties label and field together (`useId` when none is given), `aria-describedby` on the field when there is a text under it, `error`, `disabled`, `required`.
   - Keep what the callers use: `helperText`, `multiline`, `rows`, `sx`, and `slotProps.input` and `slotProps.htmlInput` (`DataTableCard`, `ChangePasswordForm`). `sx` goes on the `FormControl`. As today, a caller's `helperText` wins over `error`.
   - Give the props an own `interface`. A prop that no caller uses does not come along.
   Test: `Input.test.tsx` (new): found by its label, error text and `aria-describedby`, an icon at the start, a `multiline` field.
3. `web/src/components/molecules/LoginForm.tsx`: load `QuickLoginSelect` with `lazy`, inside a `Suspense` with `fallback={null}`. Only demo builds draw it. Change its tests to `findBy…`.
4. `web/src/features/auth/hooks.ts`: replace the import of `authApi` with `const loadAuthApi = () => import('./api').then((m) => m.authApi)`, and use it in all five hooks. The login page then loads axios when somebody presses the button.
5. `web/src/components/organisms/SessionExpiredHandler.tsx`: move the `Snackbar` with its content to `SessionExpiredNotice.tsx`, and draw that with `lazy` only while the message shows. The listeners and the redirect stay in the handler. `SessionExpiredHandler.test.tsx` keeps its cases.
6. Run `pnpm budgets` and put the table in the summary of your changes. The row of the login download must say `pass`. The LCP rows can still fail until I17 (#476) has merged.

## Do not
- Do not raise the limit, and do not drop a language, the map or the logo to reach it.
- Do not replace axios, MUI or i18next.
- Do not change how a form looks. Any baseline that moves is a mistake in step 2.
- Do not use `Input` for a list of choices. `Select` exists.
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
  title: Login works, and a wrong password says so
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Type the email address of the sector admin and a wrong password.
    - Press the login button and read the message.
    - Type the right password and press the button again.
  expect: The wrong password gives an error message, and the right one opens the dashboard.
  covers: [AC2, AC4]
- id: E2
  title: The language stays after a reload
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the sector admin.
    - Open the menu behind your picture and choose Afrikaans.
    - Reload the page.
    - Choose isiZulu, then English.
  expect: The texts change at once with each choice, and after the reload the portal opens in Afrikaans.
  covers: [AC3]
- id: E3
  title: An expired session says so
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the sector admin in two tabs.
    - Log out in the first tab.
    - Look at the second tab for five seconds.
  expect: The second tab says that the session has expired and then shows the login page.
  covers: [AC2]
```
