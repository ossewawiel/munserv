# Personal data

## Definition
Everything a pod holds that says who a member is, where they live, or what they did.

## Why it exists
The data belongs to the member. The member can get a copy of it, can have it removed, and can count on it not being kept for ever.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | None yet; stories B54 to B58 add `ErasureService`, `MemberExportService` and `RetentionJob` |
| Database | No table of its own |
| TypeScript | None |
| Dart | None |

## The three words
- **Export**: a ZIP file with everything the pod holds about one member, as `data.json` and a folder of photos.
- **Erasure**: taking a member's personal data out of the pod, at once and for good. The member's status becomes `deleted`.
- **Retention period**: how long the pod keeps something after its use has ended.

## Who
| Act | The member | An administrator | A support grant |
|---|---|---|---|
| Export | Their own | A member of their area | Never |
| Erasure | Their own, with their password | A member of their area, after typing the member's full name | Never |

A person whose registration is still waiting is rejected, not erased. That deletes the whole row.

## What erasure does
| Data | After erasure | Why |
|---|---|---|
| Name, email, phone, address, place of registration, password, PIN | Gone. The row stays as an empty shell with its id, sector and dates | The issues need a reporter |
| Issues: type, state, heat, report count, place, street address, state history | Stay | They describe the street, not the person |
| Free text about those issues, and the member's own notes | Stays, with the member's name, email and phone replaced by `[removed]` | The text belongs to the history of the issue |
| [Merged reports](issue.md) of the member | Stay with the main issue, like any issue. The main issue's texts are scrubbed of the member's name too | The administrator may have written about the member there |
| Photos of issues | Stay until their retention period ends | They are the evidence |
| Results of the [content check and of reuse](photo-check.md) | Stay with the photo until it goes. An export lists those of the member's own photos | They are about the picture |
| Photo facts (time and place of the picture) | Gone | They can show where the member lives |
| Verifications the member did | Stay, without a name. Pending ones expire | The outcome is part of the issue's history |
| Ground admin applications and role | Gone | They are only about the person |
| Messages to the member, from them or about them | Gone, also from the inbox of an administrator | A name stands in their text |
| [Member status history](member.md) | The rows lose the link to the member and stay as "somebody in this sector had this status from then to then". An export lists the member's own rows | The counts of past months must not change |
| Consents | Gone | Their purpose ended with the account |
| [Device registrations](device-registration.md) and the choice about push | Gone; the choice goes back to its default | There is nobody to send to |
| [Password reset](password-reset.md) tokens | Gone. An export leaves them out: a hash that lives one hour says nothing about the member | An old link must open nothing |
| Audit log | Gets a row with the member's id and no name | The pod must be able to show that it did this |
| Tokens | Refused on the next call and on the next refresh | A report from a queue must not arrive after erasure |
| The phone: queued reports, copies of lists and photos, login data | The app deletes them when the member erases, or when the server says that the account is deleted | See [queued report](queued-report.md) |
| Backups | Keep the data until they are deleted. After a restore, the erasures since that backup are done again | A backup cannot be edited |

The email address is free again: the same person can register anew, as a new member.

## Retention periods
Settings of the pod. The defaults are a proposal, and the responsible party decides:
- Photos, with the results of their photo check: 12 months after the issue became `fixed`, `closed` or `rejected`.
- The issue itself, with its state history, verifications and messages: 36 months after the same day.
- A row of the member status history: 13 months after that status ended, because the reports look back 12 months (story B113). The row of the status that a member has now stays. A row whose registration was rejected has no link to a person from that moment.
- A reopened issue starts again. An open issue is never deleted, however old it is.
- A [merged report](issue.md) and its photos go on the same days as those of its main issue, whatever its own state says (story B96).

## Invariants
- An erasure happens completely or not at all.
- Every table that points to a member has a rule for erasure and for export. A test fails when a new one has none.
- A [message](message.md) that names a member points to that member, so that erasure finds it.
- An export holds no other member's name, email, phone or address in fields of its own.

## Relationships
- About a [member](member.md); the [audit log](audit.md) records each export and erasure.

## Say / do not say
- Say **export**, **erase** and **erasure**. Do not say "delete the account" in code or specs; the button for the member may. Do not say "anonymise": the shell keeps an id.
- Do not say **archive** for retention. That is a ward or a sector.

## Decided by
`specs/features/v1-privacy/spec.md`. A lawyer still has to confirm the periods, and that the photos and street addresses may stay.
