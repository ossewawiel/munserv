---
issue: 484
story: TD484
title: "A member's registration location is read with latitude and longitude the right way round"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/auth/repository, backend/src/main/resources/db/migration]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
files_changed:
  - backend/src/main/kotlin/com/munserv/auth/repository/MemberEntity.kt
  - backend/src/main/resources/db/migration/V040__repair_member_locations.sql
  - backend/src/test/kotlin/com/munserv/auth/repository/MemberRepositoryTest.kt
  - backend/src/test/kotlin/com/munserv/auth/repository/MemberLocationRepairTest.kt
  - backend/src/test/kotlin/com/munserv/auth/domain/MemberTest.kt
  - backend/src/test/kotlin/com/munserv/auth/domain/MemberGroundAdminTest.kt
tests_added:
  - "MemberRepositoryTest: should keep the registration location when a member is read and saved again"
  - "MemberLocationRepairTest: should flip only the swapped point when the repair runs"
  - "MemberLocationRepairTest: should change nothing when the repair runs a second time"
---

# TD484 · A member's registration location is read the right way round (Backend)

Read `domain/README.md` and `domain/member.md` first. This handoff is complete on its own. Title `fix(backend): member location is read the right way round (#484)`; the PR body says `Plan step: none` and `Closes #484`.

`MemberEntity.toDomain()` (line 98) gives `GeoPoint` the `x` of the stored point first. `x` is the longitude, and `GeoPoint` takes the latitude first. `fromDomain()` writes them correctly, so each time a member is read and saved the stored point swaps over. The entities of issues and sectors do this right.

## Outcome
A member keeps the place that registration stored, however often the member is saved.

## Acceptance criteria
- [ ] AC1 A member that is read has the latitude and longitude that registration stored.
- [ ] AC2 Reading and saving a member any number of times leaves the stored point as it was.
- [ ] AC3 A migration puts right the points that are stored swapped today, and leaves the good ones alone.

## Contract
None. `MemberResponse.registrationLocation` keeps its shape and gets the right values.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/repository/MemberRepositoryTest.kt`:
   - `` `should keep the registration location when a member is read and saved again` ``: save a member at latitude -26.1367 and longitude 27.9833, flush and clear, read, save, flush and clear, read again. Compare both numbers each time, and compare `ST_X` and `ST_Y` of the row through JDBC.
   - The builder on line 226 gives `GeoPoint(27.9833, -26.1367)`, which has the two swapped. Put it right, with named arguments.
2. `backend/src/main/kotlin/com/munserv/auth/repository/MemberEntity.kt`: `GeoPoint(latitude = registrationLocation.y, longitude = registrationLocation.x)`.
3. `backend/src/main/resources/db/migration/V0NN__repair_member_locations.sql` (the next free number on master). For each member, compare the stored point and its flipped form with the `center` of the member's sector, and store the flipped form when it is nearer:
   ```sql
   UPDATE members m
   SET registration_location = ST_FlipCoordinates(m.registration_location::geometry)::geography
   FROM sectors s
   WHERE s.id = m.sector_id
     AND ST_Distance(ST_FlipCoordinates(m.registration_location::geometry)::geography, s.center)
       < ST_Distance(m.registration_location, s.center);
   ```
4. `backend/src/test/kotlin/com/munserv/auth/repository/MemberLocationRepairTest.kt` (new, with the real database): insert one swapped and one good member through JDBC, run the statement of the migration file, and see that only the swapped one changed. A second run changes nothing.
5. Search `backend/src/test` for other `GeoPoint(` calls with the longitude first, and put them right when they belong to a member.

## Do not
- Do not change `GeoPoint`, `fromDomain()` or the entities of issues and sectors.
- Do not write a rule about the coordinates of South Africa into the migration.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
