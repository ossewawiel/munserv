# Area report

## Definition
The figures of a [pod, a ward or a sector](dashboard.md) over the last twelve months, for the administrators of that area.

## Why it exists
A [dashboard](dashboard.md) says how things stand today. An area report says whether they get better: is more fixed than last month, and how long do people wait.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | None yet; story B110 adds the package `com.munserv.reports` |
| Database | No table of its own. It reads the state history of issues and the status history of members |
| TypeScript | `ReportScope`, `ReportTab` |
| Dart | None |

## Tabs and rows
| Tab | Rows |
|---|---|
| Summary | r01 opened, fixed, closed and rejected; r02 open at month end; r03 members |
| Issues | r04 the table of issues; r05 fixes that reopened |
| Performance | r06 and r07 median days; r08 sectors side by side |

The levels of each row stand in `specs/requirements/v1.md`, Reports.

## How the figures are counted
A **month** is a calendar month in the pod's time zone. The **report period** is the month that runs now and the eleven before it.

| Figure | Counts |
|---|---|
| Opened | Issues made in the month |
| Fixed, closed, rejected | Issues that went to that [state](issue-state.md) in the month, each once a month |
| Open at month end | Issues in an open state when the month ended, by state and by type. For the running month: now |
| Members joined | Members who became `active` in the month for the first time |
| Members waiting | Registrations with the status `pending_approval` when the month ended. For the running month: now |
| Members suspended | Suspensions that began in the month |
| Age of an issue | Whole days since it was reported. For a finished issue, until it was fixed or rejected |
| A fix that reopened | One move from `fixed` to `reopened` in the report period |
| Median days to confirm | From the first `reported` to the first `confirmed`, for the issues first confirmed in the report period |
| Median days to fix | From the first `confirmed` to the last `fixed`, for the issues whose last fix lies in the report period |
| Sectors side by side | The same figures for each active sector: opened and fixed are the sums of its twelve months |

A **median** is the value in the middle: half of the issues went faster. With an even number it is the mean of the two in the middle. One slow issue does not move it, as it moves the average on the dashboard. Days have one decimal.

## Invariants
- A [merged report](issue.md) counts nowhere, not as opened and not as rejected.
- Members are not counted for a month that ended before the [member status history](member.md) began. Such a month is blank, and blank is not 0.
- Erasing a member, or rejecting a registration, changes no figure of an earlier month.
- An archived sector is no row in the comparison. Its issues still count for the ward and the pod.
- No area report names a member. There is no export, no PDF, no email and no figure about one ground admin.
- Who may see which area is the rule of the [dashboard](dashboard.md).

## Relationships
- About a [pod](pod.md), [ward](ward.md) or [sector](sector.md); shown to an [administrator](admin-role.md).

## Say / do not say
- On the screen the menu says **Reports**. In code and specs say **area report**, because a [report](issue.md) is what one member sends in.
- Say **median** and **average** for what they are; they are two figures.

## Decided by
`specs/requirements/v1.md`, Reports; `specs/features/v1-reports/spec.md`.
