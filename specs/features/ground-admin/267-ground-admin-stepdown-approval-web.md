---
issue: 267
story: FIX267W
title: "The Reject button in the inbox sends the action the backend accepts"
platform: web
status: completed
depends_on: [265]
touches: [web/src/features/messages]
ui: false
user_facing: true
eyeball_exempt: [AC2]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - web/src/shared/types/message.ts
  - web/src/features/messages/components/MessageDetail.tsx
  - web/src/features/messages/components/MessageDetail.test.tsx
  - web/src/features/messages/MessagesPage.test.tsx
tests_added:
  - "MessageDetail: should send $action and the reason for $actionType (3 cases)"
  - "MessagesPage: should reject a step-down request with the reason"
---

# #267 · The Reject button in the inbox sends the action the backend accepts (Web)

Read `domain/README.md` and `domain/message.md` first. This handoff is complete on its own. The evidence is in `267-ground-admin-stepdown-approval-investigation.md`. The code does not need the backend half of #267. #265 must be merged for the Eyeball, because it puts these messages in the admin's inbox.

## Outcome
A sector admin can reject a step-down request from the portal inbox. Today the button gets a `400`, and the page shows nothing.

## Acceptance criteria
- [ ] AC1 On an `approve_reject` message, Reject and then Confirm calls `POST /messages/{id}/action` with `{"action": "reject", "note": "<reason>"}`, and the message becomes `actioned`.
- [ ] AC2 On an `accept_decline` message the same dialog still sends `decline`, and on a `confirm_verify` message it sends `cannot_verify`.

## Contract
`performMessageAction` in `specs/contracts/openapi.json` takes `action` and an optional `note`. The backend allows these pairs and answers `400` for any other:

| `actionType` | Positive | Negative |
|---|---|---|
| `accept_decline` | `accept` | `decline` |
| `approve_reject` | `approve` | `reject` |
| `confirm_verify` | `confirm` | `cannot_verify` |

## Steps
Write step 1 first and see the `reject` and `cannot_verify` cases fail with `decline`.
1. `web/src/features/messages/components/MessageDetail.test.tsx`, in `decline dialog`: `it.each` over the three action types and their button names (`Decline`, `Reject`, `Cannot Verify`). Click the button, type `Not eligible`, click Confirm, and expect `onAction` with the negative action from the table and `'Not eligible'`. It replaces `should call onAction with decline and reason when confirmed`.
2. `web/src/shared/types/message.ts`: next to `MESSAGE_ACTION_TYPES`, add `NEGATIVE_ACTIONS`, an `as const` record from the three action types to the values in the table.
3. `web/src/features/messages/components/MessageDetail.tsx`, `handleDeclineConfirm`: send the negative action for `message.actionType` in place of the literal `'decline'`. `actionType` is an optional `string`, so narrow it with a type guard beside the record. When it is not one of the three, the dialog cannot be open; return without sending. Do not cast.
4. `web/src/features/messages/MessagesPage.test.tsx`: one test that rejects an `approve_reject` message through the page. Let the MSW handler record the body, and expect `{ action: 'reject', note: 'Not eligible' }`.

## Do not
- Do not change the dialog title, the button labels or the layout. Nothing on the screen changes, so no visual baseline changes.
- Do not add an error message for a failed action. That is new copy on a screen and needs a canvas.
- Do not change the labels under `messages.actionResults`.
- Do not change the backend to accept `decline`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` once before the checks, so Sipho Dlamini is an active ground admin.

```yaml
- id: E1
  title: Reject works from the inbox
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Get the ground_admin token at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.
    - 'Execute http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/stepDownAsGroundAdmin with the body {"reason": "Moving away"}.'
    - Log in to the portal as the sector admin and open the newest message.
    - Click Reject, type a reason and click Confirm.
  expect: The buttons disappear and the message shows as Actioned.
  covers: [AC1]
- id: E2
  title: The rejected message stays answered
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages?status=actioned
  steps:
    - Do E1 first.
    - Reload the page with the Actioned filter.
    - Open Ground Admins.
  expect: The step-down request is in the Actioned list, and Sipho Dlamini is still an active ground admin.
  covers: [AC1]
```
