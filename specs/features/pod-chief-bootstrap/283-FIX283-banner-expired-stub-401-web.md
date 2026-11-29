---
issue: 283
story: FIX283
title: "SupportGrantBanner stories stub 403 for an expired grant; the backend answers 401"
platform: web
status: completed
depends_on: []
touches:
  - web/src/components/organisms
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-29"
files_changed:
  - web/src/components/organisms/SupportGrantBanner.stories.tsx
  - web/src/components/organisms/SupportGrantBanner.test.tsx
tests_added:
  - "SupportGrantBanner: should show the expired label when the current grant answers 401"
---

# FIX283 · SupportGrantBanner stories stub 401 for an expired grant (Web)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so.

## Outcome
The `Expired` Storybook story of `SupportGrantBanner` stubs the status the backend really sends for a revoked or expired support grant token (401), and a unit test pins how the banner renders on that 401.

## Acceptance criteria
- [ ] AC1: Stub 401 in `pinExpiredCurrentGrant` (`web/src/components/organisms/SupportGrantBanner.stories.tsx`).
- [ ] AC2: Correct the comment (lines 31-32 say "the 403 an expired/revoked grant token actually gets").
- [ ] AC3: Verify whether a 401 goes through the web client's auth handling (refresh or logout) so the story renders differently from the 403 stub. If the rendered story changes, the visual baseline changes and needs the `design-approved` label.

## Contract
No change. `GET /api/v1/support-access/grants/current` (operationId `getCurrentSupportGrant`, tag `Support Access`) in `specs/contracts/openapi.json`:
```json
"401": { "description": "Not authenticated, or the grant is revoked or expired (the activity filter clears the token's authentication before this controller runs)" },
"403": { "description": "Not a support grant token" }
```
`specs/contracts/api.md`, Error conventions: "A revoked or expired grant token gets 401 `UNAUTHENTICATED`. A token with no grant gets 403 `not_support_grant`."

## Planner's answer to the open question (AC3)
The planner read the code. The rendered story should not change:
- `web/src/lib/api-client.ts` response interceptor: `shouldEndSession` is true for any 401 (outside login and register). It is also true for a 403 while `localStorage.supportGrant` is set. The story stores a grant in `withStoredGrant`, so the old 403 stub and the new 401 stub take the same branch. That branch clears the four auth keys and emits `session-expired`. There is no token refresh on either status.
- `web/.storybook/preview.tsx` mounts no `SessionExpiredHandler`, so nothing listens to `session-expired` in Storybook. Nothing redirects.
- `useAuth` reads `supportGrant` once in a `useMemo`, so the cleared storage does not unmount the banner. The query errors, `data` stays undefined, the countdown is 0, and the chip shows `supportGrant.expired`.

Step 2 turns this into a test. If the test or CI shows otherwise, follow "If the baseline changes" below.

## Steps
1. `web/src/components/organisms/SupportGrantBanner.stories.tsx`:
   - Line 57: in `pinExpiredCurrentGrant`, change `{ status: 403 }` to `{ status: 401 }`.
   - Lines 31-32: rewrite the comment's end to say: each story pins the grant it stored, or the 401 a revoked or expired grant token gets; 403 `not_support_grant` is only for a token with no grant (see `specs/contracts/api.md`, Error conventions).
   - Change nothing else in the file.
   Test: the `visual-web` CI job (`pnpm test:visual`) passes with the existing `organisms-supportgrantbanner--expired--{light,dark}.png` baselines unchanged.
2. `web/src/components/organisms/SupportGrantBanner.test.tsx`: add `it('should show the expired label when the current grant answers 401', ...)`, built like the existing tests:
   - Use fake timers with `setSystemTime` at a fixed now. Mock `useAuth` to return a `supportGrant` whose `expiresAt` is 1 second before that now.
   - Put `localStorage.setItem('supportGrant', ...)` and `localStorage.setItem('accessToken', 'test-token')` in place, as the story does.
   - Add `server.use(http.get('*/support-access/grants/current', () => new HttpResponse(null, { status: 401 })))`, then render `<Harness />`.
   - Use `waitFor` to assert that `bannerText()` is `'Support access expired'` and that `localStorage.getItem('supportGrant')` is `null`. The second assertion proves the interceptor's session-end branch ran.
   - Clear `localStorage` in the existing `beforeEach`, or at the start of this test, so the keys do not leak.
   Test: `cd web && pnpm test:run src/components/organisms/SupportGrantBanner.test.tsx` passes.

## If the baseline changes
CI's `visual-web` job may fail on `Organisms/SupportGrantBanner/Expired`. That means the 401 renders differently, and the planner's reading above is wrong.
- Do not run `pnpm test:visual:update`. Do not commit any PNG under `web/e2e/visual/__screenshots__/`. Do not add the `design-approved` label.
- Report it in your final message. Name the story, say what differs (download the `visual-web-report` artifact: `gh run download <run-id> -n visual-web-report`), and say which interceptor branch caused it. `Baseline guard` holds the PR until the owner judges the new baseline and adds `design-approved` to it.

## Do not
- Do not change `web/src/lib/api-client.ts`. Its comment on lines 67-74 (the #117 note) is stale, but it is out of scope here.
- Do not change `SupportGrantBanner.tsx`, `useCurrentSupportGrant`, `useAuth` or the shared MSW handler in `web/src/test/mocks/handlers.ts`.
- Do not mount `SessionExpiredHandler` in the story or in `.storybook/preview.tsx` to "prove" the 401 path.
- Do not add a JSON error body to the 401 stub. No component reads it, and a body cannot change the render.
- Do not touch the `Active` or `Expiring` stories or `pinCurrentGrant`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
The visual check runs in CI (`visual-web`). A local render uses other fonts, so do not judge baselines locally. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. Include the AC3 answer: same render, or what differed. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
