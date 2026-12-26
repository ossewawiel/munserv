# v1-notifications: implementation plan

Plan step: S34. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 1 | Nothing blocks them: I26 (#514), B70 (#489), B72 (#491), B73 (#492), B75 (#494), B77 (#496), B78 (#497), B81 (#500), B82 (#501), W60 (#504), M48 (#511). After #658: B74 (#493) | main session (I26), `backend-implementer`, `web-implementer`, `mobile-implementer` | merged |
| 2 | M46 (#509) and B83 (#502). After #255, #257, #258, #411 and #667: B71 (#490). After #451: B79 (#498), then B80 (#499) (also after #254) and B84 (#503) (also after #267, #270 and #379). After #413 and #415: M45 (#508) | the implementers | merged |
| 3 | M47 (#510) | `mobile-implementer` | merged, and exit M8-3 checked by a person |
| 4 | W61 (#505), then B76 (#495). W62 (#506), then M50 (#513). W63 (#507), M49 (#512) | `designer`, then the implementers | the owner's look, an approved canvas, merged |
| 5 | The twelve proofs, each as soon as its stories are merged. PROOF-M8-1 (#515), PROOF-M8-2 (#516), PROOF-M8-4 (#517), PROOF-M8-5 (#518), PROOF-M8-6 (#519), PROOF-M8-9 (#522), PROOF-M8-10 (#523) and PROOF-M8-13 (#526) wait for no screen | `prover` | the North star run on master says `proven` |

The proofs need PR #393 on master.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B70 (#489) | nothing | |
| B71 (#490) | B70 (#489), #255, #257, #258, #411, #667 | The types; one function for every state change; the reporter in `create`; a repeated report; the words for a type |
| B72 (#491) | nothing | |
| B73 (#492) | nothing | |
| B74 (#493) | #658 | Until then, inviting a deleted administrator would send a password that never works |
| B75 (#494) | nothing | |
| B76 (#495) | B74 (#493), B75 (#494), W61 (#505) | The email to a new administrator; no password in the approval; dialogs that work without the field |
| B77 (#496) | nothing | |
| B78 (#497) | nothing | |
| B79 (#498) | #451 | The one check of the status |
| B80 (#499) | B79 (#498), #254 | Tokens die with the status; the area check |
| B81 (#500) | nothing | |
| B82 (#501) | nothing | |
| B83 (#502) | B70 (#489), B81 (#500), B82 (#501) | The type of m01; the switch; the phones |
| B84 (#503) | B80 (#499), #267, #270, #379 | The suspension; the one way to end the role, with its verifications and its actor |
| W60 (#504) | nothing | |
| W61 (#505) | B74 (#493) | The email that the dialog talks about |
| W62 (#506) | B78 (#497), W60 (#504) | The routes and the hooks |
| W63 (#507) | B80 (#499), B84 (#503), W60 (#504) | The routes, the end of the ground admin role that the dialog announces, and the hooks |
| M45 (#508) | #413, #415 | A session that ends on a refusal; the queue that must not call it final |
| M46 (#509) | B82 (#501) | The routes |
| M47 (#510) | B83 (#502), M46 (#509) | What arrives; Firebase in the app |
| M48 (#511) | nothing | |
| M49 (#512) | B81 (#500), M46 (#509), M48 (#511) | The route, the permission and the model |
| M50 (#513) | B78 (#497), M48 (#511), W62 (#506) | The route, the call, and the page behind the link |
| I26 (#514) | nothing | |
| PROOF-M8-1 (#515) | B70 (#489), B71 (#490) | Everything the exit names |
| PROOF-M8-2 (#516) | #265, #267, B71 (#490), B72 (#491), B73 (#492), B74 (#493), B128 (#673) | Everything the exit names |
| PROOF-M8-4 (#517) | B83 (#502), M47 (#510), #425, B128 (#673) | Everything the exit names; #425 lets a proof name a mobile test |
| PROOF-M8-5 (#518) | #265, B71 (#490), B72 (#491), B73 (#492), B74 (#493) | Everything the exit names |
| PROOF-M8-6 (#519) | B73 (#492), #255, #258 | Everything the exit names |
| PROOF-M8-7 (#520) | B75 (#494), B76 (#495) | Everything the exit names |
| PROOF-M8-8 (#521) | B74 (#493), B75 (#494), B76 (#495), W61 (#505) | Everything the exit names |
| PROOF-M8-9 (#522) | B77 (#496) | Everything the exit names |
| PROOF-M8-10 (#523) | B74 (#493), B77 (#496), B78 (#497), B80 (#499) | Everything the exit names |
| PROOF-M8-11 (#524) | B78 (#497), W62 (#506), M50 (#513), #425 | Everything the exit names; #425 lets a proof name a mobile test |
| PROOF-M8-12 (#525) | B80 (#499), W63 (#507) | Everything the exit names |
| PROOF-M8-13 (#526) | B79 (#498), B80 (#499), B84 (#503) | Everything the exit names |

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| Migrations in B70, B78, B81 and B82 | M1 to M6, #255 | Each takes the next free number on master when it is built |
| `RegistrationService`, B72, B75, B77 | #379, B45 (#431), B51 (#449), B54 (#452) | `touches`. Each changes another part of the function |
| `IssueService`, B71 | #254, #255, #257, #258, B29 (#411), B30 (#412) | `depends_on` for all but B30, `touches` for B30 |
| `AdminManagementService`, `PodAdministratorService`, B74 | B46 (#432), TD338B (#338) | `touches`. The handoff says what must stay |
| The filter and the refresh, B79 | B53 (#451) | `depends_on`. One filter for both statuses; one of its tests changes |
| `GroundAdminService.revoke`, B84 | #267, #270, #379 | `depends_on` |
| New references to `members`, B78 and B82 | B54 (#452), B56 (#454) | No `depends_on`. `domain/personal-data.md` has the rule now. Whoever merges second adds it to the code, and the test of B54 fails until then |
| Messages that name a member, B72 | B54 (#452) | The message points to the member, so erasure and rejection find it |
| `dev-seed.py`, B75 | B51 (#449) | `touches` |
| `auth_providers.dart`, `dio_provider.dart`, M45, M46, M48 | M20 (#413), M37 (#461), M38 (#462) | `depends_on` for M20 in M45; `touches` for the rest. M37 wipes the phone, M45 must not |
| `MemberActionsCell.tsx`, W63 | W54 (#460) | `touches`, and one artboard for both |
| `profile_page.dart`, M49 | M39 (#463), M40 (#464) | `touches`; all wait for the same look |
| `App.tsx`, W62 | W37 (#474), W38 (#475) | `touches`. After W37 a new page is loaded lazily |
| `IssueService`, B71 | B31 (#470), B33 (#472) | `touches`. They change how lists are read, B71 how an issue is written |
| The states in the app, M47 | #61 (PR #363) | M47 keeps the state as text |
| The Android Gradle plugin, M46 and M47 | #334 | Not changed here. If a package needs a newer one, the story stops and names #334 |
| `processors.md`, I26 | I23 (#465) | Whoever is second fills in the row FCM |
| `openapi.json` | Every story that writes it | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |

## What only the owner can do
Make the Firebase project and put two files in place. I26 (#514) writes the page with each step; until then in short:
1. In a browser: a project at `https://console.firebase.google.com` without Analytics, an Android app with the package name `com.munserv.munserv_mobile`, `google-services.json`, and a new private key under Project settings, Service accounts.
2. In the terminal of the laptop: the key to `~/.config/munserv/firebase-service-account.json` with mode 600, the other file to `mobile/android/app/google-services.json` in the main checkout.

Nothing else waits for it: all stories build and pass their tests without the two files. Exit M8-3 does need them.

## Exit M8-3, by hand
After B71 (#490), B83 (#502), M47 (#510), M49 (#512) and I26 (#514), with the files in place and a phone:
1. Install the app from the TUI and log in as John. Android asks whether the app may show notifications. Allow it.
2. Report an issue on the phone, lock the phone, and change its state in the portal. The notification comes within 60 seconds.
3. Turn push off in Profile and change the state again. Nothing comes within two minutes, and the message is in the app.

## After the merge
- B73 (#492): the first reports go out the next morning at six.
- B75 (#494): run `python3 scripts/dev-seed.py` once on an empty database.
- B83 (#502): the log of the backend says `Push is on` or `Push is off`.
- M48 (#511) closes #282.
- `specs/requirements/v1.md` says that M8 needs "nothing outside the code". It needs the Firebase project.
