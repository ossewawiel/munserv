# v1-security: implementation plan

Plan step: S27. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 1 | B16 (#395), B19 (#398), M10 (#400), in parallel | `backend-implementer`, `mobile-implementer` | merged |
| 2 | B17 (#396), then B18 (#397) | `backend-implementer` | merged |
| 3 | B20 (#399), after #255 and FIX380B | `backend-implementer` | merged |
| 4 | W34 (#401), W35 (#402) | `designer`, then `web-implementer` | the owner's look, an approved canvas, merged |
| 5 | PROOF-M1-1 (#403), PROOF-M1-2 (#404), PROOF-M1-3 (#405), one at a time | `prover` | the North star run on master says `proven` |

Phase 5 waits for no screen: a proof starts when its own `depends_on` issues are closed. It also needs PR #393 on master.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B16 #395 | nothing | |
| B17 #396 | B16 | Both edit `application.yml` |
| B18 #397 | B16, B17 | `application.yml` and `application-test.yml` |
| B19 #398 | nothing | |
| FIX726 #726 | B19 | It mends how `PhotoRewriter` reads a file |
| B20 #399 | B19, FIX726, #255, FIX380B | The EXIF library and the safe way to read with it; the migration number; `isAdmin()` and `PhotoController` |
| M10 #400 | nothing | |
| W34 #401 | B18, a canvas | The `429` body |
| W35 #402 | B20, a canvas | The `check` field |
| PROOF-M1-1 #403 | B19, #254, #257, #379 | Everything the exit's text names |
| PROOF-M1-2 #404 | B16, B18 | The same |
| PROOF-M1-3 #405 | #254, #255, #257, #379 | The same |

## Overlap with the open bug handoffs
| Ours | Theirs | How it is kept apart |
|---|---|---|
| B19, `photos/service` and `photos/config` | #254 and FIX380B, `IssuePhotoService`, `PhotoActor`, `PhotoController` | Different files, same folder: `touches` puts them one after the other, in either order |
| B20, `photos/`, a migration, `openapi.json` | #254, #255 (`V040`), FIX380B | `depends_on` 255 and FIX380B; #254 comes before both |
| B16, B17, `auth/service` | FIX379B, `RegistrationService` | Different files, same folder: `touches` |
| B18, `shared/api/ErrorResponse.kt`, `openapi.json` | #165, and every story that writes `openapi.json` | `touches`. After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |
| M10 | FIX380M, `shared/models` and `issues/domain` | No shared file or folder |
| The proofs, `exits.yaml` | each other | `touches` |
