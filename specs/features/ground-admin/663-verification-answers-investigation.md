# Investigation: the answers of a check on site

Issues: #663, #664 · Investigated 2026-12-26 on `2bebe00` · Platforms: mobile, backend · Fix handoffs: `663-verification-answers-mobile.md`, `664-check-message-closes-backend.md`, `664-check-message-closes-mobile.md`

## Problem
- #663: a ground admin finds a bad repair and taps "Not Fixed". The issue stays `fixed`.
- #664: the message that asked for the check keeps asking after the answer.

## Steps taken
1. Read both issues, the domain files for verification, message, issue and issue state, and V016, V017 and V021.
2. Followed an answer from `verify_issue_page.dart` to `VerificationService.submitVerification`, and a message from `MessageFactory` to `MessageService.performAction` and to both clients.
3. Ran a scratch copy of the backend on Testcontainers: every outcome for both types, both directions of #664, and a trial of the #664 fix.
4. Read #255, #256, #258, #265, #267, #270, #381, #532, and the new M65 and M67 on `design/v1-look-phone-pages`.

## Root cause of #663, in mobile
The label is the last of four faults. The first two stop every answer, a yes included. All paths are under `mobile/lib/`.
1. **The pending check is never loaded.** `features/verification/presentation/pages/verify_issue_page.dart:325` reads `ref.read(pendingVerificationsProvider).value`. No page watches that provider, so the first read is still loading and gives null. The page says "Verification request not found" and sends nothing.
2. **The list cannot be parsed.** `shared/models/verification.dart:67` requires a `location` object. The server sends `latitude` and `longitude` beside each other, and `openapi.json` says the same. The cast of null fails for each item, so a second tap fails too. With an empty list, `pending.first` (`:328`) throws.
3. **Three of the five reasons are misspelled.** `features/verification/providers/verification_providers.dart:120` sends `reason?.name`, so `cannotFind`, `wrongLocation` and `notAnIssue`. The server answers `400`.
4. **The answer is always `cannot_verify`.** `verify_issue_page.dart:393` sends it for every reason. No code sends `not_found` or `not_fixed`.

Two smaller faults sit in the same lines. The fallback `pending.first` picks the check of another issue. A reason that was chosen and cancelled stays in `_selectedReason` and goes out with a later "Confirm".

## Root cause of #664, in backend and mobile
1. **Answer on the page.** `VerificationService.submitVerification` (`VerificationService.kt:204-206`) saves the verification and the issue, and touches no message. Every active ground admin of the sector got a copy, and all copies stay open. `adminOverrideState` (`:303`) expires checks and leaves their messages open as well.
2. **Answer on the message.** `MessageService.kt:269` accepts `confirm` and `cannot_verify`. Only an invitation has a branch (`:182`), so `:221` marks the message `actioned` and the verification stays `pending`. No screen reaches this today: the app shows only "Verify Now", and the portal's inbox belongs to admins, who never get these messages. The API reaches it.
3. **The app would not show it.** `Message.hasActions` (`shared/models/message.dart:91`) is true for a `dismissed` message. The message page is not loaded again after an answer.

## What the server does
Run, not read. No row wrote state history; #255 fixes that.

| Outcome | Check of a new issue, `reported` | Check of a fix, `fixed` |
|---|---|---|
| `confirmed` | `confirmed` | stays `fixed` |
| `not_found` | `rejected` | stays `fixed`, the answer has no effect |
| `not_fixed` | stays `reported`, the answer has no effect | `reopened` |
| `cannot_verify` | stays `reported` | stays `fixed` |

- Each answer completes the verification. A second one gets `409`.
- All three changes of state are legal in `IssueState`. The check for it is missing: when the issue moved on, an answer took `rejected` to `confirmed` and `closed` to `reopened`.
- #255 covers the legal check and the history row, AC1 and AC4. These handoffs do not repeat it.

| Message | Before | With the trial fix |
|---|---|---|
| The answerer's copy, after `not_fixed` | `unread` | `actioned`, `not_fixed` |
| Another ground admin's copy | `unread` | `dismissed` |
| All copies, after an override | `unread` | `dismissed` |
| `confirm` on the message | `200`, verification `pending` | `400`, nothing changes |

The trial ran 242 tests of the messages, verification, ground admin and issue access. Three failed. Two assert that `confirm` is accepted, and the handoff changes them. The third, `GroundAdminApplicationTest`, compares two timestamps and is the clock fault named in the #267 record.

## The mapping
| The ground admin picks | New issue | Fix |
|---|---|---|
| The main button | `confirmed` | `confirmed` |
| Not Fixed (new row, a text that exists) | not offered | `not_fixed`, no reason |
| Cannot find the issue | `not_found` + `cannot_find` | `cannot_verify` + `cannot_find` |
| This is not actually an issue | `not_found` + `not_an_issue` | `cannot_verify` + `not_an_issue` |
| Location seems incorrect | `cannot_verify` + `wrong_location` | the same |
| I am busy right now, I am away from the area | `cannot_verify` + `busy`, `away` | the same |

- At a new issue, the first two mean "I stood there and there is no such problem". That is `not_found`. A wrong pin means the issue may be real somewhere else, so it stays `reported`.
- At a fix, only "Not Fixed" may reopen. "Cannot find the issue" can mean that the hole is gone.
- What a member sees: the ground admin reads "Verification submitted", and the message then shows the answer. The reporter sees the issue as Confirmed, Rejected or Reopened, and no change after `cannot_verify`.

## Fix approach
1. #663 mobile: look up the check from the server for each answer, match the issue and the type, send the wire spelling, and map as above.
2. #664 backend: one method closes the messages of a verification. It runs after an answer and after each expiry. The message route refuses to answer a check, because it cannot carry an outcome, a reason or a photo.
3. #664 mobile: load the messages again after an answer, and show no button on a `dismissed` one.
4. Web needs no fix. `CONFIRM_VERIFY` in `MessageDetail.tsx:170` can never show in the portal. #267 also tests it, so its removal is a clean-up for later.

## With M67 (#650)
The fix needs no new page and no new text, so it goes in without a drawing, inside the reason dialog. **It merges before M67.** M67 is look only, and its page could not send an answer without this fix. The words "No, or I can't check" stay right, and become more so. The fix leaves "Cannot Verify" on the button for a new issue, although two of its reasons now reject. M67 repairs those words. PR #661 needs these edits first:
- `PhoneCheckReason` shows a new issue and stays as drawn, five rows. A check of a fix needs its own artboard with six rows, "Not Fixed" first.
- M67: take out "each reason of today goes out as `cannot_verify`", add 663 to `depends_on`, and take the rows from `VerificationAnswer`.
- M65: a check is answered with `confirmed`, `not_found`, `not_fixed` or `cannot_verify`, not with `confirm`. A `dismissed` message needs a sentence such as "Somebody else answered".

## Order
1. `663` mobile. It waits for nothing and can start now. #255 beside it is better: without it the answers that now arrive leave no history.
2. `664` backend, after #270. That puts it after #255, #258 and #256 as well, which edit the same methods. #265, #267 and #381 touch other lines of `MessageService`: no order, but not at the same time.
3. `664` mobile, after both. Then M65 and M67.

#532 adds one more place that expires checks. If it comes after `664` backend, it must close the messages there too.

## For the owner
1. **May one ground admin reject a report alone?** The server does it, and #255 keeps it. `domain/issue-state.md` names only the sector admin, and `rejected` has no way back. The app sends `not_found` either way, so a "no" changes only the server. Default: as the server does it.
2. **Does one "I am busy" end the check for everybody?** It does today, and nobody is asked again. After #664 the other messages close too. Default: as today. Since checks start by themselves (#666), `specs/features/v1-checks/` proposes another default: the check stays open for the others (B129, #674).

## Open
- The portal can neither ask for a check nor show an answer. `RequestVerificationDialog` and `VerificationHistory` have no caller, so the reason, the note and the photo reach no administrator. No open issue was found for it.
- The server accepts `not_fixed` for a new issue and `not_found` for a fix, and the answer is lost. The app never sends these pairs after the fix.
- `domain/issue-state.md` says `reopened` goes to `confirmed` by itself. No code does that.

## Risk
Medium for #663: answers arrive for the first time, and one of them ends an issue. Low for #664.

## Not run
There is no Flutter on this machine, so the mobile half is read in code. The faults 1 to 4 follow from the code, and the server's answers to them were run. The `postgres` MCP did not connect; the data comes from Testcontainers with the migrations of master.
