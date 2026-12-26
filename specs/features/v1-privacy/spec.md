# Privacy pack, POPIA (v1-privacy)

Plan step: S32, the code part of milestone M6 in `specs/requirements/v1.md`. The funded part is S48. GitHub: [v1-privacy](https://github.com/ossewawiel/munserv/milestone/7).

## Goal
A member knows what the pod does with their data before they give it, can get a copy, and can have it removed. The people who run a pod have a list of every company that gets data, and written steps for a bad day. What a lawyer must decide is marked, and is not guessed.

## Actors
- **Member**: reads and accepts the notice, exports and erases their own data.
- **Administrator**: exports or erases for a member of their area who asks.
- **Operator**: runs the pod, follows the breach and the restore procedure.
- **Responsible party and lawyer**: settle the notice, the periods and the grounds (S48).
- **The prover**: writes the tests that prove the exits, after the code has merged.

## What the code does today (read on master `ec753e9`, 2026-12-25)
| What | Where | Settled by |
|---|---|---|
| No notice, no consent. The form sends name, email, phone, address and home location | `RegisterForm.tsx`, `RegistrationService.registerMember` | B50, B51, W53, B59 |
| The status `deleted` exists and nothing sets it. `DELETE /admin/members/{id}` only rejects a waiting registration | `MemberStatus`, `AdminController` | B54, B55 |
| An issue needs its reporter: `issues.reporter_id` is `NOT NULL` with `ON DELETE RESTRICT` | V008 | B54 keeps an empty shell |
| Names stand in free text: four kinds of ground admin messages, and a verification request copies the description of the issue | `GroundAdminService`, `MessageFactory` | B54 |
| An access token lives 15 minutes, a refresh token 7 days, and neither looks at the member's status or at a deleted administrator (#671) | `JwtService`, `AuthService.refreshToken` | B53 |
| The phone keeps the email, password, PIN and profile, and after M2 the queue, the list and the photos | `secure_storage.dart`, `specs/features/v1-photos/` | M37 |
| Google's Android backup may copy the app's files | `AndroidManifest.xml` has no `allowBackup` | M37 |
| Nothing is ever deleted because it is old, and nothing closes a `fixed` issue by itself | no job | B58 |
| Names, emails and hashes go into the log at `TRACE` | `application.yml` | B17 (#396), in M1 |

`application-local.yml` was not read: the project settings deny it.

## Decisions
| Question | Choice | Why |
|---|---|---|
| Source of the notice | The backend, from text files that a pod can replace | One text for app and portal; each pod has its own responsible party |
| Its text | A placeholder that says so, in three languages | Only a lawyer writes the real one |
| Language | The reader picks it, whatever the language of the app | The app ships English only until M7 |
| Version | One for all languages, in a file beside the texts | The consent must name one text |
| A new version | Invalidates nothing. The app shows it at each start until the member accepts | Blocking a burst pipe report for a changed text helps nobody |
| Members from before | No consent is invented. The app asks them in the same way | A row that nobody caused is a false record |
| Consent at registration | Optional on the server first (B51), required once the portal sends it (B59) | Registration keeps working in between |
| Erasure | At once, no way back. The row stays as an empty shell | The issues keep a reporter, and nobody has to remember to finish the job |
| The erased member's issues | Stay, with state, heat, place and history | They describe the street |
| Names in text | Replaced by `[removed]` in every text linked to the member; messages about them are deleted | A name that survives in a text is not erased |
| Photos | Stay until their period ends; `taken_at` and `taken_location` go at once | Evidence of the street, against a hint to somebody's home |
| Verifications, ground admin | Outcome and time stay without a name; pending ones expire; applications go | The outcome belongs to the issue |
| Audit | A row with the member's id, never a name; the member as actor has no email | Provable without keeping what was erased |
| A queued report | The tokens die first, then the app wipes the phone when it hears `ACCOUNT_DELETED` | A report must not arrive after the erasure |
| Backups | Kept until they run out. After a restore, erase again from the log (I24) | A backup cannot be edited |
| Who | The member with their password; an administrator of the area with the typed name; never a support grant | A mistake cannot be undone |
| Export | One ZIP with `data.json` and the photos, not kept anywhere. Holds the photo facts too | Readable for a person and for a program |
| Retention | Photos 12 months, issues 36 months after `fixed`, `closed` or `rejected`; settings of the pod. The job is off until the pod turns it on | A proposal; long enough for a report over a year |
| Later tables | A test fails when a new reference to `members` has no rule for erasure and export | Duplicate linking and M8 will add some |

## Questions for the project owner
1. **The two periods.** 12 months for photos and 36 for finished issues are a guess with a reason, not a rule from anywhere. The responsible party decides. Reports lose the months that are deleted. Until then the job is off (`RETENTION_CRON`), because what it deletes is gone for good.
2. **May a member erase themselves at once**, without an administrator who looks at it? This plan says yes.

3. **May `POST /auth/complete-registration` go?** No client calls it, and it would be a way around the consent. B59 asks for a yes on #459 first.

## For the lawyer (S48)
The text of the notice; which use of data rests on consent; whether a changed notice needs a new consent; the periods; whether photos and street addresses may stay after an erasure; whether administrators need a consent and an erasure too; the s72 ground and any s21 contract for each processor; the points in the breach procedure.

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B50 Anyone can read the privacy notice in three languages | #448 | backend | M6-3 |
| B51 Registration stores which privacy notice the person accepted | #449 | backend | M6-1 |
| B52 A member can accept a newer privacy notice | #450 | backend | scope only |
| B53 Tokens of a deleted member or administrator stop working at once | #451, #671 | backend | M6-1 |
| B54 Erasing a member removes their data and keeps the issues | #452 | backend | M6-1 |
| B55 A member or an administrator can erase a member's data | #453 | backend | M6-1 |
| B56 The backend can put everything about a member in one file | #454 | backend | M6-1 |
| B57 A member or an administrator can download a member's data | #455 | backend | M6-1 |
| B58 Old photos and old finished issues are deleted | #456 | backend | scope only |
| B59 Nobody can register without accepting the privacy notice | #459 | backend | M6-1 |
| W52 The portal can read the notice, and export or erase a member | #457 | web | M6-1 |
| W53 People read and accept the privacy notice when they register | #458 | web, screen | M6-1 |
| W54 Administrators export or erase a member on the members page | #460 | web, screen | M6-1 |
| M37 A deleted account leaves nothing on the phone | #461 | mobile | M6-1 |
| M38 The app can read the notice, accept it, and export or erase | #462 | mobile | M6-1 |
| M39 The app shows the privacy notice, and asks when it is new | #463 | mobile, screen | scope only |
| M40 A member gets or erases their data on Profile | #464 | mobile, screen | M6-1 |
| I23 One list names every processor | #465 | infra, document | M6-2 |
| I24 A written procedure for a data breach and for a restore | #466 | infra, document | scope only |
| PROOF-M6-1 Prove exit M6-1: export and erasure work end to end, and consent stores its version | #467 | backend, web and mobile tests | M6-1 |
| PROOF-M6-2 Prove exit M6-2: the processor list is complete and marked open | #468 | web tests | M6-2 |
| PROOF-M6-3 Prove exit M6-3: the notice promises no South African storage | #469 | backend tests | M6-3 |

"scope only" means that the plan asks for it and no exit names it, so no proof waits for it.

## Contract
New: `GET /privacy-notice`, `POST /members/me/consents`, `GET /members/me/export`, `POST /members/me/erasure`, `GET /admin/members/{id}/export`, `POST /admin/members/{id}/erasure`. Changed: `POST /auth/register/web` takes the version and language and can answer `notice_outdated`; `GET /members/me` has `noticeToAccept`; every route can answer `401` `ACCOUNT_DELETED`; the refresh can answer `account_deleted`; the member list has no deleted members. Gone with B59: `POST /auth/complete-registration`, which no client calls. The shapes stand in the handoffs.

## Domain
New: `privacy-notice.md`, `consent.md`, `personal-data.md` (export, erasure, retention period), `processor.md`. Changed: `member.md`, `message.md`, `audit.md`, `photo.md`, `issue.md`, `ground-admin.md`, `verification.md`, `queued-report.md`.

## Processors that the plan did not name
Found in the code: location services of Google on Android and of the browser, Google's Android backup, Cloudflare (the tunnel of M5, and R2 in code until #409). From the plan: the photo store, the backup storage, the alert service, and GitHub. I23 gives each a row.

## Design
Four stories change a screen: W53, W54, M39 and M40. They follow `design/direction.md` and wait for an approved canvas in `design/canvases/v1-privacy/`. Everything without a screen can be built before that.

## Known limits
- A nickname, or a name in a text that is not linked to the member, is not found.
- A photo can show a face, a number plate or a house. It stays until its period ends.
- An administrator's own data has no export and no erasure.
- A person who waits for approval has no export, and the row stays until somebody approves or rejects it.
- Rows of the audit log are never deleted.

## Out of scope
- An email that confirms an erasure, and refusing the tokens of a suspended member: M8. It extends the check of B53, and its messages follow the new rule in `domain/message.md`.
- What the AI helper may send: M11.
- Replacing Nominatim, the map tiles or Google Fonts.
