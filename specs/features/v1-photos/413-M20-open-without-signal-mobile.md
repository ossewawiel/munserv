---
issue: 413
story: M20
title: "The app opens without signal"
platform: mobile
status: pending
depends_on: []
touches: [mobile/lib/features/auth, mobile/test/features/auth]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M20 · The app opens without signal (Mobile)

Read `domain/README.md`, `domain/member.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

Today `AuthNotifier._checkExistingSession` calls `GET /members/me` at every start and clears the session on any error. Without signal the member lands on the PIN page, and the PIN login needs the server, so the member is locked out. Nothing refreshes the 24-hour access token either: `refreshToken()` in `auth_providers.dart` has no caller.

## Outcome
A member with a session opens the app anywhere, and only a refusal by the server logs them out.

## Acceptance criteria
- [ ] AC1 With a stored session, the app opens on Home as that member without waiting for the server, with the stored profile and sector. This also holds without signal.
- [ ] AC2 No signal, a timeout and a server error (5xx) never clear the session.
- [ ] AC3 When the server answers, the app stores the new profile and sector, and the pages show them.
- [ ] AC4 When the access token has expired, the app renews it once and the member stays logged in. When the server refuses the renewal, or answers `403` or `404` for the member, the app clears the session and shows the login.

## Contract
Existing routes, unchanged. `GET /members/me` answers with the member's profile, `GET /sectors/{sectorId}` with `{id, name, center: {latitude, longitude}}`, and `POST /auth/refresh` takes `{"refreshToken": "..."}` and answers `{"accessToken": "...", "refreshToken": "...", "expiresIn": 86400}`.
For M22 (#415) this story adds to `AuthNotifier`: `Future<SessionRenewal> renewSession()`, with `enum SessionRenewal { renewed, refused, unreachable }`.

## Steps
Write the tests of step 3 first and see the offline ones fail.
1. `mobile/lib/features/auth/data/secure_storage.dart`: add the key `user_sector` with `saveSector(SectorInfo)` and `getSector()`, the way `saveProfile` and `getProfile` work. Tests in `mobile/test/features/auth/data/secure_storage_test.dart`.
2. `mobile/lib/features/auth/providers/auth_providers.dart`:
   - `_checkExistingSession`: read tokens, profile and sector. Tokens and profile present: set `AuthState.authenticated` at once, then run `verifySession()` without waiting for it. Without a stored sector, use the placeholder that the code has today, with `profile.sectorId`. Tokens or profile missing: `unauthenticated`, as today.
   - `verifySession()` (public; the correction page of M26 (#419) calls it too): ask the server for the member. `Profile`: save the profile, fetch and save the sector, set the state. `Expired`: `renewSession()`, then ask once more. `Refused`: `clearSession` and `unauthenticated`. `Unreachable`: change nothing.
   - `renewSession()`: use `refreshToken()`. Success: `renewed`. `UnauthorizedError`, `ValidationError` or `NotFoundError`: clear the session, set `unauthenticated`, return `refused`. Any other error: `unreachable`, and change nothing.
   - Those four answers are a new sealed result of a new method `AuthRepository.checkMember()`: a `401` is `Expired`, a `403` or `404` is `Refused`, the rest is `Unreachable`. Read the status from the `DioException`: `AppError.fromDio` makes the same `UnauthorizedError` from `401` and `403`. Leave `AppError` and `getMe` as they are.
   - After each wait, check that the state is still `authenticated` with the same member id. A logout during the call must win.
   - `_fetchAndSetProfile` saves the sector too.
3. `mobile/test/features/auth/providers/auth_providers_test.dart`: a start with a stored session is `authenticated` before `getMe` answers; it stays so after a connection error, a timeout and a `503`, and `clearSession` is never called; a new profile replaces the stored one; `401` then a renewal keeps the member in, with the new tokens saved; `401` then a refused renewal clears the session; `401` then no signal changes nothing; `403` clears the session; a logout during `verifySession` stays logged out. Change the two tests that expect `clearSession` on any error.

## Do not
- Do not add an offline check of the PIN. A member who logged out needs the server to log in again.
- Do not remove the bearer token interceptor or add a retry to `dio_provider.dart`. The callers decide.
- Do not add a loading page, a banner or any other text. A visible change needs a design first.
- Do not change what logout does.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The app opens in airplane mode
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Log in as John with signal, and wait for Home.
    - Close the app fully.
    - Turn on airplane mode, then open the app.
  expect: Home opens at once, without a login or a PIN.
  covers: [AC1, AC2]
- id: E2
  title: The member is still logged in when the signal comes back
  as: member
  services: [db, backend, mobile]
  url: ProfilePage
  steps:
    - Turn off airplane mode after E1.
    - Close the app fully and open it again.
    - Open Profile.
  expect: The app is still logged in, and Profile shows John's name.
  covers: [AC2]
```
