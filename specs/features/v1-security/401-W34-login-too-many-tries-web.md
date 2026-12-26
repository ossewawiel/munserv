---
issue: 401
story: W34
title: "The login page says when to try again after too many tries"
platform: web
status: pending
depends_on: [397, 625]
touches: [web/src/features/auth, web/src/components/molecules, web/src/locales]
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

# W34 · The login page says when to try again after too many tries (Web)

Read `domain/README.md` and `domain/admin-role.md` first. This handoff is complete on its own.

After B18 (#397) the server answers `429` after five wrong tries. The login page shows "Invalid email or password" for every refusal, so an administrator with the right password would think it is wrong.

## Outcome
An administrator who tried too often reads that they must wait, and for how long.

## Acceptance criteria
- [ ] AC1 When the server answers `429`, the login page says that there were too many tries and in how many minutes to try again.
- [ ] AC2 When the `429` carries no time, the message says to try again later. Every other refusal keeps today's message.
- [ ] AC3 The message exists in English, Afrikaans and isiZulu.
- [ ] AC4 Storybook shows the state, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer. One state is needed: the login page after a `429`, with the message where today's error shows. The artboard decides the words, the severity and any icon.

## Contract
`POST /api/v1/auth/admin/login`, new answer from B18, with the nested error body:
```json
{"error": {"code": "TOO_MANY_REQUESTS", "message": "Too many tries. Wait a few minutes and try again.", "details": {"retryAfterSeconds": 840}}}
```
Read the seconds from the body. A browser hides the `Retry-After` header from a page on another origin.

## Steps
Write step 1 first and see the `429` cases fail.
1. `web/src/features/auth/LoginPage.test.tsx`: `` `says how long to wait when the server answers 429` `` (840 seconds reads as 14 minutes, 30 seconds as 1 minute), `` `says to try again later when the 429 carries no time` `` and `` `keeps the usual message when the login is wrong` `` (`401`). Submit the form with `userEvent`.
2. `web/src/features/auth/loginError.ts` (new) with `loginError.test.ts`: `getRetryMinutes(error: unknown): number | null | undefined`. It gives the minutes, rounded up; `null` for a `429` without a time; `undefined` for anything else. Check the shape with a type guard, and name the status as a constant.
3. `web/src/features/auth/LoginPage.tsx`: choose the message with that function.
4. `web/src/locales/{en,af,zu}/translation.json`: `auth.tooManyTries_one` and `auth.tooManyTries_other` with `{{count}}`, and `auth.tooManyTriesLater`.
5. `web/src/components/molecules/LoginForm.stories.tsx`: a story `TooManyTries` with the text as `error`. Take its baselines from CI, as `web/CLAUDE.md` says.

## Do not
- Do not show the server's `message`. It is English only.
- Do not count down, disable the form or keep the time in storage. The server decides.
- Do not change `api-client.ts` or the other forms.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The login page says how long to wait
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Try to log in six times as wait.check@example.com with a wrong password.
  expect: The first five tries say the email or password is wrong, and the sixth says how many minutes to wait.
  covers: [AC1, AC2]
- id: E2
  title: The message follows the language
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Log in as the sector admin, choose Afrikaans in the profile menu and log out.
    - Try to log in as wait.check@example.com with a wrong password, right after E1.
    - Do both steps again with isiZulu.
  expect: The message about waiting shows in Afrikaans and then in isiZulu.
  covers: [AC3]
```
