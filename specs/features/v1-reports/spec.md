# Reports for pod, ward and sector (v1-reports)

Plan step: S38, milestone M10 in `specs/requirements/v1.md`, with its Reports table (r01 to r08). GitHub: [v1-reports](https://github.com/ossewawiel/munserv/milestone/11).

## Goal
An administrator opens Reports and sees for the last twelve months whether the area keeps up: what came in, what was fixed, what stayed open, and how long people waited.

## Actors
- **Pod, ward and sector administrators and chiefs**: each sees the report of their own area, and those above can open the ones below.
- **Member**: the pod now remembers from when to when they had each status. Their rights hold for that too.
- **The prover**: writes the tests that prove the exits, after the code has merged.

## What the code does today (read on master `a1e1895`, 2026-12-25)
| What | Where | Settled by |
|---|---|---|
| The report pages of all three scopes show "No report data yet"; no route answers them | `ReportsPage.tsx` | B110 (#551) to B116 (#557), W87 (#560) to W89 (#562) |
| Ward and sector roles cannot open a report and find only the Heat Report in the menu | `App.tsx`, `Sidebar.tsx` | W90 (#563) |
| Nothing records when a member's status changed | `members.status` | B112 (#553) |
| No baseline shows the report of a sector (#109). #342 already put two sectors in the menu of the stories | `ReportsPage.stories.tsx` | W85 (#558) |

## Decisions
| Question | Choice | Why |
|---|---|---|
| Period | The running month and the eleven before it, in the pod's time zone. No date picker | v1 says "per month". A year shows a season; a choice of dates is a wish for later |
| Routes | Three, one for each tab: `/admin/reports/summary`, `/issues`, `/performance` | A tab asks only for itself |
| Who may see what | The rule of the dashboard, in one function (`AreaChoice`) for both | Two rules would drift apart |
| r01 on `countMoves` | One query for many months and states; `countMoves` becomes a call of it | The dashboard, the monthly message and r01 can never disagree |
| r02 for a past month | Read back from the state history. Before its first row an issue is `reported` | No nightly job and no table with figures that can be wrong |
| r03 | A new table of spans: status, from, to. A database trigger writes it | Four places write the status today and two more are planned. A trigger forgets none |
| When the record starts | At its migration. The pod keeps the moment. A month that ended before it has no key `members` in the answer | Blank, not 0. B112 (#553) waits for nothing, so it can start now |
| Erasure of the record | The rows lose the link to the person and stay | Past months keep their numbers |
| Export and retention of the record | The member's own rows; 13 months after a status ended, as a setting of the job that is off until the owner turns it on | The report looks back 12 months |
| r04 | All issues of the area, oldest first, twenty on a page, with a filter by state and type. No reporter | The exit's list of columns, and a way through many rows |
| r05 | Fixes in twelve months, and how many of them reopened | A number alone does not say whether it is much |
| r06, r07 | Median, over issues that reached the end of the half in the period | One forgotten issue must not hide the rest |
| r08 | Active sectors by name, without a rank | v1 asks for side by side |
| The page budget of M3 | The page has its own download (W37, #474); only the open tab is drawn and asks; bars are MUI boxes, with no chart package; the issue table reads one page. `pnpm budgets` measures the report page too: LCP 2.5 s, CLS 0.1 | The login and the dashboard do not get heavier, and the report page has a limit of its own |
| The hand-counted seed | Made by the test: fixed dates in 2026 and a fixed `Clock`. Not Flyway's rows and not the demo data of I30 (#543) | Those are dated from the moment they are made, so their months move. This one cannot drift |

## Question for the project owner
1. **May the column "Response Rate" go from the page Ground Admins, and the same line from the app?** Exit M10-5 says that no ground admin rate ships. This one is older than the plan, and nothing ever calculates it, so it says 100% for everybody. This plan leaves it alone, because taking something away is the owner's choice, and PROOF-M10-5 looks at the reports only.

## Left out, because no exit asks for it
- Export, PDF, a monthly email, the rate of a ground admin. #57 now stands on the after-v1 list.
- A choice of dates, a comparison with the year before, targets, a comparison of wards.
- Demo data. It goes through the API, and the API cannot date an issue back. The seed's own issues lie up to ten days in the past, which fills every tab; earlier months show zeros.
- A mobile story. Reports are for administrators, who use the portal.

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B110 An area report counts opened, fixed, closed and rejected issues per month | #551 | backend | M10-1, M10-2, M10-3 (r01) |
| B111 An area report shows what was open when each month ended | #552 | backend | M10-3 (r02) |
| B112 The pod remembers from when to when members had each status | #553 | backend | M10-4 |
| B113 Export and retention cover the member status history | #554 | backend | M10-4 |
| B114 An area report counts members who joined, wait and were suspended | #555 | backend | M10-3, M10-4 (r03) |
| B115 An area report lists the issues with their age, and counts fixes that reopened | #556 | backend | M10-2, M10-3 (r04, r05) |
| B116 An area report shows how long issues wait, and compares sectors | #557 | backend | M10-2, M10-3 (r06, r07, r08) |
| W85 The visual gate sees the report of a sector | #558 | web | M10-1 (#109) |
| W86 The portal can load the reports of any area | #559 | web | M10-1 |
| W87 The Summary tab shows twelve months of issues and members | #560 | web, waits for the look | M10-1, M10-3, M10-4 (r01, r02, r03) |
| W88 The Issues tab lists the issues of an area with their age | #561 | web, waits for the look | M10-1, M10-3 (r04, r05) |
| W89 The Performance tab shows how long issues wait and compares sectors | #562 | web, waits for the look | M10-1, M10-3 (r06, r07, r08) |
| W90 Ward and sector administrators open the report of their own area | #563 | web, waits for the look | M10-1, M10-2 |
| PROOF-M10-1 Prove exit M10-1: every scope has filled tabs | #564 | backend, web tests | M10-1 |
| PROOF-M10-2 Prove exit M10-2: another sector's report answers 403 | #565 | backend tests | M10-2 |
| PROOF-M10-3 Prove exit M10-3: each number matches a count by hand | #566 | backend, web tests | M10-3 |
| PROOF-M10-4 Prove exit M10-4: months before the record are blank | #567 | backend, web tests | M10-4 |
| PROOF-M10-5 Prove exit M10-5: nothing exports, prints or mails a report | #568 | backend, web tests | M10-5 |

"waits for the look" marks the four stories that change a screen.

## Contract
New: `GET /admin/reports/summary`, `/admin/reports/issues`, `/admin/reports/performance`, and the key `statusHistory` in the member's export. No route changes. The shapes stand in the handoffs.

## Domain
New: `area-report.md`. Changed: `member.md` (member status history), `personal-data.md` (its rules for erasure, export and retention).

## Design
Four stories change a screen: W87 (#560), W88 (#561), W89 (#562) and W90 (#563). They wait for the owner's pick of a look, `design/direction.md`, and an approved canvas in `design/canvases/v1-reports/`. W85 (#558) changes no screen and can go now. Its new images need the label `design-approved` from the design reviewer.

## Known limits
- An issue that is merged leaves the earlier months too, as on the dashboard.
- The month in which the member record begins counts joined and suspended members from that day on.
- No route moves a member to another sector. A story that adds one must say what the record does.
