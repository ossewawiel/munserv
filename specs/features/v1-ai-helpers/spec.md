# AI helpers (v1-ai-helpers)

Plan steps: S66, S67, S68, milestone M11 in `specs/requirements/v1.md`. GitHub: [v1-ai-helpers](https://github.com/ossewawiel/munserv/milestone/13).

## Goal
Three quiet helpers: a photo that needs a look says so, a member gets a proposal for the type and the text, and an administrator hears that a new report may be a duplicate. Each one advises. A person decides.

## Actors
- **Pod chief**: gives the pod its own Claude API key, sets the daily limit, sees the cost.
- **Administrator**: sees the photo check and the duplicate hint.
- **Ground admin**: sees the result and the reasons for an issue they verify.
- **Member**: gets a suggestion in the report form, and never sees a check.
- **The main session**: makes the photo set, the fake service and the measurement.

## What the code does today (read on master `a273b30`, 2026-12-25)
| What | Where | Settled by |
|---|---|---|
| Nothing calls an AI service. Jackson 2 is there already, through `jjwt-jackson` | `backend/build.gradle.kts` | B117 (#577) |
| Spring's scheduler has one thread for all jobs | `AppConfig.kt` | B122 (#582) gets one of its own |
| The page of a verification does not show the photos of the report | `verify_issue_page.dart` | M53 (#593) |
| #399 hides the check from every ground admin; v1 shows it to the one who verifies | `399-B20-…` | B121 (#581) widens it. #399 is built as it stands |
| The infrastructure card is full at 80 lines | `infrastructure/CLAUDE.md` | A new file, `infrastructure/ai.md` |

## Decisions
| Question | Choice | Why |
|---|---|---|
| The way out | `AiAdvisor` (port), `ClaudeAdvisor` (SDK 3.27.0), and `AiCalls` as the only door | One place for the limit, the switch and the cost |
| If the SDK does not live beside Jackson 3 | `RestClient` on `POST /v1/messages`; same tests | Decided in B117 (#577), not later |
| Tries | None inside a call | Each try costs. The jobs try again, the suggestion does not |
| Thinking | Off for Haiku, effort `low` for Sonnet 5.6, which refuses "off" | Short answers, a known highest cost, a quick suggestion |
| The key | AES-256-GCM, the secret from `AI_KEY_SECRET`, no default anywhere | A copy of the database gives nothing |
| A new secret | Set it, restart, the pod chief saves the key again. Until then the key is `unreadable` and the helpers are off | A second secret for a change-over is more code than one paste |
| The limit | Set aside the highest cost under a row lock, call without a lock, settle from the tokens. Whole nano-dollars | Holds for parallel calls and after a crash |
| The switch | None of its own. On means: a working key, and a privacy notice that names the provider in every language. `AI_INVENTED_DATA_ONLY` takes the place of the notice for the demo | A switch can be turned on too early; the notice cannot be forgotten |
| Who gets a content check | Photos by the reporter only | After a fix the photo shows no problem, which is right |
| The first reason counts | A reason by code gives `needs_a_look` at once. `looks_right` needs the content check | The word "looks right" is a promise |
| Reuse | SHA-256, and a 256-bit difference hash with a distance of at most 20. Not for pictures without contrast. Only the later photo is marked. Old photos are not filled in | B120 (#580) measures the distances, and stops when they do not separate |
| Duplicate hint | Up to 3 open issues, same type and sector, within 50 m, nearest first. On the newer issue only | A question costs the same for one issue or a thousand |
| Suggestion | 6 seconds on the server, 8 in the app, 10 per member per hour. `204` for every "nothing". The app asks first whether suggestions are on | A member pays for data, so no picture goes out for nothing |
| The smaller picture for a suggestion | Made in the app, 1,000 px, with the package `image` | A fifth of the data. The package is in the lock file already |
| Erasure and export | The results stay with the photo until it goes. The export lists those of the member's own photos | As #454 does with the photo facts. The app stays silent, the law does not |
| Processor | Anthropic, `api.anthropic.com`, the row in `specs/privacy/processors.md`, status `off` until a pod uses it | B117 (#577) writes it, #468 checks hosts |
| Proof of the numbers | A run by hand writes `results.json`. An ordinary test compares it with the instructions, the model and the manifest | No cost at night, and no old verdict for new instructions |
| Pass marks for the pairs | 8 in 10 of the same fault, at most 1 in 20 of different ones | v1 gives no number. A wrong hint costs trust, a missing one costs a minute |
| Size of the photo set | About 270 photos, and 88 pairs that partly use them; at least 100 honest and 30 unrelated in the part kept back | 150 in two parts would leave about 60 honest ones, where one photo is 1.7 in 100 |

## What it costs
A photo check on Haiku is about 2,000 tokens in and 200 out: $0.0003. $1 a day is some 3,000 checks, less while many wait at once. Sonnet costs about twenty times that.

## Questions for the project owner
1. **When will the Claude API key be there?** Only I33 (#596) and three proofs wait for it. `scripts/save-ai-key.py` (I32 (#595)) asks for it without showing it.

## For the lawyer and the privacy notice
- A suggestion sends the photo before the member has sent the report. They may never send it. The notice must say so.
- The export tells a member that their photo was marked, and why.
- By `domain/consent.md`, a member who has not yet accepted a new version of the notice goes on reporting. Their photos go to the AI provider too.

## Left out, because no exit asks for it
- A result in the list of issues, on the map or as a filter. The domain says that the check helps to choose which report to open first; v1 puts it on the issue page only.
- A check of the photo after a fix. The owner put it after v1.
- A button that hides a hint, a history of the cost, a choice of the model in the portal.
- The funded part: the consent text and the lawyer's reading.

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B117 The backend can ask Claude a question about pictures | #577 | backend | M11-1, M11-2 |
| B118 The pod chief saves, limits and removes the pod's AI key | #578 | backend | M11-1 |
| B119 No call to the AI service passes the pod's daily limit | #579 | backend | M11-1, M11-2 |
| B120 The pod notices a picture that was sent with another report | #580 | backend | M11-4 |
| B121 Each photo reads as looks right or needs a look | #581 | backend | M11-3, M11-4 |
| B122 An AI helper looks at what each new photo shows | #582 | backend | M11-2, M11-3, M11-5 |
| B123 The server suggests an issue type and a description from a photo | #583 | backend | M11-2, M11-6 |
| B124 The server finds an open issue close by that shows the same fault | #584 | backend | M11-7 |
| B125 The export holds what the photo check found about a member's photos | #585 | backend | M11-3 |
| B126 One command measures the AI helpers on the labelled photos | #586 | backend | M11-3, M11-5, M11-7 |
| W91 The portal can read the AI account and the duplicate hint | #587 | web | M11-1, M11-7 |
| W92 The pod chief looks after the AI key in Pod Settings | #588 | web, waits for the look | M11-1 |
| W93 The issue page says whether a photo looks right or needs a look | #589 | web, waits for the look | M11-3, M11-4 |
| W94 The issue page points to a likely duplicate beside the merge button | #590 | web, waits for the look | M11-7 |
| M51 The app can ask for a suggestion without ever waiting for it | #591 | mobile | M11-2, M11-6 |
| M52 The report form offers a type and a description from the photo | #592 | mobile, waits for the look | M11-2, M11-6 |
| M53 A ground admin sees the report's photos and what needs a look | #593 | mobile, waits for the look | M11-3 |
| I31 A labelled set of photos to judge the AI helpers by | #594 | infra | M11-3, M11-5, M11-7 |
| I32 The laptop plays the AI service, and the showcase is ready for a real key | #595 | infra | M11-1, M11-2 |
| I33 The AI helpers pass the labelled photos with the owner's key | #596 | infra | M11-3, M11-5, M11-7 |
| PROOF-M11-1 Prove exit M11-1: the key is safe and each change is on record | #597 | backend, web tests | M11-1 |
| PROOF-M11-2 Prove exit M11-2: without AI a report goes through as before | #598 | backend, web, mobile tests | M11-2 |
| PROOF-M11-3 Prove exit M11-3: the right people see the check, and it is right often enough | #599 | backend, web, mobile tests | M11-3 |
| PROOF-M11-4 Prove exit M11-4: reuse, time and place need no AI | #600 | backend, web tests | M11-4 |
| PROOF-M11-5 Prove exit M11-5: AI only advises, and words in a photo change nothing | #601 | backend tests | M11-5 |
| PROOF-M11-6 Prove exit M11-6: the member decides about the suggestion | #602 | mobile, backend tests | M11-6 |
| PROOF-M11-7 Prove exit M11-7: the same fault gives a hint, another one does not | #603 | backend, web tests | M11-7 |

"waits for the look" marks the five stories that change a screen.

## Contract
New: `GET /pod/ai`, `PUT` and `DELETE /pod/ai/key`, `POST /pod/ai/key/test`, `PUT /pod/ai/limit`, `POST /issues/suggestion`, `GET /ai-helpers`. Changed: `check` on the photos of an issue (more keys, and a short form for a ground admin who verifies), `duplicateHint` on an issue for administrators, two keys in the member's export.

## Domain
Changed: `ai-helper.md`, `photo-check.md`, `photo.md` (it said that a ground admin sees no result), `personal-data.md`, `audit.md`, `language.yaml` (two concepts were missing).

## Design
Five stories change a screen: W92 (#588), W93 (#589), W94 (#590), M52 (#592) and M53 (#593). They wait for the owner's pick of a look, `design/direction.md`, and an approved canvas in `design/canvases/v1-ai-helpers/`.

## Known limits
- 100 honest photos with 2 marked is a pass, and still allows a true rate of up to about 7 in 100. A larger set costs little money and much labelling.
- A cropped or turned picture is not found as reused.
- The limit per member and hour is in memory. It starts again with the server; the daily limit does not.
- Claude cannot tell whether an AI made a picture. No text may promise it.
