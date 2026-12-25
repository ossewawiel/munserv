# v1-reports: implementation plan

Plan step: S38. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 0 | B112 (#553) and W85 (#558). They wait for nothing. Each month without B112 is a month that r03 leaves blank | `backend-implementer`, `web-implementer` | merged |
| 1 | B110 (#551), after B91 (#530) of M9 | `backend-implementer` | merged |
| 2 | B111 (#552), B114 (#555), B115 (#556), B116 (#557), one after the other: they edit the same three files. B113 (#554) after M6 | `backend-implementer` | merged |
| 3 | W86 (#559) | `web-implementer` | merged |
| 4 | W87 (#560), then W88 (#561), then W89 (#562), then W90 (#563) | `designer`, then `web-implementer` | the owner's look, an approved canvas, merged |
| 5 | The five proofs, each as soon as its stories are merged. PROOF-M10-2 (#565) waits for no screen | `prover` | the North star run on master says `proven` |

The proofs need PR #393 on master.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B110 (#551) | #530 | One rule for areas, the counts, the calendar |
| B111 (#552) | B110 (#551), #255 | The route; every state change on record |
| B112 (#553) |  | Nothing. The earlier it runs, the fewer months are blank |
| B113 (#554) | B112 (#553), #452, #454, #455, #456 | The table; erasure, export, its route, and retention |
| B114 (#555) | B110 (#551), B112 (#553) | The route; the table |
| B115 (#556) | B110 (#551), #470 | The route; lists that read one page |
| B116 (#557) | B110 (#551), #430 | The route; archived sectors |
| W85 (#558) |  | Nothing |
| W86 (#559) | B111 (#552), B114 (#555), B115 (#556), B116 (#557), #537 | The answers; the types for an area |
| W87 (#560) | W86 (#559), #473, #474 | The hooks; the budget command; pages that load on their own |
| W88 (#561) | W87 (#560) | The frame of the page, and one file less to merge |
| W89 (#562) | W88 (#561) | The same |
| W90 (#563) | W89 (#562) | Three filled tabs, and the table that leads a ward role to its sectors |
| PROOF-M10-1 (#564) | B110 (#551), B111 (#552), B114 (#555), B115 (#556), B116 (#557), W85 (#558), W87 (#560), W88 (#561), W89 (#562), W90 (#563), #440, #543, #109 | Everything the exit names |
| PROOF-M10-2 (#565) | B110 (#551), B111 (#552), B114 (#555), B115 (#556), B116 (#557), #433 | Everything the exit names |
| PROOF-M10-3 (#566) | B110 (#551), B111 (#552), B113 (#554), B114 (#555), B115 (#556), B116 (#557), W87 (#560), W88 (#561), W89 (#562), #532, #533 | Everything the exit names |
| PROOF-M10-4 (#567) | B112 (#553), B113 (#554), B114 (#555), W87 (#560), #453, #499 | Everything the exit names |
| PROOF-M10-5 (#568) | B110 (#551), B111 (#552), B114 (#555), B115 (#556), B116 (#557), W87 (#560), W88 (#561), W89 (#562), W90 (#563), #492 | Everything the exit names |

## Proofs that a new route breaks
Two proofs of other milestones keep a written list of routes and fail on one that they do not know. A building story may not edit them.
| Proof | What it lists | What to do |
|---|---|---|
| PROOF-M9-2 (#545) | Every `GET` under `/admin` and `/pod` | It now waits for B110 (#551), B115 (#556) and B116 (#557) |
| PROOF-M4-2 (#443) | Every operation | Run it after the same three stories, or let the prover add the routes in a branch of its own. The same holds for each route of M5 to M9 |

When one of them is on master first, the building story ends with `BLOCKED` and names it.

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| The migration in B112 | M1 to M9 | It takes the next free number on master when it is built |
| `PersonalDataRulesTest`, B112 | B54 (#452) | Whoever is second adds the line for the new table |
| The trigger on `members`, B112 | B54 (#452), B77 (#496), B80 (#499) | They change the status as they planned. The trigger writes the record |
| `MemberExport`, `RetentionJob`, B113 | B56 (#454), B58 (#456), B96 (#535) | `depends_on` for the first two, `touches` for the third |
| `IssueCountRepository` | B90 to B92 and B94 (#529 to #531, #533) | `depends_on` for B91, `touches` for the rest. `COUNTED_ISSUE` brings merged reports in or out for all |
| `AdminController`, B110 | B47 (#433), B91 (#530), B92 (#531) | `depends_on` for B91, `touches` for the rest |
| `web/perf/`, W87 | W36 (#473), W70 (#537), I16 (#477) | `depends_on` for W36. The rows that exist stay |
| `App.tsx`, `Sidebar.tsx`, W90 | W37 (#474), W74 (#541) | `touches` |
| `openapi.json` | Every story that writes it | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |

## After the merge
- W85 (#558) closes #109.
- B110 (#551) lets PROOF-M9-5 (#547) start, together with its other stories.
- B112 (#553): note the day on which it reached the showcase. r03 begins there.
