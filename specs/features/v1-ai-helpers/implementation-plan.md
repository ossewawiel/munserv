# v1-ai-helpers: implementation plan

Plan steps: S66, S67, S68. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 0 | B117 (#577) and I31 (#594). They wait for nothing | `backend-implementer`; main session with a separate agent | merged |
| 1 | B118 (#578), then B119 (#579) after #448, then I32 (#595). Beside them B120 (#580) and B121 (#581), after the photo stories of M1 and M2 | `backend-implementer`; main session for I32 | merged |
| 2 | B122 (#582), then B124 (#584), then B125 (#585) and B126 (#586). B123 (#583) beside B122, and before B126. B122 and B123 both write `openapi.json`, so one of them merges master and runs `OpenApiContractTest` again | `backend-implementer` | merged |
| 3 | W91 (#587), M51 (#591) | `web-implementer`, `mobile-implementer` | merged |
| 4 | W92 (#588), W93 (#589), W94 (#590), M52 (#592), M53 (#593) | `designer`, then the implementers | the owner's look, an approved canvas, merged |
| 5 | I33 (#596) | main session | **the owner's API key**; a verdict inside the marks |
| 6 | The seven proofs, each as soon as its stories are merged | `prover` | the North star run on master says `proven` |

The proofs need PR #393 on master.

## What waits for the owner's API key
I33 (#596), PROOF-M11-3 (#599), PROOF-M11-5 (#601) and PROOF-M11-7 (#603). Everything else is built and tested against a fake service.

## No factory implementer
I31 (#594), I32 (#595) and I33 (#596) belong to the main session. The agent that collects the photos must never see the instructions of a helper.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B117 (#577) |  | Nothing |
| B118 (#578) | B117 (#577) | The port and the type of the key |
| B119 (#579) | B118 (#578), #448 | The key and the limit; the privacy notice |
| B120 (#580) | #399, #410 | The decoded picture; the single insert of a photo |
| B121 (#581) | B120 (#580), #412 | The mark for reuse; the time of the report |
| B122 (#582) | B119 (#579), B121 (#581), #409, I32 (#595) | The one way to the service; a place for the reasons; reading a photo from the store; the fake service |
| B123 (#583) | B119 (#579), #397, #398, I32 (#595) | The one way to the service; the counter per hour; the format check; the fake service |
| B124 (#584) | B122 (#582), #532, #533 | The table of jobs; the merge and its rules |
| B125 (#585) | B122 (#582), B124 (#584), #454, #456 | The tables; export, erasure and retention |
| B126 (#586) | B122 (#582), B123 (#583), B124 (#584), I31 (#594) | The questions to measure; the photos |
| W91 (#587) | B119 (#579), B124 (#584) | The routes |
| W92 (#588) | W91 (#587) | The hooks |
| W93 (#589) | #402, B122 (#582) | The photo check on the page; the reasons |
| W94 (#590) | W91 (#587), #542 | The hint; the merge button |
| M51 (#591) | B123 (#583), #400 | The route; the photo step of the form |
| M52 (#592) | M51 (#591), #418 | The provider; the form that saves on the phone |
| M53 (#593) | B122 (#582) | The reasons for a ground admin |
| I31 (#594) |  | Nothing |
| I32 (#595) | B119 (#579) | The routes and the settings |
| I33 (#596) | B126 (#586), I31 (#594), I32 (#595) | The command, the photos, and the owner's key |
| PROOF-M11-1 (#597) | B117 (#577), B118 (#578), B119 (#579), W92 (#588) | Everything the exit names |
| PROOF-M11-2 (#598) | B122 (#582), B123 (#583), B124 (#584), W93 (#589), W94 (#590), M52 (#592), #425 | Everything the exit names |
| PROOF-M11-3 (#599) | B121 (#581), B122 (#582), B125 (#585), W93 (#589), M53 (#593), I33 (#596), #425 | Everything the exit names |
| PROOF-M11-4 (#600) | B120 (#580), B121 (#581), W93 (#589) | Everything the exit names |
| PROOF-M11-5 (#601) | B122 (#582), B123 (#583), B124 (#584), I33 (#596) | Everything the exit names |
| PROOF-M11-6 (#602) | B123 (#583), M51 (#591), M52 (#592), #425 | Everything the exit names |
| PROOF-M11-7 (#603) | B124 (#584), W94 (#590), I33 (#596) | Everything the exit names |

## Proofs that a new route breaks
PROOF-M4-2 (#443) lists every operation, and PROOF-M9-2 (#545) every `GET` under `/admin` and `/pod`. The routes of B118 (#578), B119 (#579) and B123 (#583) are new to them. A building story does not edit those tests: when one is on master first, it ends with `BLOCKED` and names it, and the prover adds the route in a branch of its own.

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| Migrations in B118 to B120, B122, B124 | M1 to M10 | The next free number on master when it is built |
| `IssuePhotoService`, `IssuePhotoRepository` | #398, #399, #408 to #412 | `depends_on`, `touches` |
| `PhotoCheckVisibilityTest`, B121 | #399 | It gets more cases. The one for a ground admin without a verification stays |
| `MemberExport`, `RetentionJob`, B125 | #454, #456, #535, B113 (#554) | `depends_on` for the first two, `touches` for the rest |
| `IssueDetailPage.tsx` | #402, #542 | `depends_on` |
| `report_issue_page.dart` | #400, #418 | `depends_on` |
| `services.yaml`, `showcase.py`, `dev-seed.py`, I32 | #440, #543, #571 to #573 | `touches` |
| `openapi.json` | Every story that writes it | After a merge from master, run `OpenApiContractTest` again; do not merge the JSON by hand |

## After the merge
- A reset of the showcase (I40, #571) removes the saved key, and no helper shows until the owner runs `python3 scripts/save-ai-key.py` again. Do it before a demo and before I33 (#596).
- A change to a file in `backend/src/main/resources/ai/`, to a model or to the manifest makes a test fail until somebody runs the verdict again. That is meant to be so.
- Before a pod with real residents saves a key: the privacy notice names Anthropic, and the lawyer has read it.
