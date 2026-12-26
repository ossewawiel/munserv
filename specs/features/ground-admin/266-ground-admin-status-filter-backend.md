---
issue: 266
story: FIX266
title: "The ground admin list accepts its status filter"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared/config, backend/src/test/kotlin/com/munserv/groundadmin/api]
ui: false
user_facing: true
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/shared/config/EnumConverters.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminEndpointsAccessTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminControllerTest.kt
tests_added:
  - "GroundAdminEndpointsAccessTest: should return only the ground admins in the status when the filter is a wire value"
  - "GroundAdminEndpointsAccessTest: should answer 400 when the status filter is unknown"
---

# #266 · The ground admin list accepts its status filter (Backend)

Read `domain/README.md` and `domain/ground-admin.md` first. This handoff is complete on its own. The evidence is in `266-ground-admin-status-filter-investigation.md`.

## Outcome
A sector admin can filter the Ground Admins page by status, and Sector Settings shows the real number of active ground admins.

## Acceptance criteria
- [ ] AC1 `GET /sectors/{id}/ground-admins?status=active`, `on_hold` and `inactive` each answer `200` with only the ground admins in that status.
- [ ] AC2 An unknown status still answers `400` `VALIDATION_ERROR`, and a call without a status still returns all of them.
- [ ] AC3 The Active, On Hold and Inactive tabs load, and Sector Settings counts the active ground admins.

## Contract
`listGroundAdmins` in `specs/contracts/openapi.json` already lists `active`, `on_hold` and `inactive` for `status`. The backend starts to honour it. The file does not change.

## Steps
Write step 1 first and see the three wire values fail with `400`.
1. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminEndpointsAccessTest.kt`:
   - `` `should return only the ground admins in the status when the filter is a wire value` ``, `@ParameterizedTest` over `active`, `on_hold`, `inactive`. Create one ground admin in each status, call the list as `sectorAdminId`, and assert that the item for the asked status is there and that every item has that status. Do not call `.map` on the `JsonNode`: Jackson 3 gives it its own `map`, which gets the whole array. Call `.toList()` first.
   - `` `should answer 400 when the status filter is unknown` `` with `bogus`, asserting `$.error.code` `VALIDATION_ERROR`. This one passes today and guards AC2.
2. `backend/src/main/kotlin/com/munserv/shared/config/EnumConverters.kt`: add `GroundAdminStatusConverter`, a `@Component` that implements `Converter<String, GroundAdminStatus>` with `GroundAdminStatus.fromString(source)`. Copy the shape and the KDoc of `MessageStatusConverter`.
3. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminControllerTest.kt`, `` `GET ground-admins with status filter returns 200` ``: send `active`, the value the web sends, in place of `ACTIVE`.

## Do not
- Do not change the parameter to `String`, the web client or the enum. The web already sends the right value.
- Do not fix the `on_hold` chip label on the page. It is a separate web fault.
- Do not add a sector check to the list. #254 and its handoffs own that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` once before the checks, so Sipho Dlamini is an active ground admin.

```yaml
- id: E1
  title: The list answers each status and refuses an unknown one
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/listGroundAdmins
  probe:
    - {method: GET, path: "/api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins?status=active", expect_status: 200, expect_body: Sipho Dlamini}
    - {method: GET, path: "/api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins?status=on_hold", expect_status: 200}
    - {method: GET, path: "/api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins?status=inactive", expect_status: 200}
    - {method: GET, path: "/api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins?status=bogus", expect_status: 400, expect_body: VALIDATION_ERROR}
    - {method: GET, path: "/api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins", expect_status: 200, expect_body: Sipho Dlamini}
  steps:
    - Authorize with the sector admin's token.
    - Execute listGroundAdmins for sector 550e8400-e29b-41d4-a716-446655440001 with each status, then with none.
  expect: Each known status answers 200, active holds Sipho Dlamini, and an unknown status answers 400.
  covers: [AC1, AC2]
- id: E2
  title: The tabs filter the page
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/ground-admins
  steps:
    - Log in as the sector admin and open Ground Admins.
    - Click Active, then On Hold, then Inactive.
    - Use the row menu on Sipho Dlamini to put him on hold, click On Hold, then reactivate him.
  expect: Every tab loads without an error, and Sipho shows only on the tab for his current status.
  covers: [AC1, AC3]
- id: E3
  title: Sector Settings counts the active ground admins
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/settings/sector
  steps:
    - Log in as the sector admin.
    - Open Sector Settings and find Ground Admin Management.
  expect: The number of active ground admins equals the rows on the Active tab, and is not 0.
  covers: [AC3]
```
