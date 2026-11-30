---
issue: 140
story: FIX140
title: "A tab whose sign-in was replaced or removed in another tab ends its session"
platform: web
status: completed
depends_on: []
touches:
  - web/src/lib
  - web/src/components/organisms
  - specs/features/pod-chief-mvp
ui: false
user_facing: true
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-30"
files_changed:
  - web/src/lib/jwt.ts
  - web/src/lib/jwt.test.ts
  - web/src/lib/api-client.ts
  - web/src/lib/cross-tab-session.ts
  - web/src/lib/cross-tab-session.test.ts
  - web/src/components/organisms/SessionExpiredHandler.tsx
  - web/src/components/organisms/SessionExpiredHandler.test.tsx
  - specs/features/pod-chief-mvp/140-FIX140-session-follows-other-tabs-web.md
tests_added:
  - "web/src/lib/jwt.test.ts: should read the subject of a token"
  - "web/src/lib/jwt.test.ts: should return null for a malformed token"
  - "web/src/lib/jwt.test.ts: should return null when sub is missing"
  - "web/src/lib/cross-tab-session.test.ts: should end the session when another tab removes the token"
  - "web/src/lib/cross-tab-session.test.ts: should end the session when another tab clears storage"
  - "web/src/lib/cross-tab-session.test.ts: should end the session when another tab stores a token for another subject"
  - "web/src/lib/cross-tab-session.test.ts: should keep the session when another tab stores a token for the same subject"
  - "web/src/lib/cross-tab-session.test.ts: should ignore other keys"
  - "web/src/lib/cross-tab-session.test.ts: should stop listening after cleanup"
  - "web/src/components/organisms/SessionExpiredHandler.test.tsx: should show the message and redirect to login when another tab signs in as a different admin"
  - "web/src/components/organisms/SessionExpiredHandler.test.tsx: should not show the message when another tab signs in as the same admin"
  - "web/src/components/organisms/SessionExpiredHandler.test.tsx: should return a support user to login when the revoked grant answers 401"
---

# FIX140 · A tab follows sign-in changes made in another tab (Web)

Read `domain/README.md`, `domain/support-grant.md` and `domain/admin-role.md`. Found by eyeball check E2 of #116 (FIX114).

**Root cause.** The backend is correct: `SupportGrantActivityFilter` clears the context for a revoked grant, the request answers 401 (#117), and `api-client.ts` ends the session on 401. The tester ran both accounts in tabs of one browser. Tabs share `localStorage`, so the pod chief's login in tab B overwrote the super user's `accessToken` in tab A. Tab A then browsed on the pod chief's token ("became another pod admin"). Earlier, the super user's login in tab A had overwritten the pod chief's token, so tab B's revoke failed with 403 ("error occurred"). No tab notices when another tab replaces or removes the stored sign-in. One admin per browser stays the rule; a tab must stop pretending otherwise.

## Outcome
A revoked support grant ends the support user's session, and a tab whose sign-in another tab removed or replaced with a different admin says so instead of silently acting as that admin.

## Acceptance criteria
- [ ] AC1 (issue #140, verbatim): After the pod chief revokes the grant from another browser, and the support user navigates to any page: "The support user is returned to the login page with the session-expired message."
- [ ] AC2: When another tab of the same browser logs out, or its session ends, this tab shows the session-expired message and returns to the login page.
- [ ] AC3: When another tab of the same browser logs in as a different admin (or as the super user under a grant), this tab shows the session-expired message instead of continuing as the new admin; after it, the login page's usual redirect applies.
- [ ] AC4: When another tab logs in again as the same admin (same JWT subject), this tab keeps its session and shows no message.

## Visual
None. The existing session-expired snackbar in `SessionExpiredHandler` is reused unchanged.

## Contract
No contract change. `GET /api/v1/support-access/grants/current` (`getCurrentSupportGrant`) answers 401 when the grant is revoked or expired; `UnauthenticatedEntryPoint` answers 401 on every endpoint for that token. The admin JWT subject is the admin id; a support grant JWT's subject is the grant id (`domain/support-grant.md`).

## Steps
1. `web/src/lib/jwt.ts` (new): export `decodeJwtPayload(token: string): Record<string, unknown> | null`, moving the base64url parsing out of `decodeJwtExpirySeconds` in `api-client.ts`; export `decodeJwtSubject(token: string): string | null` (string `sub`, else `null`). Test: `web/src/lib/jwt.test.ts` `should read the subject of a token`, `should return null for a malformed token`, `should return null when sub is missing`.
2. `web/src/lib/api-client.ts`: make `decodeJwtExpirySeconds` use `decodeJwtPayload`; change no behaviour. Test: the existing `web/src/lib/api-client.test.ts` cases stay green unchanged.
3. `web/src/lib/cross-tab-session.ts` (new): export `watchCrossTabSession(): () => void`. It adds a `window` `storage` listener and returns its removal. Act only when `event.storageArea === localStorage` and `event.key` is `'accessToken'` or `null` (a `clear()`). Emit `authEvents.emit('session-expired')` when `newValue` is null, or when `decodeJwtSubject` of old and new differ (an undecodable token counts as different). Never write to `localStorage` here: the other tab owns the new token. Test: `web/src/lib/cross-tab-session.test.ts`, dispatching `new StorageEvent('storage', { key, oldValue, newValue, storageArea: localStorage })` on `window` (build tokens like `makeJwt` in `SessionExpiredHandler.test.tsx`): `should end the session when another tab removes the token`, `should end the session when another tab clears storage`, `should end the session when another tab stores a token for another subject`, `should keep the session when another tab stores a token for the same subject`, `should ignore other keys`, `should stop listening after cleanup`.
4. `web/src/components/organisms/SessionExpiredHandler.tsx`: add one `useEffect(() => watchCrossTabSession(), [])` (an event subscription, not data). Test: `SessionExpiredHandler.test.tsx` `should show the message and redirect to login when another tab signs in as a different admin` and `should not show the message when another tab signs in as the same admin` (dispatch the `StorageEvent`, assert the alert text and the `location` test id).
5. Same test file, AC1 regression: `should return a support user to login when the revoked grant answers 401`. Store `accessToken` and `supportGrant`, make MSW answer `*/support-access/grants/current` with 401 and body `{ error: { code: 'UNAUTHENTICATED', message: 'Authentication required' } }` (the shape `UnauthenticatedEntryPoint` writes), call `apiClient.get('/support-access/grants/current')`, assert the message, `/login`, and that `supportGrant` was removed.
6. Run the Eyeball checks against your branch (`scripts/eyeball-up.sh <pr>` after the PR opens) and note any route or account that differs in this handoff's Eyeball block.

## Do not
- Do not move tokens to `sessionStorage` or add per-tab sessions; one admin per browser is the rule.
- Do not clear `localStorage` from the storage listener, and do not reload the page.
- Do not change the backend, the support grant flow, `SupportGrantBanner`, `LoginPage`'s redirect or the 403 rules in `api-client.ts`.
- Do not edit other handoffs or `spec.md` in `specs/features/pod-chief-mvp/`; another story is being written there.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A revoked support grant logs the support user out
  as: super_user
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - In a private window, log in as podchief@munserv.local with password podchief123.
    - Open Pod Settings, then Support Access, and grant access as Pod Admin with any reason.
    - In a normal window, log in as the super user.
    - In the private window, click Revoke on the active grant.
    - In the normal window, click any menu item.
  expect: The normal window shows the session-expired message, then the login page.
  covers: [AC1]
- id: E2
  title: Logging out in one window ends the other window's session
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod chief.
    - Open the same address in a second normal window beside the first.
    - In the second window, log out.
    - Watch the first window.
  expect: The first window shows the session-expired message, then the login page.
  covers: [AC2]
- id: E3
  title: Another admin's login in one window ends the other window's session
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Open the login page in two normal windows side by side.
    - In the left window, log in as the pod chief.
    - In the right window, log in as podadmin@munserv.local with password podadmin123.
    - Watch the left window.
  expect: The left window shows the session-expired message before it shows the pod admin's pages.
  covers: [AC3]
- id: E4
  title: The same admin logging in twice keeps both windows signed in
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Open the login page in two normal windows side by side.
    - Log in as the pod chief in both windows.
    - In the left window, click any menu item.
  expect: The left window opens the page with no session-expired message.
  covers: [AC4]
```
