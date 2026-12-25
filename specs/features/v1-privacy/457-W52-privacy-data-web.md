---
issue: 457
story: W52
title: "The portal can read the notice, and export or erase a member"
platform: web
status: pending
depends_on: []
touches: [web/src/features/privacy, web/src/features/auth, web/src/features/members, web/src/test/mocks, domain]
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

# W52 · The portal can read the notice, and export or erase a member (Web)

Read `domain/README.md`, `domain/privacy-notice.md`, `domain/consent.md` and `domain/personal-data.md` first. This handoff is complete on its own.

No screen calls these hooks yet; W53 (#458) and W54 (#460) do. B50 (#448), B51 (#449), B55 (#453) and B57 (#455) build the routes; when they are on master, check the types against `specs/contracts/openapi.json`.

## Outcome
A screen can read the notice, register with a consent, download a member's export and erase a member through typed hooks, and learns in a typed way why something was refused.

## Acceptance criteria
- [ ] AC1 A hook reads the notice in a given language, and gives it again without a request when the language was read before.
- [ ] AC2 The registration can carry `noticeVersion` and `noticeLanguage`. The refusal `notice_outdated` becomes a typed problem, and the notice is then read again.
- [ ] AC3 A hook downloads a member's export as a file with the server's file name, and another erases a member with the typed name. After an erasure the member lists and the count load again.
- [ ] AC4 Each error code of the contract becomes a typed problem, also when the answer to a download is an error. An unknown error becomes one general problem.
- [ ] AC5 The mock server answers all routes, and lint, typecheck, tests and build pass.

## Contract
`GET /api/v1/privacy-notice?language=en`, public:
```json
{"version": "placeholder-1", "language": "en", "title": "…", "sections": [{"heading": "…", "text": "…"}]}
```
`POST /auth/register/web` takes two more fields, optional for now: `"noticeVersion": "placeholder-1", "noticeLanguage": "en"`. New refusal, flat: `409 {"error": "notice_outdated", "message": "…"}`. An email that is taken is also a flat `409`, with another code: read it from `AuthController.registerWeb`.

`GET /admin/members/{id}/export`: `200` `application/zip` with `Content-Disposition: attachment; filename="munserv-export-2026-12-25.zip"`. Errors `{"error": {"code", "message"}}`: `403` `FORBIDDEN`, `404` `NOT_FOUND`, `409` `CONFLICT`, `503` `EXPORT_UNAVAILABLE`.

`POST /admin/members/{id}/erasure` with `{"fullName": "Thandi Nkosi"}`: `204`, or `400` `NAME_MISMATCH`, `403`, `404`, `409` as above.

## Steps
1. `web/src/features/privacy/types.ts` (new): `NOTICE_LANGUAGES = ['en', 'af', 'zu'] as const` with its union, `PrivacyNotice`, `NoticeSection`, and `MemberDataProblem`: a union on `kind` with `name_mismatch`, `not_allowed`, `not_found`, `wrong_status`, `unavailable` and `unknown`. All `readonly`.
2. `web/src/features/privacy/memberDataProblem.ts` (new): `toMemberDataProblem(error: unknown): Promise<MemberDataProblem>`. The body of a failed download is a `Blob`: read its text first. Read the body with a guard, never with a cast. Test: `memberDataProblem.test.ts`, one case per code, as JSON and as a `Blob`, a network error and a body without a code.
3. `web/src/features/privacy/api.ts` (new): `getNotice(language)`, `exportMember(id)` (`responseType: 'blob'`; gives `{file, fileName}`, with the name from `Content-Disposition` and `munserv-export.zip` without one) and `eraseMember(id, fullName)`. Test: `api.test.ts`.
4. `web/src/features/privacy/hooks.ts` (new): `usePrivacyNotice(language)` with the key `['privacy-notice', language]` and `staleTime: Infinity`; `useExportMember()`; `useEraseMember()`, which invalidates `['members']`. Test: `hooks.test.tsx`: a refused erasure invalidates nothing.
5. `web/src/shared/utils/saveFile.ts` (new): `saveFile(file: Blob, fileName: string)`, with an object URL that it frees again. Test: `saveFile.test.ts`.
6. `web/src/features/auth/types.ts`: the two optional fields on `RegisterRequest`. `hooks.ts`, `useRegisterMember`: on `notice_outdated`, invalidate `['privacy-notice']`, and give the caller a typed `RegisterProblem` (`notice_outdated`, `email_taken`, `unknown`). `RegisterPage` keeps showing the message it shows today. Test: `hooks.test.tsx`.
7. `web/src/test/mocks/handlers.ts`: the three routes. A refusal is up to each test.
8. `domain/privacy-notice.md`, the TypeScript row, and `domain/language.yaml`: `PrivacyNotice`.

## Do not
- Do not add a page, a route or a checkbox. W53 (#458) and W54 (#460) do, after the canvas.
- Do not put the notice text in `translation.json`.
- Do not keep the export in the React Query cache. It is a mutation, not a query, and the file is gone after the download.
- Do not write a message for a person here. The screens translate a problem.
- Do not log a member's name or the content of a file.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
