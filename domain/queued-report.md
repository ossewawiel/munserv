# Queued report

## Definition
A report, with its photos, that the app keeps on the member's phone until the server confirms all of it.

## Why it exists
Potholes and burst pipes are often where the signal is not. The member reports on the spot, and the app sends the report when the phone has signal again. Nothing the member captured is lost in between.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | None: the server never sees a queue. It sees a report sent again with the same ids |
| Database | None |
| TypeScript | None |
| Dart | None yet; story M21 adds the model and lists its names in `language.yaml` |

## States and transitions
`queued_report_status`: `waiting` ↔ `refused`. A confirmed report leaves the queue, so there is no third value.

| From | To | When |
|---|---|---|
| (new) | waiting | The member submits a report |
| waiting | (gone) | The server confirmed the issue and every photo |
| waiting | refused | The server answered that it does not accept the report, or one of its photos |
| refused | waiting | The member corrected the report and sent it again |
| refused | (gone) | The member deleted the report |

## Invariants
- The app gives the report and each photo an id when the member submits. A retry sends the same ids, so the server makes one issue and one of each photo.
- No signal, a server that is down and an expired login are not refusals. The report stays `waiting`.
- A refusal keeps the server's reason, and the member can read it.
- A queued report belongs to the member who made it. Another member on the same phone never sees or sends it.
- Logging out keeps the queue. It goes on when the same member logs in again.
- [Erasure](personal-data.md) deletes the queue. When the server says that the account is deleted, the app deletes that member's queue too, and sends nothing (story M37).
- The queue stays on the phone: Google's backup of the app leaves it out (story M37).

## Relationships
- Becomes an [issue](issue.md) with [photos](photo.md) once the server confirms it.
- Belongs to a [member](member.md).

## Say / do not say
- Say **queued report**, and **queue** for all of them. Do not say "draft" (the member has submitted it), "outbox" or "pending" (that is a member or a verification waiting for a person).

## Decided by
`specs/requirements/v1.md`, M2; `specs/features/v1-photos/spec.md`.
