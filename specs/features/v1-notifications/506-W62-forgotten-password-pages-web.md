---
issue: 506
story: W62
title: "A forgotten password can be reset in the portal"
platform: web
status: pending
depends_on: [497, 504, 625]
touches: [web/src/features/auth, web/src/App.tsx, web/src/components/molecules, web/src/locales, design/registry/web.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W62 · A forgotten password can be reset in the portal (Web)

Read `domain/README.md` and `domain/password-reset.md` first. This handoff is complete on its own.

It uses the hooks of W60 (#504). The app sends its members to the second page too: the email always links to the portal.

## Outcome
Nobody has to ask another administrator for a new password.

## Acceptance criteria
- [ ] AC1 The login page has a link to a page that asks for an email address. After sending, the page says that an email is on its way if the address has an account, in the same words for every address.
- [ ] AC2 The link from the email opens a page that asks for a new password twice and says the rules. After a success it says so, sends an administrator to the login, and tells a member to log in in the app.
- [ ] AC3 A link that is used, too old or broken says so and offers a new one. A password that breaks the rules says which, and the page keeps working.
- [ ] AC4 The token leaves the address bar as soon as the page is open, and is sent only to the server's confirm route.
- [ ] AC5 Both pages work without a login, and also while somebody is logged in.
- [ ] AC6 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-notifications/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the link on the login page; the page that asks for the address, empty, while it works, sent, and after too many tries; the page for the new password, empty, with two different texts, with broken rules, while it works, done, and with a link that no longer works. Members open the second page on a phone, so it needs a narrow artboard.

## Contract
Through W60 (#504). The link is `<portal>/reset-password#token=<token>`. Routes in the portal: `/forgot-password` and `/reset-password`.

## Steps
1. `web/src/features/auth/ForgotPasswordPage.tsx` (new) and its route in `web/src/App.tsx`, beside `/login`, and lazy like the others when W37 (#474) is on master. Test: `ForgotPasswordPage.test.tsx`: a sent request shows the one sentence; so does a second address; `429` says to wait; a network error offers another try.
2. `web/src/features/auth/ResetPasswordPage.tsx` (new) and its route. It takes the token from `location.hash` once, into state, and then replaces the address without it. Without a token it shows the state for a broken link. Test: `ResetPasswordPage.test.tsx`: the token goes out once and is gone from the address; two different texts are not sent; each problem of W60 shows its text; after `link_not_valid` the way to `/forgot-password` is there.
3. The rules for a password stand in `web/src/features/onboarding/ChangePasswordPage.tsx` already. Use the same check and the same texts; move them to a shared place when they live inside that page.
4. `web/src/components/molecules/LoginForm.tsx` or `LoginPage.tsx`: the link, where the artboard puts it. Test: `LoginPage.test.tsx`.
5. `web/src/locales/{en,af,zu}/translation.json` under `auth.forgotPassword.*` and `auth.resetPassword.*`, stories for both pages, `design/registry/web.md`, and a journey for `/forgot-password` in `scripts/console/smoke.yaml`. Take the baselines from CI.

## Do not
- Do not say "we do not know this address", and do not show a different text or wait for it.
- Do not log in the person after the reset. The server gives no token here.
- Do not put the token in the query, in storage or in an error report.
- Do not build a page for members only. One page serves both.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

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
  title: The sector chief gets back in
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Click the link for a forgotten password, enter chief@munserv.local and send it.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:chief@munserv.local'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Open the link from the email in the browser and look at the address bar.
    - Choose Chief12345 as the new password, then log in with it.
  expect: The address bar shows no token once the page is open, and the login works.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The link works only once
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Open the link from E1 again and choose another password.
  expect: The page says that the link no longer works, and offers to send a new one.
  covers: [AC3]
- id: E3
  title: An unknown address gets the same words
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/forgot-password
  steps:
    - Send the address nobody.here@example.com.
  expect: The page shows the same sentence as in E1.
  covers: [AC1]
- id: E4
  title: The page opens while an administrator is logged in
  as: sector_admin
  auto: true
  services: [db, backend, web]
  url: http://localhost:3000/forgot-password
  page:
    expect_text: [password]
  steps:
    - Log in as the sector admin and open the address above.
  expect: The page that asks for the address shows, and not the dashboard.
  covers: [AC5]
```
