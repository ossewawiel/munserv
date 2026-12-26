# Messages by push, and email for account access (v1-notifications)

Plan step: S34, milestone M8 in `specs/requirements/v1.md`, with its Messages and Email tables. GitHub: [v1-notifications](https://github.com/ossewawiel/munserv/milestone/9).

## Goal
A member hears that something happened without opening the app. An administrator finds everything in the portal inbox. Email is left for the few moments in which the app cannot reach a person: before the first login, after a rejection, with a forgotten password, and around a suspension.

## Actors
- **Member** and **ground admin**: get push, turn it off, reset a password, read why they were suspended.
- **Sector administrator**: gets a message for a new issue and a new registration; suspends and reinstates.
- **Chief**: gets a report each month.
- **New administrator**: gets the first password by email.
- **Owner**: makes the Firebase project once.
- **The prover**: writes the tests that prove the exits, after the code has merged.

## What the code does today (read on master `02299ab`, 2026-12-25)
| What | Where | Settled by |
|---|---|---|
| A change of an issue and a new issue leave no message | `IssueService` | B70 (#489), B71 (#490) |
| `memberRegistration` and `monthlyReport` have no caller. The first has the phone number in its text and buttons that do nothing; the second addresses a member | `MessageFactory`, `MessageService.performAction` | B72 (#491), B73 (#492) |
| Every message is made through `MessageService`, so push needs one place | `createMessage`, `createMessagesForRecipients` | B83 (#502) |
| The answer to an approval holds the member's temporary password | `AdminController.approveMember` | B75 (#494) |
| Two routes and the bootstrap answer with `temporaryPassword`, and three places in the portal show it. A new administrator gets no email | `AdminManagementDto`, `BootstrapDto`, `CreateAdminDialog`, `CreatePodAdminDialog`, `CreatePodChiefPage` | B74 (#493), W61 (#505), B76 (#495) |
| `POST /admins` leaves no `admin_welcome` | `PodAdministratorService` | B74 (#493) |
| `dev-seed.py` reads the mail only in a second run. In the run that approves it needs the password from the answer | `ensure_member` | B75 (#494) |
| `suspended` exists as a status and nothing sets it. A token of a suspended member works | `MemberStatus`, `AuthService.refreshToken` | B79 (#498), B80 (#499), B84 (#503) |
| The app reads the message type from a fixed list, so one unknown type breaks the whole list | `message.dart` | B70 (#489) comes first |
| The app has a client for notification settings, with three fields and no route behind it (#282) | `verification_api.dart` | B81 (#500), M48 (#511) |
| The PIN login sends a saved password, which fails for ever after a reset | `quickLoginWithPin` | M48 (#511) |
| No Firebase, no permission for notifications | `pubspec.yaml`, `AndroidManifest.xml` | M46 (#509), M47 (#510) |

`application-local.yml` was not read: the project settings deny it.

## Decisions
| Question | Choice | Why |
|---|---|---|
| Names of the two types | `issue_state_changed`, `issue_reported` | They say what happened, like the others |
| What leaves the pod in a push | At most `issueId` and `state`. The verify types send the id alone, the ground admin types nothing | v1 allows the id and the state only. A type like "role revoked" would tell Google something about a person |
| The text | The phone writes it, from its own language files | Nothing to leak, and the right language |
| Way of sending | Data only, high priority, one day to live | A text in the push would be drawn by Google's code |
| Address of a phone | Firebase installation id (`fid`), not a registration token | Google deprecated the tokens in 2026 |
| Library on the server | `google-auth-library-oauth2-http` with Spring's `RestClient` | One HTTP call. The Admin SDK brings gRPC and Netty |
| When | After the commit, beside the request, at most three tries | A push must never undo or slow down what it reports |
| Opting out | One switch, `push_enabled`, on the member. No switch for each type | v1 asks for an opt-out. A column needs no new rule for erasure |
| No key | Push is off, one line in the log, messages arrive in the app | Tests and other machines need no Google |
| No `google-services.json` | The app builds, by the plugin's own option, and registers nothing | CI and every worktree build without it |
| Where the files go | The key in `~/.config/munserv/` with mode 600; `google-services.json` in the main checkout, ignored by git | Nothing secret in git |
| Messages to a sector | Every `sector_admin` and `sector_chief`, nobody else | The rule of #265 |
| Monthly report | Counts moves to `fixed` in the month, each issue once, in the pod's time zone. The job runs daily and sends what is missing | A server that was down on the first day still sends |
| A mail that fails | Nothing changes and the administrator gets `502` `EMAIL_NOT_SENT`: for an approval, a new administrator, a rejection, a suspension and a reinstatement | One rule. TD165 (#165) made it for approvals |
| Password reset | A link to a page of the portal, for members too. 32 random bytes, only the hash stored, 60 minutes, once | One page, nothing to guess, no app links |
| Same answer | Always `202`; the email goes out after the answer | Neither the text nor the time gives an address away |
| Limit on resets | Three emails an hour for each account, next to the limit per address of B18 (#397) | B18 counts wrong passwords, and a reset never gives a `401` |
| Reset and open sessions | They stay open | Ending them needs a new rule for tokens, and no exit asks for it |
| Suspension | `403` `ACCOUNT_SUSPENDED` in the filter of B53 (#451). The phone keeps everything | A new login does not help, and a suspension can end |
| Reason of a suspension | Asked for, sent by email, not stored | A stored text about a person needs a purpose and a period |
| Ground admin | Ends through `revoke`; an open application is withdrawn; nothing comes back | One way to end the role |
| Order for the passwords | Email first, then the dialogs, then the field goes | The dialogs show a success only when the field is there |

## Questions for the project owner
1. **Should a password reset log out all other phones and browsers?** This plan says no. Somebody who has a stolen session keeps it for up to 90 days.
2. **What if a mail server is down and a member must be suspended now?** This plan refuses the suspension and says why. The other way is to suspend and tell the administrator that no email went out.

## Left out, because no exit asks for it
- A stand-in for a sector without an administrator, and messages to ward and pod roles about issues.
- Push in the portal, a switch for each type, iOS.

## Built in another folder
A new report and a finished repair ask for a verification by themselves, by the mode of the sector: the owner decided so on 2026-12-26. `specs/features/v1-checks/` plans it (B127 to B130 and W117). m03 and m04 go out for those, and for each request of an administrator.

## Mail for a fresh pod
The first pod chief of a new pod gets the password by email only once B76 (#495) is merged. So a pod without a working mail server cannot be set up. M8 makes that visible: creating the pod chief answers `EMAIL_NOT_SENT`, stores nothing, and works on the next try. **A mail server that works is the job of M5** ("account email leaves through the production path"), and on the laptop Mailpit does it.

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B70 Two new message types exist on every platform | #489 | backend | M8-1 |
| B71 A new issue and each change of its state leave a message | #490 | backend | M8-1 |
| B72 A new registration reaches the sector's administrators | #491 | backend | M8-2, M8-5 |
| B73 Each chief gets a monthly report | #492 | backend | M8-6, M8-5 |
| B74 A new administrator gets the temporary password by email | #493 | backend | M8-8, M8-2 |
| B75 The approval of a member no longer shows the password | #494 | backend | M8-8 |
| B76 No answer of the server carries a temporary password | #495 | backend | M8-8 |
| B77 A rejected applicant gets an email | #496 | backend | M8-9 |
| B78 A forgotten password can be reset by email | #497 | backend | M8-11 |
| B79 Tokens of a suspended member stop working at once | #498 | backend | M8-13 |
| B80 An administrator can suspend and reinstate a member | #499 | backend | M8-12 |
| B81 A member can turn push off | #500 | backend | M8-3 |
| B82 The server knows which phones get push | #501 | backend | M8-3, M8-4 |
| B83 The server sends messages for members by push | #502 | backend | M8-3, M8-4 |
| B84 A suspended ground admin loses the role | #503 | backend | M8-13 |
| W60 The portal can ask for a password reset, and suspend or reinstate a member | #504 | web | M8-11, M8-12 |
| W61 The portal no longer shows a temporary password | #505 | web, waits for a canvas | M8-8 |
| W62 A forgotten password can be reset in the portal | #506 | web, waits for a canvas | M8-11 |
| W63 Administrators suspend and reinstate a member on the members page | #507 | web, waits for a canvas | M8-12 |
| M45 A suspended member is logged out and keeps waiting reports | #508 | mobile | M8-13 |
| M46 The app registers the phone for push | #509 | mobile | M8-3, M8-4 |
| M47 The app shows a push in its own language and opens the right page | #510 | mobile | M8-3, M8-4 |
| M48 The app can read the push switch and ask for a password reset | #511 | mobile | M8-3, M8-11 |
| M49 A member turns push on or off in Profile | #512 | mobile, waits for a canvas | M8-3 |
| M50 A member who forgot the password asks for a new one in the app | #513 | mobile, waits for a canvas | M8-11 |
| I26 The laptop can send push once the owner has made a Firebase project | #514 | infra | M8-3 |
| PROOF-M8-1 Prove exit M8-1: a state change and a new issue each leave their message | #515 | backend tests | M8-1 |
| PROOF-M8-2 Prove exit M8-2: every message type reaches its recipient and nobody else | #516 | backend tests | M8-2 |
| PROOF-M8-4 Prove exit M8-4: verification requests and ground admin messages arrive by push | #517 | backend, mobile tests | M8-4 |
| PROOF-M8-5 Prove exit M8-5: administrators find their messages in the portal, and get no email for them | #518 | backend tests | M8-5 |
| PROOF-M8-6 Prove exit M8-6: each chief gets the number of issues fixed in their area | #519 | backend tests | M8-6 |
| PROOF-M8-7 Prove exit M8-7: members and pod chiefs still get their welcome email | #520 | backend tests | M8-7 |
| PROOF-M8-8 Prove exit M8-8: only the email carries a temporary password | #521 | backend, web tests | M8-8 |
| PROOF-M8-9 Prove exit M8-9: a rejected applicant hears about it by email | #522 | backend tests | M8-9 |
| PROOF-M8-10 Prove exit M8-10: only account events send email | #523 | backend tests | M8-10 |
| PROOF-M8-11 Prove exit M8-11: a member and an administrator reset a forgotten password by email | #524 | backend, web, mobile tests | M8-11 |
| PROOF-M8-12 Prove exit M8-12: a sector administrator suspends and reinstates, in their own sector only | #525 | backend, web tests | M8-12 |
| PROOF-M8-13 Prove exit M8-13: a suspended member can do nothing, and is no ground admin any more | #526 | backend tests | M8-13 |

M8-3 has no proof handoff. A person checks it with a phone; the steps stand in `implementation-plan.md`. "waits for a canvas" marks the five stories that change a screen.

## Contract
New: `POST /auth/password-reset`, `POST /auth/password-reset/confirm`, `POST /admin/members/{id}/suspend`, `POST /admin/members/{id}/reinstate`, `GET` and `PATCH /members/me/notification-settings`, `PUT` and `DELETE /members/me/devices/{installationId}`. Changed: every route can answer `403` `ACCOUNT_SUSPENDED`; the refresh can answer `account_suspended`; creating an administrator and rejecting a registration can answer `502`. Gone: the password in the answer of an approval, and `temporaryPassword` in the answers for a new administrator and pod chief. The shapes stand in the handoffs.

## Domain
New: `device-registration.md`, `password-reset.md`. Changed: `message.md` (recipients, channels, push), `member.md` (suspension, the push switch), `personal-data.md` (rules for the new data).

## Design
Five stories change a screen: W61 (#505), W62 (#506), W63 (#507), M49 (#512) and M50 (#513). They follow `design/direction.md` and wait for an approved canvas in `design/canvases/v1-notifications/`. Everything else can be built before that. The notification on the phone is drawn by Android and needs no canvas.

## Firebase, as read on 2026-12-25
From Google's pages on the HTTP v1 API, on installation ids and on service accounts, and from the changelogs of the packages:
- Sending: `POST https://fcm.googleapis.com/v1/projects/<id>/messages:send`. The target is `fid`; `token` is deprecated.
- `firebase_messaging` 17.2.0 with `firebase_core` 5.3.0. `register()` gives the id. An installation that Google has not seen for 270 days is dropped, and sending to it answers `UNREGISTERED`.
- `flutter_local_notifications` stays on 22.3.3. Version 23 needs Android Gradle plugin 9.1.1; the app has 8.11.1, and #334 is blocked.
- A phone needs Google Play services. An emulator needs an image with Google APIs.

**Not tried**: no build with these packages was made while planning. The first step of M46 (#509) is that build, and it ends with `BLOCKED` if the plugin is too old.

## Known limits
- A push can be late or lost, for example in battery saving. The message is in the app.
- A phone whose owner logged out without signal stays registered until it is used again; it shows nothing, because nobody is logged in.
- Notifications are in English until M7 adds the other languages.
- The pod does not keep who suspended a member, or why.
- The portal shows the metadata of a monthly report under its text, as it does for every message.
