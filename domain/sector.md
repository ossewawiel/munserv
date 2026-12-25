# Sector

## Definition
The operational unit where issues are reported and managed: a ward, community or defined geographic area with a boundary, a member base and its own administrators.

## Why it exists
Issues are local. Routing every report to the people responsible for that ground, and letting them approve members who live there, is what keeps the system trustworthy.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.sectors.domain.Sector`, `SectorSettings`, `SectorId` |
| Database | `sectors` (`center` and `boundary` as PostGIS geography), `sector_settings` |
| TypeScript | `Sector`, `SectorSettings`, `SectorDashboardStats` |
| Dart | `Sector` |

## States and transitions
A sector is active or archived. It has no other status.

| From | To | When |
|---|---|---|
| active | archived | A pod admin archives it |
| archived | active | A pod admin brings it back, its ward is active, and no other sector took its ground |

Archiving closes the door and lets the work inside finish:

| Who or what | In an archived sector |
|---|---|
| New members | Nobody can register. A pending registration can be rejected, not approved |
| Members | Keep their account, log in, read and verify. They cannot report |
| Issues | Keep their sector and state, and administrators can still finish them |
| Ground admins | Keep their role and their open verifications |
| Administrators | Keep their account and their rights in the sector. No new ones are created |
| Lists and figures | It leaves the lists and the sector counts. Its issues still count in the pod's totals |

## Invariants
- A sector belongs to exactly one pod and at most one ward.
- A new sector has a [boundary](boundary.md), and its `center` lies inside it. A sector from before boundaries may have only a `center`.
- A sector's name is unique in its pod, whatever its capitals. An archived sector keeps its name.
- A sector can move to another ward. Its members, issues and administrators go with it.
- Every member and every issue belongs to exactly one sector. An issue's sector is the sector of the member who reported it, not worked out from its GPS location.
- `SectorSettings` holds the sector's [verification](verification.md) mode and the minimum number of [ground admins](ground-admin.md).

## Relationships
- Belongs to a [pod](pod.md), optionally to a [ward](ward.md).
- Has a [boundary](boundary.md).
- Has many [members](member.md), [issues](issue.md), sector-level [admins](admin-role.md).

## Say / do not say
- Say **sector**. Do not say "community" for the unit of management (a community is what a sector serves), and do not say "area". Say **archive** and **bring back**; a sector is never deleted.

## Decided by
Domain model v0.3; ADR 006 (PostGIS for boundaries); `specs/features/v1-wards-sectors/spec.md` (archiving).
