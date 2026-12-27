# Checks on site that start (v1-checks)

Issue #666, no plan step yet. The stories stand in the milestone [v1-notifications](https://github.com/ossewawiel/munserv/milestone/9): without them its messages m03 and m04 have no cause.

## Goal
A ground admin hears about a new issue, and about a repair that is said to be done. The owner decided on 2026-12-26 that both ask for a check by themselves, by the mode that the sector already has, and that an administrator can still ask by hand.

## Actors
- **Ground admin**: is asked, and answers on site.
- **Member**: reports, and hears when the issue moves.
- **Sector administrator**, also of a ward and the pod: sees each check on the page of the issue, and sends somebody.
- **Sector chief**: chooses the mode of the sector.

## What the code does today (read on master `f378f8d`, 2026-12-26)
| What | Where | Settled by |
|---|---|---|
| Nothing calls `triggerAutoVerification`, which looks at neither the people nor a pending check | `VerificationService` | B128 (#673) |
| The portal has a dialog, a list and hooks for checks, and no page uses them | `web/src/features/verification/` | W117 (#676) |
| A pending check outlives the state it asks about. With a check for every report, each decision of an administrator would leave a stale one | `IssueService.updateState` | B127 (#672) |
| A ground admin can check their own report. All seed issues belong to John, whom some tests also make a ground admin | `submitVerification` | B127 |
| A request in a sector without a ground admin waits for ever | `requestVerification` | B127 |
| A pending check blocks every new request with `409`, also when the person never answers | `requestVerification` | B127 |
| One "I am busy right now" ends the check for everybody | `submitVerification` | B129 (#674) |
| A sector admin gets `403` from the settings that hold the mode | `SectorSettingsController` | B130 (#675) |
| The answer about the checks gives every member the ground admin's name and note, and never the name of the person asked | `getVerificationHistory` | B130 |
| `nearest_auto` asks everybody, and the portal says that the nearest person is assigned | `VerificationService`, `sectorSettings.modeOptions` | the words in W115 (#635) |

## Decisions
| Question | Choice | Why |
|---|---|---|
| What starts a check | A new report, and each change to `fixed`, on the state route, by override or under a support grant | The owner's words. All ways go through one function since #255 |
| When | After the report or the change is stored, beside the request, in a transaction of its own | A check that fails to start must never lose a report |
| When the start fails | One line in the log; the administrator can ask | A retry needs a table, and the page shows that no check waits |
| `all_notified`, `first_come`, `nearest_auto` | One unassigned check, everybody is asked, the first answer counts | It is good enough for v1. The pod knows no ground admin's place, only the address of the registration. A real "nearest" is new scope |
| `admin_assigns` | Nothing is stored and nobody is asked. The administrator chooses on the page of the issue | An unassigned pending check means that everybody was asked. `issue_reported` (B71, #490) tells the administrator about a new issue, and a fix is their own act |
| No active ground admin | No check. A request by hand answers `409`, and the page says that nobody can be asked | A check that nobody can answer looks like work in progress |
| The reporter is a ground admin | Never asked, for the new issue and for the fix. When there is nobody else, no check | One rule. A second pair of eyes is the point of a check |
| A merged report | Starts nothing, and its pending check expires (B93, #532) | It is no issue any more. The main issue has its own check |
| A pending check exists | By itself: nothing more. By hand: the new request takes its place | The first avoids doubles, the second is the way out when a person does not answer |
| The issue moves on | Its pending check expires, and the messages close (#664) | Nobody drives out for an issue that was decided |
| Who reads what | Administrators of the area read all, a ground admin their own answers, everybody else type, result and times | A name and a note beside every issue is more than a neighbour needs |
| The two web components | Written anew in the same files, and what is not used goes | Their look, texts and lookups are from before Signpost |
| Order with W108 (#628) | W108 first, then W117 in one story | The page is drawn anew once, and W117 adds to it. The canvas of W117 can be drawn meanwhile |

## Questions for the owner
1. **May one "I am busy" or "I am away" end the check for everybody?** Default: no. When everybody was asked, the check stays open for the others and ends when the last one has no time. An answer about the place, such as a wrong pin, ends it at once. A person who was chosen by an administrator ends it with any answer. B129 (#674) builds this default and waits for the word. It replaces the default "as today" in the record of #663.
2. **May one ground admin reject a report alone?** Asked in the record of #663. It weighs more now, because every report gets a check, and `rejected` has no way back. Default: yes, as the server does it.
3. **May a neighbour see who checked an issue?** Asked in the record of #379. Default: no names, no reason and no note (B130, #675).

## Stories
| Story | Issue | Platform | Traces to |
|---|---|---|---|
| B127 Only people who can answer a check are asked, and it ends when the issue moves on | #672 | backend | m03, m04, M8-2 |
| B128 A new report and a finished repair ask for a check by themselves | #673 | backend | m03, m04, M8-4, the journey of the ground admin |
| B129 One ground admin who is busy does not end the check for the others | #674 | backend, waits for question 1 | the journey of the ground admin |
| B130 An administrator reads each check, and whom they can ask next | #675 | backend | the journeys of the administrators |
| W117 An administrator asks for a check on the page of the issue, and reads the answers | #676 | web, [canvas approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-w117), in `design/canvases/v1-checks/` | the journeys of the administrators, d06 |

There is no proof handoff of its own: PROOF-M8-2 (#516) and PROOF-M8-4 (#517) prove the messages, and now wait for B128 (#673). The journeys of the roles belong to the demo gate, which a person walks.

## Contract and domain
`GET /issues/{issueId}/verifications` gains `assignedToName`, `nextRequest` and `404`. `requestVerification` answers `409` when nobody can be asked, and no longer when a check waits. No enum and no table changes. `domain/verification.md` holds the rules; those not built yet carry the id of their story.

## Known limits
- A server that stops in the moment after a report can lose the start of its check. The page then shows no check, and an administrator can ask.
- Nobody gets a message when a check ends without a result. The page of the issue shows it, and the figure "waiting on a verification" goes down.
- A check for everybody stays open when the last person who could answer goes on hold. A new request replaces it.
- A ground admin whose own report was merged into an issue can check that issue.
- Issues from before B128 get no check by themselves.
