---
issue: 139
story: FIX139
title: "A new pod admin sees the welcome message on the Messages page"
platform: web
status: completed
depends_on: []
touches:
  - web/src/features/messages
ui: false
user_facing: true
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-30"
files_changed:
  - web/src/features/messages/MessagesPage.test.tsx
tests_added:
  - "MessagesPage > should list the welcome message for a new administrator"
  - "MessagesPage > should show the first tasks when the welcome message opens"
  - "MessagesPage > should mark the welcome message read when it is opened"
---

# FIX139 · New pod admin sees the welcome message (Web)

Read `domain/README.md`, `domain/message.md` and `domain/admin-role.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs.

`ui: false`: no screen changes; W16 (#27) already renders `admin_welcome`. `user_facing: true`: this closes a failed eyeball check, and an administrator sees the result.

**What the planner found.** The dev database shows the cause was a stale backend, not the web. `podadmin.piet@munserv.local`, created at 16:26 UTC on 2026-09-06 (13 minutes before this issue), has no `admin_welcome` row: the backend that served the eyeball did not run B10 (#100). PR #116 changed only web files, so the backend kept running. `piet.podadmin@munserv.local`, created at 17:27 UTC, has its welcome row with status `read`: the web listed it and opened it. No page-level test pins this path, so this story adds one. The console now restarts any service whose checkout HEAD moved (`scripts/console/ensure.py`, `restart_reason`).

## Outcome
A page test proves that a new administrator's welcome message from `GET /messages` is listed, opens with its tasks and is marked read. The eyeball re-runs the failed check against a backend started from this branch.

## Acceptance criteria
Issue #139 has no checklist; the planner derived these from its Expected line.
- [ ] AC1: A pod admin created from Pod Administrators who sets a new password and presses "Skip for Now" lands on the dashboard and stays signed in.
- [ ] AC2: That admin's Messages page lists the unread "Welcome to MunServ" message; opening it shows the initial tasks and marks it read.
- [ ] AC3: `web/src/features/messages/MessagesPage.test.tsx` proves an `admin_welcome` message from `GET /messages` is listed, opened with its tasks and marked read.
- [ ] AC4: `pnpm lint`, `pnpm typecheck`, `pnpm test:run` and `pnpm build` pass.

## Visual (ui stories only)
None.

## Contract
No change. From `specs/contracts/openapi.json`: `GET /api/v1/messages` (`listMessages`, query `status`, `type`, `page` 1-based, `size`) answers `MessageListResponse` `{ items: MessageResponse[], total, page, unreadCount }`. `GET /api/v1/messages/{id}` answers one `MessageResponse`. `PATCH /api/v1/messages/{id}/read` marks it read. A welcome message on the wire, as B10 creates it:
```json
{ "id": "msg-welcome", "type": "admin_welcome", "title": "Welcome to MunServ",
  "body": "Welcome, Jane Ward. Your administrator account is ready. Complete the tasks below to get started.",
  "recipientId": "admin-1", "recipientType": "admin", "senderType": "system", "status": "unread",
  "actionType": "acknowledge", "createdAt": "2026-01-19T11:00:00Z",
  "metadata": { "tasks": ["Change your temporary password.", "Complete your profile (optional, you can skip it).", "Open Messages to see what needs your attention."], "role": "pod_admin" } }
```

## Steps
1. `web/src/features/messages/MessagesPage.test.tsx` (new). Set it up like `web/src/features/pod-settings/PodSettingsPage.test.tsx`:
   - `vi.mock` `@/components/templates/DashboardLayout` (render children) and `@/components/molecules/Breadcrumbs` (render `null`). Mock `react-i18next` as `MessageDetail.test.tsx` does: `t: (key, fallback) => fallback || key`.
   - Render `<MessagesPage />` inside `QueryClientProvider` (queries and mutations `retry: false`) and `MemoryRouter initialEntries={['/messages']}`. Add `Routes` for both `/messages` and `/messages/:id`, as `App.tsx` does. jsdom has no `matchMedia`, so the page renders its desktop layout and opens the first message.
   - In `beforeEach`, `server.use` (from `@/test/mocks/server`) three handlers for the message above: `*/messages` answers `{ items: [welcome], total: 1, page: 1, unreadCount: 1 }`, `*/messages/:id` answers `welcome`, and `*/messages/:id/read` pushes `params.id` onto a module-level `readCalls` array and answers `{ ...welcome, status: 'read' }`. Reset `readCalls` to `[]` in the same `beforeEach`.
   - `should list the welcome message for a new administrator`: `await screen.findByRole('button', { name: /Welcome to MunServ/ })`.
   - `should show the first tasks when the welcome message opens`: find the heading `Welcome to MunServ`, then assert `Your first tasks`, all three task strings and a `Dismiss` button.
   - `should mark the welcome message read when it is opened`: click the list button with `userEvent`, then `await waitFor(() => expect(readCalls).toContain('msg-welcome'))`.
   Test: `cd web && pnpm exec vitest run src/features/messages/MessagesPage.test.tsx`. All three should pass on master. If one fails, that failure is the bug: fix it in `web/src/features/messages/MessagesPage.tsx` only, and say what you changed in the PR body.

## Do not
- Do not touch the backend: B10's `PodAdministratorService` creates the message, and the dev database proves it.
- Do not edit `web/src/test/mocks/handlers.ts`; override handlers in the test with `server.use`.
- Do not refactor `MessagesPage.tsx`, `MessageList.tsx` or `MessageDetail.tsx` when the tests pass. That includes the mark-as-read effect.
- Do not edit the completed FIX114 handoff (`specs/features/pod-chief-mvp/completed/077-...`), `spec.md` or any other handoff in this folder.
- Do not add a role-specific landing page or change `api-client.ts`; FIX114 settled both.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: New pod admin finishes onboarding and stays signed in
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as podchief@munserv.local with password podchief123.
    - Click "Add administrator", enter a new email and name, pick Pod Admin, and submit.
    - Copy the temporary password shown.
    - Log out, then log in as the new administrator with that password.
    - Set a new password, then press "Skip for Now".
  expect: The new administrator lands on the dashboard and is still signed in.
  covers: [AC1]
- id: E2
  title: The welcome message shows on the Messages page
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - As the administrator from E1, open http://localhost:3000/messages.
    - Click the "Welcome to MunServ" message.
  expect: The welcome message is at the top of the inbox, and its detail lists the tasks under "Your first tasks" with a Dismiss button.
  covers: [AC2]
- id: E3
  title: The welcome message is stored and marked read
  as: none
  services: [db]
  url: http://localhost:3000/messages
  steps:
    - "`docker exec munserv-db psql -U munserv -d munserv_dev -c \"select a.email, m.type, m.status from messages m join admins a on a.id = m.recipient_id where m.type = 'admin_welcome' order by m.created_at desc limit 1;\"`"
  expect: The one row shows the E1 administrator's email, admin_welcome and status read.
  covers: [AC2]
```
