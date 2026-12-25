---
issue: 427
story: B41
title: "A boundary is a checked value, and the database can hold it"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared, backend/src/main/resources/db/migration, domain]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B41 · A boundary is a checked value, and the database can hold it (Backend)

Read `domain/README.md` and `domain/boundary.md` first. This handoff is complete on its own.

Nothing calls this code yet. B42 (#428), B43 (#429) and B44 (#430) do. JTS is already on the classpath, through `hibernate-spatial`; `SectorEntity` uses it.

## Outcome
The rules for a boundary live in one tested place, and the three tables can store what the next stories save.

## Acceptance criteria
- [ ] AC1 A boundary has 3 to 500 different corners, covers at least 1 hectare and does not cross itself. Anything else gives a named error. A last corner that repeats the first is dropped.
- [ ] AC2 A boundary lies inside another when at least 99% of its surface does.
- [ ] AC3 Two boundaries overlap when they share more than 1% of the smaller one. Neighbours that share a border do not overlap.
- [ ] AC4 The centre of a boundary is a point inside it, also for a horseshoe shape.
- [ ] AC5 `pods` has a `boundary`, `wards` and `sectors` have an `archived_at`, and the database refuses an invalid polygon in all three tables. Existing rows stay as they are.

## Contract
None.

## Steps
Write each test before its code.
1. `backend/src/main/kotlin/com/munserv/shared/types/Boundary.kt` (new): `data class Boundary private constructor(val corners: List<GeoPoint>)`. `Boundary.of(corners)` returns `sealed interface BoundaryCheck { Valid(boundary); Invalid(problem) }`. `enum class BoundaryProblem` with the wire values `too_few_corners`, `too_many_corners`, `crosses_itself`, `too_small`.
   - Drop a last corner that repeats the first, and a corner that repeats the one before it. Then count.
   - `crosses_itself` is a JTS polygon that is not valid. That also covers an outline that touches itself.
   - Name the limits: 3, 500 and 10,000 square metres.
   Test: `BoundaryTest.kt`, one case per problem, at and beside each limit, and a bow tie.
2. `backend/src/main/kotlin/com/munserv/shared/geo/BoundaryGeometry.kt` (new, no Spring): `areaSquareMeters(b)`, `isInside(inner, outer)`, `overlaps(a, b)`, `centre(b)`, `toPolygon(b)` and `fromPolygon(polygon)`.
   - For surface, first turn degrees into metres around the first corner: 111,320 m per degree of latitude, and that times the cosine of the latitude per degree of longitude. Shares of a surface need no more precision than that.
   - `centre` is JTS `interiorPoint`, not the centroid. The centroid of a horseshoe lies outside it.
   - `toPolygon` closes the ring and uses SRID 4326. `fromPolygon` drops the repeated corner.
   Test: `BoundaryGeometryTest.kt`. Use boxes near `-26.13, 27.98`. Cover 98% and 99.5% inside, 0.5% and 2% shared, a shared border, one box within another, and a horseshoe.
3. `backend/src/main/kotlin/com/munserv/shared/geo/Placement.kt` (new, no Spring): `data class NamedBoundary(val name: String, val boundary: Boundary)` and `sealed interface Placement { Fits; Outside(name); Overlaps(names); Excludes(names) }`.
   - `fun place(candidate: Boundary, outer: List<NamedBoundary>, neighbours: List<NamedBoundary>, inside: List<NamedBoundary>): Placement`. It checks in that order. `Outside` names the first outer boundary that does not hold the candidate, `Overlaps` every neighbour, `Excludes` everything that must stay inside and does not.
   Test: `PlacementTest.kt`, one case per result, and one with three empty lists that fits.
4. `backend/src/main/resources/db/migration/V0NN__add_boundaries_and_archiving.sql` (the next free number on master): `pods.boundary GEOGRAPHY(POLYGON, 4326)`; `archived_at TIMESTAMPTZ` on `wards` and `sectors`; on all three tables a `CHECK (boundary IS NULL OR ST_IsValid(boundary::geometry))` with a name.
   Test: `backend/src/test/kotlin/com/munserv/shared/geo/BoundarySchemaTest.kt` (new, `@Transactional`, JDBC): a bow tie is refused in each table, and a square is accepted.
5. `domain/boundary.md`, code names: `Boundary` for Kotlin, and `boundary` on all three tables. `domain/language.yaml`, `boundary`: `com.munserv.shared.types.Boundary` and `com.munserv.shared.types.BoundaryProblem`, with `values: { boundary_problem: [...] }`.

## Do not
- Do not add a controller, a service or an entity field. The next stories own them.
- Do not compare surfaces in square degrees without turning them into metres for the smallest size. One hectare in degrees depends on the latitude.
- Do not ask PostGIS for the rules. They must run in a test without a database. The `CHECK` is only a second lock.
- Do not add holes or outlines in several parts.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
