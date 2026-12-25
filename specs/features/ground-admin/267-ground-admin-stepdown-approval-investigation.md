# Investigation: a ground admin's step-down never takes effect

Issue: #267 · Investigated 2026-12-25 on `e50224f` · Platforms: backend, web · Fix handoffs: `267-ground-admin-stepdown-approval-backend.md`, `267-ground-admin-stepdown-approval-web.md`

## Problem
A ground admin asks to step down and gets `pending_approval`. Nothing after that point ends the role. They stay `active` and keep getting verification requests until an admin revokes them.

## Steps taken
1. Read `domain/ground-admin.md`, `domain/message.md`, V013, V018 and V020, and the archived messaging spec for the intent.
2. Followed `POST /members/me/ground-admin/stepdown`, then `POST /messages/{id}/action` from the portal's `MessageDetail` to `MessageService.performAction`.
3. Ran a scratch copy of the backend on Testcontainers in three states: unchanged, with the #265 fix only, and with both fixes.

## Root cause
Three links are broken in a row.
1. **Delivery.** No admin receives the request. That is #265.
2. **Effect.** `MessageService.kt:182` calls the domain only for `GROUND_ADMIN_INVITATION`. Any other type falls to `:221`, which marks the message `actioned` and stops. `GroundAdminService` has no method that approves a step-down. With #265 fixed, approve answers `200` and the row stays `active`.
3. **Refusal, in web.** `MessageDetail.tsx:91-92` sends `decline` for every negative button. The backend accepts only `approve` or `reject` for `approve_reject` (`MessageService.kt:268`), so the Reject button gets `400`. `MessagesPage.tsx` has no error handler, so the admin sees nothing happen.

`MessageDetail.test.tsx` checks that Reject opens the dialog, and it checks the value sent only for `accept_decline`.

## What the domain says
- `message.md`: acting on a message performs the domain operation and marks it `actioned`.
- `ground-admin.md`: `inactive` means stepped down or revoked. An ended role keeps `is_ground_admin = true`.

So approval sets `inactive`, through `Member.demoteFromGroundAdmin()`, as revoke does. V013 and V018 already allow it. No migration is needed.

## Readings taken, to confirm
The domain is silent on these. Each is the smallest reading that makes the step-down work.
1. **Reject changes nothing except the message.** The member keeps the role. The archived spec lists only Approve for this message, while the code offers both.
2. **The member gets no message about the answer.** No message type exists for it. A new type needs a migration and a change on three platforms, and `ground_admin_revocation` would say "revoked", which is untrue. The app shows the role is gone at the next load.
3. **A request from an earlier term does not count.** Each admin of the sector holds a copy. The chief's copy can sit unread for months while the member is revoked and invited again. Approving it then must not end the new term, so the service compares the message time with `ground_admin_since` and answers `409`.

## Evidence
| Case | Unchanged | #265 only | Both |
|---|---|---|---|
| Admin finds the request in the inbox | No | Yes | Yes |
| Approve | Not reachable | `200`, row `active` | `200`, row `inactive` |
| Second admin approves their copy | Not reachable | `200`, no effect | `409` |
| Second admin rejects their copy | Not reachable | `200` | `200`, row stays `inactive` |
| Reject | Not reachable | `200`, row `active` | `200`, row `active` |
| Approve a request from an earlier term | Not reachable | `200`, no effect | `409`, row `active` |

`decline` on an `approve_reject` message answered `400` on the same copy. The web half is read in code and was not run in a browser.

### Test runs
The three fixes ran together on the scratch copy. The full backend suite ran 1378 tests, and 5 failed for reasons outside the fixes:
- Three were a mistake in the scratch filter test: it called `.map` on a `JsonNode`. The corrected test passes.
- `OpenApiContractTest` rewrote its file because of Windows line endings. The content is the same, and the second run passed.
- `GroundAdminApplicationTest` compares two timestamps taken in a row and expects them to differ. On this Windows clock they are sometimes equal. A different test of that class failed in the next run, and the fixes do not touch the class it tests.

`ktlintMainSourceSetCheck` passed. The shared `endRole` method was added after the full run, and only the ground admin, message and contract tests ran on it.

## Affected components
- Backend: `groundadmin/service/GroundAdminService.kt`, `messages/service/MessageService.kt`, `domain/ground-admin.md`.
- Web: `features/messages/components/MessageDetail.tsx`.
- Mobile and database: no change. `GroundAdminStatusCard` holds the step-down button, but no screen uses that widget. See Open.

## Overlap
#270 (a verification assigned to a revoked ground admin stays pending) applies to a step-down in the same way. This work does not solve it. The #270 handoff changes `revoke` only and says not to touch step-down, because step-down does not end the role today. After this work it does. So the backend handoff puts the write in one private method, `endRole`, which `revoke` and `approveStepDown` share. The #270 call belongs in that method, whichever story lands first. Both stories edit `GroundAdminService.kt` and `domain/ground-admin.md`, so they cannot run at the same time.

## Open
1. **The app has no way to step down.** `GroundAdminStatusCard` has no caller in `mobile/lib`, and nothing calls the `stepDown` provider. A member can step down only through the API. It needs its own mobile issue, and a canvas.
2. **Approve on an application message has no effect either.** See the #265 record. Its place is the same `performAction`, beside the new branch, and it calls the existing `approveApplication` and `declineApplication`.
3. **Copies stay open.** When one admin answers, the other copies keep their buttons. For a step-down, Reject still clears the copy. Whether one answer should close every copy is a product decision.
4. **The portal shows no error when an action fails.** A `409` looks like a dead button. New copy on a screen needs a canvas, so it is not in the web handoff.
5. **The chip shows `approve`.** `actionResults` in the locale file has `approved` and `rejected`, and the backend stores the action itself.
6. **A second request while one is open** sends a second set of messages. Nothing records that a request is pending.

## Risk
Medium for order: without #265 the backend fix is correct and unreachable. Low otherwise. The invitation path keeps its behaviour, and existing tests cover it.
