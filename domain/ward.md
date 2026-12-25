# Ward

## Definition
An optional grouping tier inside a pod that holds several sectors, used by large pods to reduce span of control.

## Why it exists
A metro pod can have dozens of sectors. Wards give pod-level administrators a middle tier to delegate to, with their own chief and administrators.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `WardId`, `Ward`, `WardService`; ward-level roles in `AdminRole` (`WARD_ADMIN`, `WARD_CHIEF`) |
| Database | `wards` (V027), `admins.ward_id`, `sectors.ward_id` |
| TypeScript | `WardDashboardStats`; ward entries in `PodSetupStatus.wards` |
| Dart | none (members never see wards) |

## States and transitions
A ward is active or archived. It has no other status.

| From | To | When |
|---|---|---|
| active | archived | A pod admin archives it, and it has no active sector left |
| archived | active | A pod admin brings it back, and its boundary still fits |

## Invariants
- A ward belongs to exactly one pod.
- A sector may belong to at most one ward; sectors without a ward report straight to the pod.
- A ward's name is unique in its pod, whatever its capitals. An archived ward keeps its name.
- A ward may have a [boundary](boundary.md). It needs none.
- An archived ward leaves every list and takes no new sectors or administrators. Its administrators keep their account, and have nothing to manage until sectors return.
- Ward administrators may act only on sectors inside their ward; a sector with no ward is outside every ward.
- Whether a pod calls this tier "ward" or shows sectors directly is pod configuration; the portal labels adapt.

## Relationships
- Belongs to a [pod](pod.md).
- Has many [sectors](sector.md).
- Has at most one [boundary](boundary.md).
- Has [admins](admin-role.md) at ward level.

## Say / do not say
- Say **ward**. Do not say "sector group" (the unimplemented term from the early spec) or "region". Say **archive** and **bring back**; a ward is never deleted.

## Decided by
Roles expansion, issue #20 (six-level hierarchy with ward roles); `specs/features/v1-wards-sectors/spec.md` (archiving, boundaries).
