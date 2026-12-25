# v1-dashboards: implementation plan

Plan step: S37. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 1 | After B73 (#492): B90 (#529). After B33 (#472): B97 (#536). After #254, #255, #258 and #411: B93 (#532) | `backend-implementer` | merged |
| 2 | B91 (#530), also after B47 (#433) and the change to row M9-3; then B92 (#531), also after B44 (#430). B94 (#533), also after #399, #470 and #472. B95 (#534), also after #490 | `backend-implementer` | merged |
| 3 | W70 (#537), W71 (#538), I30 (#543). B96 (#535), also after #453, #455 and #456 | `web-implementer`, main session (I30), `backend-implementer` | merged |
| 4 | W72 (#539), then W73 (#540), then W74 (#541). W75 (#542) | `designer`, then `web-implementer` | the owner's look, an approved canvas, merged |
| 5 | The four proofs, each as soon as its stories are merged. PROOF-M9-2 (#545) waits for no screen. PROOF-M9-5 (#547) waits for r01 of M10 | `prover` | the North star run on master says `proven` |

The proofs need PR #393 on master.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B90 (#529) | #492 | The count that it moves, and the type `Area` |
| B91 (#530) | B90 (#529), #433 | The counting class; the check on the route |
| B92 (#531) | B91 (#530), #430 | The answer it extends; what archived means |
| B93 (#532) | #254, #255, #258, #411 | The area check; one function for every state change; the override; the repeated report |
| B94 (#533) | B90 (#529), B93 (#532), #399, #470, #472 | The columns of a merge; the one condition; the photo check; the list and map queries in SQL |
| B95 (#534) | B93 (#532), #490 | The members of merged reports; the message |
| B96 (#535) | B93 (#532), B94 (#533), #453, #455, #456 | The merge and what shows where; erasure, export and retention |
| B97 (#536) | #472 | The route |
| W70 (#537) | B91 (#530), B92 (#531) | The answers |
| W71 (#538) | B93 (#532), B94 (#533), B97 (#536), #478 | The merge, the merged reports, open issues on the map; the call for a piece of map |
| W72 (#539) | W70 (#537) | The hook |
| W73 (#540) | B97 (#536), W72 (#539), #478 | Open issues on the map; the page; the map that loads a piece |
| W74 (#541) | W73 (#540) | The panels |
| W75 (#542) | I30 (#543), W71 (#538) | The duplicate in the demo data, for the checks by hand; the hooks |
| I30 (#543) | #440, B92 (#531), B94 (#533) | The demo ward; the figures; a merge that a third run leaves alone |
| PROOF-M9-1 (#544) | B90 (#529), B91 (#530), B92 (#531), B97 (#536), W72 (#539), W73 (#540), I30 (#543), #136 | Everything the exit names |
| PROOF-M9-2 (#545) | B91 (#530), B92 (#531), B97 (#536), #433, B110 (#551), B115 (#556), B116 (#557) | Everything the exit names. The last three are M10's report routes: the test lists every route that gives figures of an area, and fails on a new one |
| PROOF-M9-4 (#546) | B92 (#531), B93 (#532), B94 (#533), W75 (#542) | Everything the exit names |
| PROOF-M9-5 (#547) | B93 (#532), B95 (#534), #490, #502, B110 (#551) | Everything the exit names. B110 is r01 |

## Before B91 starts
Row M9-3 of `exits.yaml` must name other backend tests; `spec.md`, Exit M9-3, says which and why. The easiest time is now, inside PR #393. B91 (#530) stops with `BLOCKED` when the row still names a test that it must change.

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| The migration in B93 | M1 to M8, #255 | It takes the next free number on master when it is built |
| `IssueService`, B93, B94 and B95 | #254, #255, #257, #258, B29 (#411), B30 (#412), B71 (#490) | `depends_on` for those whose code it changes, `touches` for the rest |
| `VerificationService`, B93 | #258, #270, #379 | `depends_on` for #258. #270 adds a second way to expire; whoever is second keeps one function for "all of an issue" and one for "all of a person" |
| `IssueListRepository`, B94 | B31 (#470), B33 (#472) | `depends_on` |
| `IssuePhotoService`, B94 | B20 (#399), B26 (#408) and the rest of M2 | `depends_on` for B20, `touches` for the rest |
| `mergedReports` for administrators, B94 | #380 (who sees the reporter) | Both use `isAdmin()` in the same mapping. Whoever is second adds a line |
| The privacy pack, B96 | B54 to B58 (#452 to #456) | `depends_on` |
| `AdminController`, B91 | B32 (#471), B47 (#433), B55 (#453), B80 (#499) | `depends_on` for B47, `touches` for the rest. Each changes another route |
| Members that wait, B92 | B32 (#471) | The handoff says what to use when B32 is there, and what when it is not |
| `App.tsx`, W74 | W37 (#474), W38 (#475), W62 (#506) | `touches` |
| `web/perf/stub-answers.ts`, W70 | W36 (#473) | Whoever is second gives the stub the new shape. A stub with the old one breaks the budget run |
| `MembersPage.tsx`, W73 | W54 (#460), W63 (#507) | `touches` |
| `dev-seed.py`, I30 | I20 (#440), B51 (#449), B75 (#494) | `depends_on` for I20, `touches` for the rest |
| The issue states in the app | #61 (PR #363) | None. A merge adds no state |
| The duplicate hint | M11 | It goes beside the button of W75, which is a component of its own |
| `openapi.json` | Every story that writes it | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |

## After the merge
- W72 (#539) closes #136.
- After W74 (#541) nobody calls `GET /pod/dashboard/wards/{wardId}` and `GET /pod/dashboard/sectors/{sectorId}`. Open a tech-debt issue to remove them; it is no part of an exit.
- I30 (#543): run `python3 scripts/dev-seed.py` once on the laptop and on the showcase.
- PROOF-M9-5 (#547) stays in triage until M10 has built r01.
