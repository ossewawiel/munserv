# Dashboard

## Definition
The first page an administrator sees after login: figures and short lists about the area they are responsible for.

## Why it exists
An administrator wants to know in ten seconds how things stand and what waits for them, without opening each list.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.admin.service.DashboardService`, `com.munserv.admin.domain.DashboardStats`; stories B90 and B91 add `Area` |
| Database | No table of its own; it counts what is there |
| TypeScript | `DashboardStats` |
| Dart | None; members have no dashboard |

## Area
An **area** is the part of the pod that a dashboard is about: the whole [pod](pod.md), one [ward](ward.md) or one [sector](sector.md). Each administrator has one **own area**, given by the role: pod roles the pod, ward roles their ward, sector roles their sector.

| Role | May see the dashboard of |
|---|---|
| `pod_chief`, `pod_admin`, a support grant | The pod, and every ward and sector |
| `ward_chief`, `ward_admin` | Their ward and the sectors in it |
| `sector_chief`, `sector_admin` | Their sector |

Anything else answers `403`. A **child area** is an area directly below: the wards of a pod with the sectors that have no ward, or the sectors of a ward.

## Panels
A **panel** is one part of the dashboard. The table d01 to d12 in `specs/requirements/v1.md` says which level has which panel. How the figures are counted:

| Figure | Counts |
|---|---|
| Open issues, by state and by type | Issues in an open [state](issue-state.md) now |
| Fixed this month | Issues [fixed in the month](issue-state.md) that runs now. It stands on top |
| Reported this week | Issues made in the last 7 days |
| Average days to fix | From the first `reported` to the last `fixed`, over the issues fixed in the last 90 days, with one decimal. No figure when there was none |
| Oldest, hottest | The five open issues that were reported first, and the five with the most [heat](heat.md) |
| Waiting on a verification | Open issues with a pending [verification](verification.md) |
| Ground admins against the minimum | Active [ground admins](ground-admin.md) of a sector beside the minimum in its settings |
| Waiting for approval | [Members](member.md) with the status `pending_approval` |
| Unread action messages | [Action messages](message.md) that the administrator who looks has not read |

## Invariants
- A [merged report](issue.md) counts nowhere.
- An archived ward or sector is no child area. Its issues still count in the figures of the area above it.
- Every figure about issues comes from one place in the backend, so that a dashboard, a report and the monthly message never disagree.

## Relationships
- About a [pod](pod.md), [ward](ward.md) or [sector](sector.md); shown to an [administrator](admin-role.md).

## Say / do not say
- Say **dashboard** for this page and **report** for the pages with months and tables that milestone M10 builds. Do not say "overview", "home" or "widget".
- Say **area** only for "pod, ward or sector". For one sector say sector. A [map area](issue.md) is something else.

## Decided by
`specs/requirements/v1.md`, Dashboards; `specs/features/v1-dashboards/spec.md`.
