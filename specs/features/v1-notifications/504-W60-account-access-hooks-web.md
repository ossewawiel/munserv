---
issue: 504
story: W60
title: "The portal can ask for a password reset, and suspend or reinstate a member"
platform: web
status: pending
depends_on: []
touches: [web/src/features/auth, web/src/features/members, web/src/test/mocks]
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

# W60 · The portal can ask for a password reset, and suspend or reinstate a member (Web)

Read `domain/README.md`, `domain/password-reset.md` and `domain/member.md` first. This handoff is complete on its own.

No screen calls these hooks yet; W62 (#506) and W63 (#507) do. B78 (#497) and B80 (#499) build the routes; when they are on master, check the types against `specs/contracts/openapi.json`.

## Outcome
A screen can reset a password and suspend a member with one hook each, and learns in a typed way why something was refused.

## Acceptance criteria
- [ ] AC1 Two hooks ask for a password reset and confirm one. An unknown address gives the screen the same result as a known one.
- [ ] AC2 A refused confirmation becomes a typed problem: the link no longer works, or the password breaks rules, with the rules.
- [ ] AC3 Two hooks suspend a member with a reason and reinstate one. After a success the member lists load again; after a refusal they do not.
- [ ] AC4 Each error code of the contract becomes a typed problem, `EMAIL_NOT_SENT` too, and an unknown error becomes one general problem.
- [ ] AC5 The mock server answers all four routes, and lint, typecheck, tests and build pass.

## Contract
- `POST /auth/password-reset` with `{"email": "…"}`: `202` `{"message": "…"}`, whether the address is known or not.
- `POST /auth/password-reset/confirm` with `{"token": "…", "newPassword": "…"}`: `204`, or `400` with `INVALID_RESET_TOKEN` or `VALIDATION_ERROR`.
- `POST /admin/members/{id}/suspend` with `{"reason": "…"}` and `POST /admin/members/{id}/reinstate` without a body: `204`, or `400` `VALIDATION_ERROR`, `403` `FORBIDDEN`, `404` `NOT_FOUND`, `409` `CONFLICT`, `502` `EMAIL_NOT_SENT`.

Errors: `{"error": {"code": "…", "message": "…"}}`. All four can also answer `401`, and the first two `429` `TOO_MANY_REQUESTS`.

## Steps
1. `web/src/features/auth/types.ts`: `PasswordResetProblem`, a union on `kind` with `link_not_valid`, `weak_password` (with the server's rules as a list), `too_many_tries` and `unknown`. All `readonly`.
2. `web/src/features/auth/passwordResetProblem.ts` (new): `toPasswordResetProblem(error: unknown)`, with a type guard and no cast. Test: `passwordResetProblem.test.ts`, one case per code, a network error and a body without a code.
3. `web/src/features/auth/api.ts` and `hooks.ts`: `requestPasswordReset`, `confirmPasswordReset`, `useRequestPasswordReset()` and `useConfirmPasswordReset()`. Tests: `api.test.ts` and `hooks.test.tsx`.
4. `web/src/features/members/suspensionProblem.ts` (new): `toSuspensionProblem(error: unknown)` with `reason_not_valid`, `not_allowed`, `not_found`, `wrong_status`, `email_not_sent` and `unknown`. Test: `suspensionProblem.test.ts`.
5. `web/src/features/members/api.ts` and `hooks.ts`: `suspend(id, reason)`, `reinstate(id)`, `useSuspendMember()` and `useReinstateMember()`, which invalidate `['members']` as `useApproveMember` does. Tests: `api.test.ts` and `hooks.test.tsx`: a refusal invalidates nothing.
6. `web/src/test/mocks/handlers.ts`: the four routes with their success. A refusal is up to each test.

## Do not
- Do not add a page, a route, a dialog or a text for a person. The screens translate a problem.
- Do not guess from an answer whether an address exists. The server gives no hint, and the hook must not make one up.
- Do not keep a token or a new password in the React Query cache or in storage. These are mutations; reset them after use.
- Do not send the login header to the reset routes when somebody else is logged in: look at how `authApi.login` is called.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
