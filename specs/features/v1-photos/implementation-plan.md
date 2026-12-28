# v1-photos: implementation plan

Plan step: S28. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 1 | I15 (#407), M20 (#413), M21 (#414), M24 (#417): nothing in this plan blocks them, and M24 waits for the bug fix #719 | main session (I15), `mobile-implementer` | merged |
| 2 | B26 (#408), then B27 (#409), after #398. B29 (#411), after #257. M23 (#416) | `backend-implementer`, `mobile-implementer` | merged |
| 3 | B28 (#410), then B30 (#412), after #399 | `backend-implementer` | merged |
| 4 | M22 (#415) | `mobile-implementer` | merged |
| 5 | M25 (#418), then M26 (#419) | `designer`, then `mobile-implementer` | the owner's look, an approved canvas, merged |
| 6 | The four proofs, one at a time | `prover` | the North star run on master says `proven` |

A proof starts when its own `depends_on` issues are closed. PROOF-M2-2 (#420) and PROOF-M2-5 (#423) wait for no screen. All four need PR #393 on master.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| I15 (#407) | nothing |  |
| B26 (#408) | #398 | Both edit the storage classes |
| B27 (#409) | #398, I15 (#407), B26 (#408) | The store; file names in the database; the rewrite of uploads |
| B28 (#410) | #399, B27 (#409) | The photo facts in the insert; the test container |
| B29 (#411) | #257 | The sector rule in the same function |
| B30 (#412) | #399, B28 (#410) | The photo check; the second upload field |
| M20 (#413) | nothing |  |
| M21 (#414) | nothing |  |
| M22 (#415) | B28 (#410), B29 (#411), M20 (#413), M21 (#414) | The ids on the server; a session that renews; the queue store |
| M23 (#416) | M20 (#413), M21 (#414) | An app that opens without signal; the per-member folder |
| M24 (#417) | the bug fix #719 | It edits `issue_card.dart` too |
| M25 (#418) | #400, M22 (#415), M23 (#416) | The camera step on the same page; the queue; the time of the last sync |
| M26 (#419) | #257, M25 (#418) | The refusal; the waiting list on My Reports |
| PROOF-M2-2 (#420) | B28 (#410), B29 (#411), M21 (#414), M22 (#415) | Everything the exit's text names |
| PROOF-M2-3 (#421) | M20 (#413), M23 (#416), M25 (#418) | The same |
| PROOF-M2-4 (#422) | #257, M26 (#419) | The same |
| PROOF-M2-5 (#423) | #105, #398, B26 (#408), B27 (#409) | The same |

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| B26 (#408), B27 (#409), B28 (#410), `photos/` | #254, #398, #399 and FIX380B | `depends_on` for #398 and #399, `touches` for the rest |
| Migrations in B26 (#408) and B30 (#412) | #255, #399 | Each takes the next free number on master when it is built |
| B27 (#409) deletes `LocalPhotoStorageService.kt` | The EXIF fault of PROOF-M1-1 (#403) may point there | The prover plants that fault in `PhotoRewriter.kt`, which stays |
| `openapi.json` | Every story that writes it | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |
| M25 (#418), `report_issue_page.dart` | #400 | `depends_on` |
| `mobile/pubspec.yaml` in M21 (#414), M22 (#415), M24 (#417) | each other | `touches` |
| M22 (#415), M23 (#416), `mobile/lib/app.dart` | each other | `touches` |

## After the merge
B27 (#409) needs the photo store on every machine that runs the backend. Run `docker compose up -d` in `infrastructure/docker` once, on the laptop too.
