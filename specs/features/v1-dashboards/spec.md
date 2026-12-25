# Dashboards for each area, and merging duplicates (v1-dashboards)

Plan step: S37, milestone M9 in `specs/requirements/v1.md`, with its Dashboards table (d01 to d12). GitHub: [v1-dashboards](https://github.com/ossewawiel/munserv/milestone/10).

## Goal
An administrator opens the portal and sees in ten seconds how their own area stands and what waits for them. Two reports of one pothole become one issue, whose heat shows how many people it bothers, and nobody who reported it is forgotten.

## Actors
- **Pod, ward and sector administrators and chiefs**: each sees the dashboard of their own area, and those above can open the ones below.
- **Sector administrator**: merges a duplicate.
- **Member**: follows the main issue after a merge.
- **The prover**: writes the tests that prove the exits, after the code has merged.

## What the code does today (read on master `a1e1895`, 2026-12-25)
| What | Where | Settled by |
|---|---|---|
| The dashboard route knows only a sector, and loads all its issues with their history | `DashboardService` | B91 (#530) |
| Pod admins and ward roles see an empty page (#136) | `DashboardPage.tsx`, which shows sector figures only to an account with a `sectorId`, and pod figures only to a pod chief | B91 (#530), W72 (#539) |
| "Resolved this month" counts issues that are `fixed` or `rejected` today and were touched this month | `PodDashboardRepository` | B90 (#529) |
| `byState` and `byType` count finished issues too | `DashboardService` | B91 (#530) |
| The pages for a ward and a sector ask routes that only a pod chief may call | `WardDashboardPage.tsx`, `SectorDashboardPage.tsx` | W74 (#541) |
| Nothing raises `reportCount`; three functions for it have no caller | `IssueService` | B93 (#532) |
| Seed issues have more heat than the formula gives (75 with a count of 3) | `V008` | A merge adds, and does not recalculate |

## Decisions
| Question | Choice | Why |
|---|---|---|
| One route or six | `GET /admin/dashboard` for all. Without a parameter it answers for the caller's own area | The rule who may see what stands in one place |
| Fixed this month | Moves to `fixed` in the calendar month, in the pod's time zone, each issue once. The definition is in `domain/issue-state.md` | The monthly report (B73, #492) counts so already, and M10 will |
| Where the counting lives | `IssueCountRepository`, with the type `Area`, one text for "an issue that counts" and one for "in this area" | M10 needs the same questions for a month. `countMoves(area, state, period)` is r01 |
| Reported this week | The last 7 days, as today | A calendar week would be empty on a Monday |
| Child areas of a pod | Its active wards, and the active sectors without a ward | Without the second kind, their issues would be in the total and in no row |
| Action message | Unread, with an action type that is not `view` | With the narrower reading, no pod or ward role could ever have one |
| d11, the map | The map route of M3 with `open=true`, asked apart from the figures | The page must not wait for a map |
| What a merged report becomes | A row that points to its main issue. No new state, no history row, its state stays frozen | `rejected` would count in r01, and a new state would reach every client and the transition table |
| Where it counts | Nowhere: no list, map, dashboard or report, and not as "opened" in M10 | One problem is one issue |
| Which one stays | The administrator chooses. Both must be open and in the same sector; the type may differ | The older one is not always the better one |
| Count and heat | Up by the members that the main issue did not have yet, 5 heat for each, at most 100 | "How many members" is what `reportCount` means. The same member twice is one member |
| What the member sees | The main issue in place of their report, in their list and behind the old id | The app needs no change, and an old message still opens something |
| Photos | Stay with their report, and show on the main issue after its own. The photo check compares with the report they came with | A photo of a merged report is evidence too, and erasure must know whose it is |
| Messages | Each change of the main issue goes to every member who reported it, once. The merge itself sends none | The exit asks for the first. For the second there is no type in v1's table |
| Pending verifications of the merged report | Expire | A ground admin should not walk to a report that is gone |
| Merging a main issue that has merged reports | Allowed; they move along | Otherwise a chain of three reports could not be cleaned up |
| Undo | None. The row keeps its state, count, heat and photos, so an undo needs no new data | No exit asks for it |
| Personal data | Erasure also cleans the main issue's texts of the member's name. Export names the main issue. Retention deletes a merged report with its main issue | Its own state stays open for ever, so its own date would never come |

## Questions for the project owner
1. **Should an administrator be able to undo a merge?** This plan says no, and the dialog says so before the click. A wrong merge can then only be repaired in the database.
2. **May the pod chief's five numbers about people and areas go** (members, administrators, ground admins, wards, sectors)? No panel d01 to d12 holds them. This plan keeps them below the panels, for the pod chief only.

## Left out, because no exit asks for it
- A hint about likely duplicates: M11.
- A message to the member that their report was merged.
- Merging across sectors, and merging finished issues.
- Months, trends and tables: M10.
- A mobile story. The app reads the main issue through the routes it uses today: the list, the detail, the photos and the push all carry ids that work.

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B90 Every dashboard counts fixed issues in the same way | #529 | backend | M9-1 |
| B91 Every administrator gets a dashboard for their own area | #530 | backend | M9-1, M9-2 |
| B92 The dashboard answer holds the lists and counts of each level | #531 | backend | M9-1 |
| B93 A sector admin can merge a duplicate report into the main issue | #532 | backend | M9-4, M9-5 |
| B94 A merged report counts nowhere and leads to its main issue | #533 | backend | M9-4, M9-5 |
| B95 Members of a merged report hear about the main issue | #534 | backend | M9-5 |
| B96 Erasure, export and retention follow a merge | #535 | backend | M9-5 |
| B97 The map route can answer with open issues only | #536 | backend | M9-1 |
| W70 The portal can load the dashboard of any area | #537 | web | M9-1 |
| W71 The portal can merge a report and find a main issue nearby | #538 | web | M9-4 |
| W72 Every administrator lands on a dashboard of their own area | #539 | web, waits for the look | M9-1 |
| W73 Ward and sector dashboards show what needs attention | #540 | web, waits for the look | M9-1 |
| W74 Pod and ward administrators open the dashboard of an area below theirs | #541 | web, waits for the look | M9-1, M9-2 |
| W75 A sector admin merges a duplicate on the issue page | #542 | web, waits for the look | M9-4 |
| I30 The demo pod fills every dashboard panel | #543 | infra | M9-1 |
| PROOF-M9-1 Prove exit M9-1: each role lands on a full dashboard of its own area | #544 | backend, web tests | M9-1 |
| PROOF-M9-2 Prove exit M9-2: a ward admin sees only their ward | #545 | backend tests | M9-2 |
| PROOF-M9-4 Prove exit M9-4: a merge raises count and heat and reorders the hottest list | #546 | backend, web tests | M9-4 |
| PROOF-M9-5 Prove exit M9-5: the merged report's member gets push, and no rejection is counted | #547 | backend tests | M9-5 |

"waits for the look" marks the four stories that change a screen.

## Exit M9-3, average days to fix
Its row in `exits.yaml` (PR #393) has tests, so there is no proof handoff here. Before PR #393 merges, the row needs a change: both backend tests it names cannot survive work that is planned.
- `DashboardServiceTest` builds the service from the parts that B91 (#530) replaces.
- The test in `AdminControllerTest` asks as the sector admin of Northcliff for the sector Fairlands. B47 (#433) answers that with `403`.

One new test in a file of its own does for both: ask `GET /admin/dashboard?sectorId=…0002` as a pod admin, and find a number at `stats.avgResolutionDays`. The fault in `DashboardService.kt` stays good, because B91 (#530) keeps that text. The test and fault of the portal stay as they are.

## Contract
New: `POST /issues/{id}/merge`. Changed: `GET /admin/dashboard` (parameters optional, `wardId`, `area` in place of `sectorId` and `sectorName`, the panels), `GET /issues/map` (`open`), `GET /issues/{id}` (a merged id answers with the main issue; `mergedReports` for administrators), the `409` on state change, override and verification request of a merged report. The shapes stand in the handoffs.

## Domain
New: `dashboard.md` (area, panel, how each figure counts). Changed: `issue.md` (merge, main issue, merged report), `issue-state.md` (fixed in a month), `heat.md`, `message.md` (action message, recipients), `photo.md`, `verification.md`, `personal-data.md`.

## Design
Four stories change a screen: W72 (#539), W73 (#540), W74 (#541) and W75 (#542). They wait for the owner's pick of a look, `design/direction.md`, and an approved canvas in `design/canvases/v1-dashboards/`. Everything else can be built before that.

## For the planner of M10
- r01: `countMoves(area, state, period)` counts moves to any state, and `PodCalendar.month` gives the period. "Opened" counts `created_at` with the same condition, so a merged report is not opened.
- r02, r06 and r07 need the state history; use `COUNTED_ISSUE` and `Area.condition()`, so that merged reports stay out.
- r08 is `openAndFixedByChildArea` with another period.
- PROOF-M9-5 waits for r01. Add the number of that story to its `depends_on`.

## Known limits
- An issue that was fixed, reopened and then merged leaves the count of the earlier month. A monthly report that went out before the merge keeps its number.
- A photo that the app sends later to a merged report shows on the main issue, but the thumbnail in a list stays the main issue's own.
- A main issue with several merged reports can show more than five photos.
