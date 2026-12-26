# v1-privacy: implementation plan

Plan step: S32. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 1 | B50 (#448), B53 (#451), W52 (#457), I23 (#465): nothing blocks them. I24 (#466) after I23 (#465) | `backend-implementer`, `web-implementer`, main session (I23, I24) | merged |
| 2 | B51 (#449), then B52 (#450). PROOF-M6-2 (#468), PROOF-M6-3 (#469) | `backend-implementer`, `prover` | merged |
| 3 | After #255, #270 and #399: B54 (#452), then B55 (#453) (also after #379). After #409 and #412: B56 (#454), then B57 (#455). B58 (#456) | `backend-implementer` | merged |
| 4 | After M2's app stories: M37 (#461), then M38 (#462) | `mobile-implementer` | merged |
| 5 | W53 (#458), then B59 (#459). W54 (#460), M39 (#463), M40 (#464) | `designer`, then the implementers | the owner's look, an approved canvas, merged |
| 6 | PROOF-M6-1 (#467) | `prover` | the North star run on master says `proven` |

The proofs need PR #393 on master. PROOF-M6-2 (#468) and PROOF-M6-3 (#469) wait for no screen.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B50 (#448) | nothing |  |
| B51 (#449) | B50 (#448) | The version to compare with |
| B52 (#450) | B51 (#449) | The table of consents |
| B53 (#451) | nothing | The tests set the status themselves |
| B54 (#452) | B51 (#449), #255, #270, #399 | The consents; the actor of a state change; the release of verifications; the photo facts |
| B55 (#453) | B53 (#451), B54 (#452), #379 | The refusal of the tokens; the erasure; the area check |
| B56 (#454) | B51 (#449), #255, #399, #409, #412 | Everything that the file must hold, and `read` of the photo store |
| B57 (#455) | B55 (#453), B56 (#454) | The audit actor and the area check; the file |
| B58 (#456) | #255, #409 | The day an issue was finished; a `delete` that says whether it worked |
| B59 (#459) | B51 (#449), W53 (#458) | Required only once the portal sends it |
| W52 (#457) | nothing | It is built against the contract in the handoff |
| W53 (#458) | B51 (#449), W52 (#457) | The routes and the hooks |
| W54 (#460) | B55 (#453), B57 (#455), W52 (#457) | The same |
| M37 (#461) | #413, #414, #415, #416, #417 | What there is to wipe |
| M38 (#462) | M37 (#461) | An erasure ends in the wipe |
| M39 (#463) | B52 (#450), M38 (#462) | The routes and the calls |
| M40 (#464) | B55 (#453), B57 (#455), M38 (#462) | The same |
| I23 (#465) | nothing |  |
| I24 (#466) | I23 (#465) | It points to the list |
| PROOF-M6-1 (#467) | B51 (#449), B53 (#451) to B57 (#455), B59 (#459), W53 (#458), W54 (#460), M37 (#461), M40 (#464), #425 | Everything the exit's text names; #425 lets a proof name a mobile test |
| PROOF-M6-2 (#468) | I23 (#465) | The list |
| PROOF-M6-3 (#469) | B50 (#448) | The text |

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| Migrations in B51, B55 and B57 | #255, #399, #408, #412, M3 and M4 | Each takes the next free number on master when it is built |
| `RegistrationService`, B51, B54, B59 | #379, B45 (#431) | `depends_on` for #379 through B54, `touches` for B45. Each changes another method or another check |
| `AuthController`, B51, B53, B59 | B18 (#397) | `touches` |
| `AdminController.listMembers`, B55 | M3 moves the list into SQL | `touches`. The condition goes where the query is |
| `VerificationService`, B54 | #255, #256, #258, #270, #267 | `depends_on` for #255 and #270; `touches` for the rest |
| Messages about members, B54 | #265, M8 | The new rule in `domain/message.md`; a test looks for every kind |
| `openapi.json` | Every story that writes it | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |
| `auth_providers.dart`, `report_queue/`, M37 | M20 to M23 (#413 to #416) | `depends_on` |
| `profile_page.dart`, M39 and M40 | M7, and the new look | `touches`; the page of the look comes first (`depends_on`) |
| `domain/queued-report.md`, `domain/photo.md` | M2's stories | `touches` |

## After the merge
- B50: the placeholder must be replaced before a pilot. S48 brings the text, with a new version.
- B51 and B59: run `python3 scripts/dev-seed.py` once on the laptop and on the showcase.
- B58: the job starts on the first night. Before it reaches a pod with real data, the responsible party confirms the periods.
- I24: the information officer needs an account on the eServices portal before the first pilot (S48).
- M11, M8 and M5 update their rows in `specs/privacy/processors.md` when they choose a service.
