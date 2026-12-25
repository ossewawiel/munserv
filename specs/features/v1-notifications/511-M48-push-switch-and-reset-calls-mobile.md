---
issue: 511
story: M48
title: "The app can read the push switch and ask for a password reset"
platform: mobile
status: pending
depends_on: []
touches: [mobile/lib/shared/models, mobile/lib/features/verification, mobile/lib/features/push, mobile/lib/features/auth]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC2, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M48 · The app can read the push switch and ask for a password reset (Mobile)

Read `domain/README.md`, `domain/password-reset.md` and `domain/message.md` (Push) first. This handoff is complete on its own.

The app has a client for the settings since long before the server (#282), with two fields that v1 does not have. A PIN login sends the saved password; after a reset it fails for ever. No page shows the switch or asks for a reset yet; M49 (#512) and M50 (#513) do. B78 (#497) and B81 (#500) build the routes.

## Outcome
The two screens that follow only have to show things, and a changed password no longer locks a member into the PIN page.

## Acceptance criteria
- [ ] AC1 The app reads and changes one switch, `pushEnabled`, through the routes of B81. A failed call is a failure, and not a switch that looks on.
- [ ] AC2 The app can ask for a password reset for an address, and learns only: sent, wait a while, or no signal.
- [ ] AC3 When the server refuses the saved password after a right PIN or fingerprint, the app forgets that password and shows the email login. No signal, a server error and a suspension keep it.
- [ ] AC4 No log line holds a password, an address or a token.

## Contract
- `GET` and `PATCH /members/me/notification-settings`: `{"pushEnabled": true}`.
- `POST /auth/password-reset` with `{"email": "…"}`: `202` for every address, `429` after too many tries.
- `POST /auth/member/login`: `401` with `{"error": "invalid_credentials", …}` for a wrong password, `403` for a suspended account.

## Steps
Write each test before its code.
1. `mobile/lib/shared/models/notification_settings.dart`: only `pushEnabled`; delete `defaults()`. Move the two calls, the repository functions and `NotificationSettingsNotifier` from `mobile/lib/features/verification/` to `mobile/lib/features/push/`. A failed read is an `AsyncError`; a failed change puts the old value back and returns the failure. Tests: `notification_settings_test.dart` in the new place. The PR body says `Closes #282`, or `Refs #282` while B81 is not on master.
2. `mobile/lib/features/auth/data/auth_api.dart` and `auth_repository.dart`: `requestPasswordReset(String email)` with a sealed `PasswordResetRequest` (`Sent`, `TooManyTries`, `Failed(AppError)`). `mobile/lib/shared/providers/dio_provider.dart`: `/auth/password-reset` is a public path, so no old token goes with it. Test: `auth_repository_test.dart`.
3. `mobile/lib/features/auth/providers/auth_providers.dart`, `quickLoginWithPin`: on a `401`, call `clearPassword()` and `quickLoginEligibilityProvider.refresh()`, so that the router leaves the PIN page. Keep the email, so that the email login fills it in. `AppError.fromDio` makes the same error from `401` and `403`, so take the status from the repository. Do not touch a suspended account (M45, #508). Test: `auth_providers_test.dart`: `401`, `403`, `503`, no signal, a wrong PIN.
4. `dio_provider.dart` prints the bodies of all calls. When M38 (#462) has not done it, print no body for a path under `/auth` or `/members/me`. Test: `dio_provider_test.dart`.

## Do not
- Do not add a page, a switch or a new text. M49 and M50 do, after the canvas.
- Do not build a page for a new password in the app. The link in the email opens the portal.
- Do not delete the PIN. The member uses it again after the next login.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A PIN with an old password leads to the email login
  as: member
  services: [db, backend, mobile]
  url: PinLoginPage
  steps:
    - Log in on the phone as John with a PIN set up, then log out.
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and log in as john.doe@example.com with member123.
    - 'Paste the accessToken under Authorize. At http://localhost:8080/swagger-ui/index.html#/Authentication/changePassword send {"currentPassword": "member123", "newPassword": "Member789"}.'
    - Enter the PIN on the phone.
    - Log in with John's address and Member789.
  expect: After the PIN the app shows the email login with John's address filled in, and the new password works.
  covers: [AC3]
- id: E2
  title: No signal does not cost the PIN
  as: member
  services: [db, backend, mobile]
  url: PinLoginPage
  steps:
    - Log out on the phone, turn on airplane mode and enter the PIN.
    - Turn off airplane mode and enter the PIN again.
  expect: The first try says that there is no signal, and the second one works.
  covers: [AC3]
```
