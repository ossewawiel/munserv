# v1-wards-sectors: implementation plan

Plan step: S30. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 1 | B41 (#427), W45 (#434), W46 (#435): nothing blocks them. B40 (#426) after #395 | `backend-implementer`, `web-implementer` | merged |
| 2 | B42 (#428), then B43 (#429), then B44 (#430) | `backend-implementer` | merged |
| 3 | TD338B, then TD338W (#338). B46 (#432). After #254 and #379: B47 (#433), I20 (#440). After #411 too: B45 (#431) | `backend-implementer`, `web-implementer`, main session (I20) | merged |
| 4 | I21 (#441) | main session | merged |
| 5 | W47 (#436), then W48 (#437), then W49 (#438), W50 (#439) | `designer`, then `web-implementer` | the owner's look, an approved canvas, merged |
| 6 | PROOF-M4-1 (#442), PROOF-M4-2 (#443) | `prover` | the North star run on master says `proven` |

PROOF-M4-2 waits for no screen. Both proofs need PR #393 on master.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B40 (#426) | #395 | A backend without the local profile refuses a missing secret; that protects a developer's database |
| B41 (#427) | nothing |  |
| B42 (#428) | B41 (#427) | The rules and the columns |
| B43 (#429) | B42 (#428) | The lock, the lists and the shape |
| B44 (#430) | B43 (#429) | The same service pattern; a sector's ward must be known |
| B45 (#431) | B44 (#430), #257, #379, #411 | The archived mark; both change `IssueService.create`, and #379 the approval |
| B46 (#432) | B44 (#430) | The archived mark |
| B47 (#433) | #254, #379 | The area check |
| TD338B (#338) | B40 (#426), B42 (#428), B44 (#430) | The backfill must run after the demo data is gone; the saves that mark a step |
| TD338W (#338) | TD338B (#338) | The status for a pod admin |
| W45 (#434) | nothing |  |
| W46 (#435) | nothing |  |
| W47 (#436) | W46 (#435) | The drawing rules |
| W48 (#437) | B42 (#428), B43 (#429), B44 (#430), TD338W (#338), W45 (#434), W47 (#436) | The routes, the hooks, the editor, the setup status |
| W49 (#438) | B42 (#428), TD338W (#338), W45 (#434), W47 (#436), W48 (#437) | The same, and the page it links to |
| W50 (#439) | W48 (#437), B45 (#431), B46 (#432) | The page; the rules that the dialog tells about |
| I20 (#440) | B44 (#430), #254, #379 | The routes; the demo sectors matter once the area check is in |
| I21 (#441) | B40 (#426) | A database without demo data |
| PROOF-M4-1 (#442) | B40 (#426), B42 (#428), B44 (#430), TD338B, TD338W (#338), W45 (#434), W48 (#437), W49 (#438) | Everything the exit's text names |
| PROOF-M4-2 (#443) | #254, #379, B43 (#429), B44 (#430), B47 (#433) | The same |

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| Migrations in B40, B41, B43, B44 and TD338B | #255, #399, B26 (#408), B30 (#412) and M3 | Each takes the next free number on master when it is built |
| B45, `IssueService.create` | #257, B29 (#411) | `depends_on` |
| B45, `RegistrationService` and `AdminController` | FIX379B (#379) | `depends_on` |
| B47, `AdminController` | FIX379B (#379); M3 may rewrite the heat query | `depends_on` for #379, `touches` for M3. B47 adds a check before the query and does not change the query |
| B44, the sector of a dashboard count | M9 | B44 changes only what counts as a ward or sector |
| `openapi.json` | Every story that writes it | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |
| W48, W49, `translation.json` and `design/registry/web.md` | W34 (#401), W35 (#402), the new look (S63 to S65) | `touches`; the page of the look comes first (`depends_on`) |
| B40, start commands in the cards | B16 (#395) | `depends_on` |

## After the merge
- Run `python3 scripts/dev-seed.py` once on the laptop after I20 (#440), and on the showcase (`--base-url http://localhost:8090`). It draws the demo boundaries and puts Northcliff in the ward.
- After W49 (#438), a person walks through the setup of a new pod with `scripts/fresh-pod.sh up`.
- M9 and M10 find the area check of the dashboard and the heat report done (B47).
