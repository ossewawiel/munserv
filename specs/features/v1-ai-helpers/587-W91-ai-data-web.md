---
issue: 587
story: W91
title: "The portal can read the AI account and the duplicate hint"
platform: web
status: pending
depends_on: [579, 584]
touches: [web/src/features/pod-settings, web/src/features/issues, web/src/test/mocks, domain/language.yaml]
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

# W91 · The portal can read the AI account and the duplicate hint (Web)

Read `domain/README.md`, `domain/ai-helper.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

No screen uses this yet. W92 (#588) shows the AI account, W94 (#590) the duplicate hint. The reasons on a photo come with W93 (#589).

## Outcome
Hooks and types for the two screens, and a mock server that plays every case.

## Acceptance criteria
- [ ] AC1 One hook reads the account. Four save the key, remove it, set the limit and test the key. After each success the account on the screen is the new one.
- [ ] AC2 A refused save gives a problem that a screen can name: a bad key, a missing server secret, or unknown.
- [ ] AC3 The key is never kept: not in the query cache, not in the mutation state after the call, not in the browser's storage, not in a log.
- [ ] AC4 The types say what can be missing: the last four characters, the reason why the helpers are off, and the duplicate hint.
- [ ] AC5 The mock server answers for each state of the key and each reason. Lint, typecheck, tests and build pass.

## Contract
From B118 (#578) and B119 (#579), `GET /pod/ai`:
```json
{"key": {"state": "ready", "lastFour": "wXyZ", "savedAt": "…"}, "canSaveKey": true, "dailyLimitUsd": 1.00,
 "spentTodayUsd": 0.0123, "helpers": {"on": false, "reason": "privacy_notice"}}
```
`state`: `none`, `ready`, `unreadable`, `refused`. `reason`: `no_key`, `key_unreadable`, `key_refused`, `privacy_notice`, `limit_reached`; left out when `on` is true. `PUT /pod/ai/key` `{"key"}`, `DELETE /pod/ai/key`, `PUT /pod/ai/limit` `{"dailyLimitUsd"}` each answer with the account. `POST /pod/ai/key/test` answers `{"result"}`: `works`, `no_key`, `key_unreadable`, `refused`, `no_credit`, `limit_reached`, `unreachable`. A refusal is `{"error": {"code", "message", "details": {"reason": "secret_missing"}}}`.

From B124 (#584), `GET /issues/{id}`: `"duplicateHint": {"issueId": "…", "distanceMeters": 12}`, left out without a hint. Compare all with `specs/contracts/openapi.json` before you write the types.

## Steps
1. `web/src/features/pod-settings/ai/types.ts` (new): `AiAccount`, `AiKeyState`, `AiHelpersOffReason`, `AiKeyTestResult`, `AiAccountProblem`, all `readonly`, the unions from `as const` arrays.
2. `web/src/features/pod-settings/ai/api.ts` and `hooks.ts` (new): `useAiAccount`, `useSaveAiKey`, `useRemoveAiKey`, `useSetDailyAiLimit`, `useTestAiKey`, with the key `['pod', 'ai']`. `useSaveAiKey` has `gcTime: 0`, and calls `reset()` when it is done, because a mutation keeps its input. A test of the key reads the account again. Tests: `hooks.test.tsx`, with a search for the key in the query cache, the mutation cache and both storages after a success and after a refusal.
3. `web/src/features/issues/types.ts`: `DuplicateHint`, and the optional field on the detail of an issue.
4. `web/src/test/mocks/handlers.ts`: the five routes, with examples in `web/src/test/mocks/ai.ts` (new).
5. `domain/language.yaml`, `ai-helper`: the names under `typescript`.

## Do not
- Do not call the AI service from the browser, not to test the key either.
- Do not work out a cost in the portal.
- Do not change a page or a text.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
