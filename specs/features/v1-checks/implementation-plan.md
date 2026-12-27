# v1-checks: implementation plan

Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 0 | #257, #255, #258, #256, #270, then the backend half of #664 (`FIX664B`), one after the other: they edit the same two services. #411 beside them | `backend-implementer` | merged |
| 1 | B127 (#672), then B128 (#673) | `backend-implementer` | merged. From here on checks start by themselves |
| 2 | B130 (#675). B129 (#674) after the owner's word on question 1 | `backend-implementer` | merged |
| 2, canvas | W117, on the page of W108 (#628) | `designer`, then `design-reviewer` | `APPROVE` |
| 3 | W117 (#676), after W108 (#628) | `web-implementer` | merged |

B128 also waits for #663 on the phone. Until that is merged no answer leaves the phone, and every report would leave a check that nobody can end.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| B127 (#672) | `FIX664B`, and through it #270, #256, #258 and #255 | One function that expires checks and closes their messages; one function for every change of state |
| B128 (#673) | B127 (#672), #411, #663 | Who can be asked; the event; a repeated report that makes no new row; a phone that can answer |
| B129 (#674) | B127 (#672) | Who can be asked, and who is left |
| B130 (#675) | B127 (#672) | Who can be asked |
| W117 (#676) | B130 (#675), W108 (#628) | The answer; the page it adds to |
| PROOF-M8-2 (#516), PROOF-M8-4 (#517) | B128 (#673), new | The act that causes m03 and m04 in real use |

B128, B129 and B130 all edit `VerificationService`, so `touches` lets them run one at a time. The order among them is free.

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| `IssueService`, B127 and B128 | B71 (#490), B93 (#532) | `touches`. B71 sends its messages at the two places where our events go out, and neither needs the other |
| The expiry, B127 | B93 (#532) | The handoff of B93 says what to use when B127 is there. B128 refuses a merged report when B93 is there |
| A pending check of a person, B127 | B84 (#503), B54 (#452) | None. They end the checks assigned to one person through `expireAssignedTo` of #270 |
| Names, B130 | B54 (#452) | A deleted member has no name. Whoever is second keeps one rule |
| Push for m03 and m04 | B83 (#502) | None. It sends every stored message |
| The page of the issue, W117 | W108 (#628), W35 (#402), W75 (#542), W93 (#589), W94 (#590) | `depends_on` for W108, `touches` for the rest. Each adds its own part, and the canvas leaves their places free. `useIssuePhotos` is made by W35 or W117, whoever is first |
| The words for the modes | W115 (#635) | Its handoff now says what each mode does in v1 |
| The check on the phone | #663, #664 mobile, M65 (#648), M67 (#650), M53 (#593) | None. The app reads the same list and sends the same answers |
| The dashboard, d06 | B92 (#531), I30 (#543) | None. It counts pending checks, and now nearly every new issue has one |

## Proofs that keep passing
B127 refuses a request that nobody can answer, and an answer by the reporter. PROOF-M1-3 (#405) asks for checks too, so its handoff now says to use an active ground admin who did not report the issue. Without that, B127 would break a proof it may not touch.
