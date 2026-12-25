# Boundary

## Definition
The outline of a pod, a ward or a sector on the map: one closed line through its corners.

## Why it exists
A sector is a piece of ground. Without an outline, a resident cannot tell which sector they live in, and two administrators can both think that a street is theirs.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | None yet; story B41 adds `Boundary` and lists its names in `language.yaml` |
| Database | `boundary` on `sectors` and `wards` (`geography(Polygon,4326)`); story B41 adds it to `pods` |
| TypeScript | None yet; story W45 adds the types |
| Dart | None: the app never draws a boundary |

## Invariants
- A boundary is one ring without holes. It has 3 to 500 different corners, does not cross itself and covers at least 1 hectare.
- On the wire it is a list of points in order. The first corner is not repeated at the end.
- The centre of a pod, ward or sector with a boundary is worked out from it, and lies inside it.
- **Inside** means that at least 99% of the surface lies inside the other boundary. **Overlap** means that two boundaries share more than 1% of the smaller one. The slack is there because people draw by hand.
- An active sector lies inside the pod's boundary, and inside its ward's boundary when the ward has one. An active ward lies inside the pod's boundary. Where the outer boundary is not drawn, there is nothing to check.
- Two active sectors never overlap, and neither do two active wards.
- Gaps are allowed. Ground that no sector covers is ground that nobody manages yet.
- Moving a boundary moves nothing else. Members, issues and administrators stay in their sector, also when the line passes them.
- A report's GPS point is not checked against the boundary. The sector of a report is the sector of the member who sends it.

## Relationships
- Belongs to a [pod](pod.md), a [ward](ward.md) or a [sector](sector.md).

## Say / do not say
- Say **boundary**, and **corner** for a point on it. Do not say "polygon", "geofence" or "border" in product text.

## Decided by
ADR 006 (PostGIS); `specs/features/v1-wards-sectors/spec.md`.
