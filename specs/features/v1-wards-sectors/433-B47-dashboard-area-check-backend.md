---
issue: 433
story: B47
title: "The dashboard and heat report routes refuse a sector outside the caller's area"
platform: backend
status: pending
depends_on: [254, 379]
touches: [backend/src/main/kotlin/com/munserv/admin, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B47 · The dashboard and heat report routes refuse a sector outside the caller's area (Backend)

Read `domain/README.md`, `domain/admin-role.md` and `domain/ward.md` first. This handoff is complete on its own.

#254 and #379 closed every other administrator route. Their record left these two to milestones M9 and M10, but exit M4-2 asks for every route. It uses `SectorScopeService.mayActIn(actor, sectorId)` and `toAdminActor()` in `com.munserv.shared.security`, as `AdminController.getMembers` does after #379.

## Outcome
An administrator who asks for the dashboard or heat report of a sector outside their area gets `403`; today they get its figures.

## Acceptance criteria
- [ ] AC1 `GET /admin/dashboard` and `GET /admin/reports/heat` answer `403` `FORBIDDEN` for a sector outside the caller's sector or ward, and the answer holds no figures.
- [ ] AC2 A sector role in its own sector, a ward role in its ward, and a pod role in every sector get today's answer.
- [ ] AC3 An unknown sector gives `403` to a sector or ward role, and today's answer to a pod role.
- [ ] AC4 `openapi.json` describes the new meaning of `403` on both operations.

## Contract
No path, request or success body changes. The new `403` is `com.munserv.shared.api.ErrorResponse`: `{"error": {"code": "FORBIDDEN", "message": "Sector is outside your area"}}`.

## Steps
Write step 1 first and see each refusal fail with `200`.
1. `backend/src/test/kotlin/com/munserv/admin/api/DashboardSectorScopeTest.kt` (new; class annotations of `AdminManagementWardScopeTest`, `@Transactional`). Both routes in every case:
   - `` `should answer 403 when a sector role asks for another sector` ``: `…0020` and `…0021` for sector `…0002`. The body holds only `error`.
   - `` `should answer 403 when a ward role asks for a sector outside the ward` ``: `…0034` and `…0033`, once with the sector in no ward (the seed) and once in a second ward.
   - `` `should answer 200 when the sector is in the caller's area` ``: sector roles in `…0001`, ward roles after `UPDATE sectors SET ward_id`, pod roles in both sectors.
   - `` `should answer 403 to a sector or ward role when the sector does not exist` ``. For a pod role, assert what it answers today.
2. `backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt`, `getDashboard` and `getHeatReport`: take `@Parameter(hidden = true) authentication: Authentication?` and check directly after `SectorId.fromString`, the way `getMembers` does. `AdminControllerTest` needs the check mocked or a caller in the area.
3. The two `@ApiResponse` `403` texts: say "outside the caller's sector or ward". Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not write a second area check.
- Do not change what the two routes count. Speed and content belong to M3, M9 and M10.
- Do not add the check to `GET /issues`. Every signed-in person in the pod may read issues.
- Do not touch `/pod/dashboard/**`. It needs a pod chief, who may see the whole pod.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A sector admin gets no figures of another sector
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  probe:
    - method: GET
      path: /api/v1/admin/dashboard?sectorId=550e8400-e29b-41d4-a716-446655440002
      expect_status: 403
      expect_body: FORBIDDEN
    - method: GET
      path: /api/v1/admin/reports/heat?sectorId=550e8400-e29b-41d4-a716-446655440002
      expect_status: 403
      expect_body: FORBIDDEN
  steps: [Read the two answers in the automatic evidence.]
  expect: Both answers are 403.
  covers: [AC1]
- id: E2
  title: The same admin still sees their own sector
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  probe:
    - method: GET
      path: /api/v1/admin/dashboard?sectorId=550e8400-e29b-41d4-a716-446655440001
      expect_status: 200
    - method: GET
      path: /api/v1/admin/reports/heat?sectorId=550e8400-e29b-41d4-a716-446655440001
      expect_status: 200
  steps: [Read the two answers in the automatic evidence.]
  expect: Both answers are 200.
  covers: [AC2]
- id: E3
  title: A ward admin gets 403 for a sector that does not exist
  as: ward_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  probe:
    method: GET
    path: /api/v1/admin/dashboard?sectorId=00000000-0000-4000-8000-000000000000
    expect_status: 403
  steps: [Read the answer in the automatic evidence.]
  expect: The answer is 403.
  covers: [AC3]
```
