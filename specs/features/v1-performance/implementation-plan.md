# v1-performance: implementation plan

Plan step: S29. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 1 | W36 (#473), W37 (#474), I17 (#476): nothing blocks them | `web-implementer`, main session (I17) | merged |
| 2 | W38 (#475) | `web-implementer` | merged, and `pnpm budgets` passes on master |
| 3 | I16 (#477), the only workflow edit | main session | the owner's release, merged |
| 4 | B31 (#470) after #408, then B32 (#471) after #379, and B33 (#472) | `backend-implementer` | merged |
| 5 | W39 (#478), M27 (#479) | `web-implementer`, `mobile-implementer` | merged |
| 6 | PROOF-M3-1 (#481), PROOF-M3-2 (#482) | `prover` | the North star run on master says `proven` |
| any | M28 (#480) | `mobile-implementer` | `design/direction.md` |

Phases 1 to 3 and phases 4 and 5 do not touch each other, so they can run side by side. Both proofs need PR #393 on master.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| W36 (#473) | nothing |  |
| W37 (#474) | nothing |  |
| W38 (#475) | W36 (#473), W37 (#474) | The command that measures it; pages that load on their own |
| I17 (#476) | nothing |  |
| I16 (#477) | W36 (#473), W37 (#474), W38 (#475), I17 (#476) | Before those, the job is red on every PR |
| B31 (#470) | #408 | File names in `issue_photos`, and `PhotoLinks` |
| B32 (#471) | #379, B31 (#470) | The area check in the same functions; the page helpers |
| B33 (#472) | B31 (#470) | The list query |
| W39 (#478) | B33 (#472) | The route |
| M27 (#479) | B33 (#472) | The route |
| M28 (#480) | the owner's design pick | The typeface |
| PROOF-M3-1 (#481) | W36 (#473), W37 (#474), W38 (#475), I17 (#476), I16 (#477) | Everything the exit's text names |
| PROOF-M3-2 (#482) | B31 (#470), B32 (#471) | The same |

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| B31 (#470), `IssueController` and `IssueService` | #254, #257, #380, B29 (#411), B45 (#431) | `touches`. Ours changes the two list functions, theirs the others |
| B31 (#470), `photos/service` | B26 (#408), B27 (#409), B28 (#410) | `depends_on` for #408, `touches` for the rest |
| B31 (#470), the heat report | B47 (#433) | `touches`. B47 adds a check in the controller; ours changes the service |
| B32 (#471), `AdminController` | #379, B45 (#431), B47 (#433) | `depends_on` for #379, `touches` for the rest |
| B32 (#471), `admin/repository` | #149, the administrators list | Other classes; `touches` |
| B33 (#472), the migration | #255, #399, #408, #412 and the stories of M4 | Each takes the next free number on master when it is built |
| `openapi.json` in B33 (#472) | Every story that writes it | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |
| W38 (#475), the login page | W34 (#401) | `touches`; W34 waits for the design pick |
| W37 (#474), `App.tsx` | TD338W (#338), W48 (#437) and every story with a new page | `touches`. A new page is lazy from then on |
| M27 (#479), `issue_providers.dart` and the map page | #380, M20 (#413), M23 (#416), M24 (#417), M25 (#418) | `touches` |
| I17 (#476), M28 (#480), `mobile/pubspec.yaml` and `mobile/assets` | M21 (#414), M22 (#415), M24 (#417) | `touches` |
| All workflow edits | every other milestone | Only I16 (#477) holds them |

## After the merge
- I16 (#477) prints the first table from CI. Compare it with the trial in `spec.md`. The runner is slower than the machine that made those numbers.
- A new page needs `lazy` in `App.tsx`. The budget job catches it when somebody forgets.
