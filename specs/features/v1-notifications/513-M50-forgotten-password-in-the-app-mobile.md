---
issue: 513
story: M50
title: "A member who forgot the password asks for a new one in the app"
platform: mobile
status: pending
depends_on: [497, 511, 506, 647]
touches: [mobile/lib/features/auth, mobile/lib/routing, mobile/lib/l10n, design/registry/mobile.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M50 · A member who forgot the password asks for a new one in the app (Mobile)

Read `domain/README.md` and `domain/password-reset.md` first. This handoff is complete on its own.

It uses `requestPasswordReset` of M48 (#511). The link in the email opens a page of the portal (W62, #506) in the phone's browser; the app has no page for the new password.

## Outcome
A member without a password gets back in with the phone alone.

## Acceptance criteria
- [ ] AC1 The email login and the PIN login both lead to a page that asks for the address. The address that the phone knows is filled in.
- [ ] AC2 After sending, the page says that an email with a link is on its way if the address has an account, in the same words for every address, and what to do next: open the link, choose a password, come back and log in.
- [ ] AC3 No signal and too many tries say so, and the address stays in the field.
- [ ] AC4 The texts stand in the `.arb` files. Widgetbook shows the states, and analyze, tests and goldens pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-notifications/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the way in from both logins; the page empty, filled in, with a text that is no address, while it works, sent, without signal, and after too many tries.

## Contract
Through M48 (#511): `Sent`, `TooManyTries` or `Failed(AppError)`. After the reset, the PIN login fails once and leads to the email login by itself (M48).

## Steps
1. `mobile/lib/features/auth/presentation/pages/forgot_password_page.dart` (new), with `email_input_field.dart` and `loading_button.dart`. Test: `forgot_password_page_test.dart`, one case per state, and a second tap while it works.
2. `mobile/lib/routing/app_router.dart`: the route `/auth/forgot-password`, in `_publicRoutes` and in `_authFlowRoutes`. A phone with a PIN sends `/auth/login` to the PIN page; the new page must stay open for it too. Test: `mobile/test/routing/app_router_test.dart` or its neighbour.
3. `email_login_page.dart` and `pin_login_page.dart`: the way in. Tests in their own files.
4. `mobile/lib/l10n/*.arb`, Widgetbook use cases, goldens, `design/registry/mobile.md`, and a journey in `scripts/console/smoke.yaml`.

## Do not
- Do not say whether the address is known.
- Do not open links of the portal inside the app. That needs app links and a verified domain, which v1 does not have.
- Do not delete the PIN or the saved password when somebody asks for a reset. Anybody who holds the phone could ask.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: John gets back in from the phone
  as: member
  services: [db, backend, web, mobile]
  url: ForgotPasswordPage
  steps:
    - Log out on the phone, and choose the way for a forgotten password on the PIN page.
    - Check the address and send it.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:john.doe@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Open the link in the phone's browser and choose Member789 as the new password.
    - Go back to the app, and log in with John's address and Member789.
  expect: The address was filled in, the page said what to do next, and the login works.
  covers: [AC1, AC2]
- id: E2
  title: An unknown address gets the same words, and no signal is named
  as: member
  services: [db, backend, mobile]
  url: ForgotPasswordPage
  steps:
    - Send the address nobody.here@example.com.
    - Go back, turn on airplane mode and send it again.
  expect: The first try shows the same words as in E1, and the second says that there is no signal.
  covers: [AC2, AC3]
```
