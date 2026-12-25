# Investigation: approval answers 500 when the mail server refuses

**Issue:** #165
**Date:** 2026-12-25
**Platforms:** Backend (fix). Web checked as the caller; see "Open".
**Handoff:** `165-TD165-approval-email-refused-backend.md`

## Problem

`POST /api/v1/admin/members/{id}/approve` answers `500 INTERNAL_ERROR` when the mail server refuses the approval email. The [member](../../../domain/member.md) stays `pending_approval` and the admin gets no reason.

## Decision (given, not reopened)

The approval stays rolled back. `specs/requirements/v1.md` keeps the approval email, because the new member has no password without it. The admin gets a specific error in the shape of `com.munserv.shared.api.ErrorResponse`.

## Steps taken

1. Followed the call: `AdminController.approveMember` (`AdminController.kt:364`), `RegistrationService.approveMember` (`RegistrationService.kt:80`), `EmailService.sendEmail`.
2. Listed every handler in `GlobalExceptionHandler` and every use of `EmailSendException`.
3. Reproduced it in a scratch copy of the backend, on Testcontainers, with a `JavaMailSender` mock that throws `MailAuthenticationException`.
4. Applied the fix in the scratch copy and ran the same test again.

| Code | Answer | Member afterwards |
|---|---|---|
| Today | `500 {"error":{"code":"INTERNAL_ERROR","message":"An unexpected error occurred"}}` | `pending_approval`, no password |
| With the fix | `502 {"error":{"code":"EMAIL_NOT_SENT",...}}` | `pending_approval`, no password |

## Root cause

`EmailService.kt:173-175` wraps any mail failure in `EmailSendException`, and that exception leaves the `@Transactional` `approveMember` (`RegistrationService.kt:107`), so Spring rolls back as wanted. `GlobalExceptionHandler` has no handler for it, so `handleGenericException` (`GlobalExceptionHandler.kt:113`) turns it into a 500 without a reason.

## Affected components

| Platform | Component | Effect |
|---|---|---|
| Backend | `GlobalExceptionHandler`, `ErrorResponse.kt` | Fix goes here |
| Backend | `BootstrapService.createPodChief` (`BootstrapService.kt:141`) | Same fault: `@Transactional`, same exception, same 500. The shared handler fixes it too. |
| Web | `MembersPage.tsx`, `handleApprovalConfirm` | Passes no `onError`. The dialog stays open and shows nothing, for this error and every other. |
| Mobile | none | Does not call the route |

## Fix approach

- Add an `EmailSendException` handler that answers 502 `EMAIL_NOT_SENT`. 502 says that a server behind this one refused. No other route uses it yet.
- Keep the exception. Catching it in `approveMember` and returning a `RegistrationResult` commits the transaction, and the member becomes active with a password nobody received.
- Extend `WebRegistrationApiContractTest`: it has the fixtures and a mock mail sender.

## Risk

- **Low.** One new handler; no change on the success path.
- The mock mail sender lives in a shared Spring context, so the test clears it in `finally`.
- The email leaves before the commit. If the commit then fails, the person holds a password that does not work. This exists today and this fix does not change it.
- The error bodies differ by area until #246 closes. The new answer uses the target shape, while the 400 and 404 of the same route keep the flat one.

## Open

- **Web:** the portal does not show the new error. It needs a UI story with approved wording.
- **M8:** the approval answer still carries the temporary password. `specs/requirements/v1.md` removes it under M8; this fix leaves it alone.
