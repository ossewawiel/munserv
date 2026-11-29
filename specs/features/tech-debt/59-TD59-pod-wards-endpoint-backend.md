---
issue: 59
story: TD59
title: "GET /api/v1/pod/wards lists the pod's wards"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/wards, backend/src/main/kotlin/com/munserv/pod/api, domain, specs/contracts]
ui: false
user_facing: true
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-29"
files_changed:
  - backend/src/main/kotlin/com/munserv/wards/domain/Ward.kt
  - backend/src/main/kotlin/com/munserv/wards/repository/WardEntity.kt
  - backend/src/main/kotlin/com/munserv/wards/repository/WardRepository.kt
  - backend/src/main/kotlin/com/munserv/wards/repository/JpaWardRepository.kt
  - backend/src/main/kotlin/com/munserv/wards/service/WardService.kt
  - backend/src/main/kotlin/com/munserv/wards/api/WardController.kt
  - backend/src/main/kotlin/com/munserv/wards/api/WardDto.kt
  - backend/src/main/kotlin/com/munserv/pod/api/PodController.kt
  - domain/ward.md
  - domain/language.yaml
  - specs/contracts/api.md
  - specs/contracts/openapi.json
tests_added:
  - backend/src/test/kotlin/com/munserv/wards/repository/WardRepositoryTest.kt
  - backend/src/test/kotlin/com/munserv/wards/service/WardServiceTest.kt
  - backend/src/test/kotlin/com/munserv/wards/api/WardControllerTest.kt
---

# TD59 · GET /api/v1/pod/wards lists the pod's wards (Backend)

Read `domain/README.md`, `domain/ward.md`, `domain/pod.md` and `domain/sector.md` first. This handoff is complete on its own. Title `feat(backend): list the pod's wards (#59)`; the PR body says `Plan step: S30` and `Refs #59` (not `Closes`: the web story closes #59).

## Outcome
A pod chief or pod admin reads the pod's wards as `{id, name}` from one call, so the portal can stop hardcoding them.

## Acceptance criteria
- [ ] AC1: Backend: `GET /api/v1/pod/status` (or a sibling) returns the pod's wards and sectors as `{id, name}` lists, or a dedicated `GET /api/v1/pod/wards` is added and documented in specs/contracts/api.md

Decided for this story: a dedicated `GET /api/v1/pod/wards`, flat, no nested sectors. Sectors stay on `GET /api/v1/sectors` (`listSectors`): one deployment is one pod, so it already lists the pod's sectors with `id` and `name`. Every portal consumer (sidebar, reports, pod administrators filter, create-admin dialog) reads wards and sectors as two flat lists and never groups sectors by ward. A nested shape would also drop sectors with `ward_id` NULL, which is every sector in a pod without wards (`domain/ward.md`).

## Visual (ui stories only)
None.

## Contract
Existing, unchanged: `GET /api/v1/sectors` (`listSectors`, public) → `SectorsListResponse { items: SectorResponse[] }`, item `{ id: string, name: string, center: CenterResponse { latitude: number(double), longitude: number(double) } }`.

New (this story makes it true):
- `GET /api/v1/pod/wards`, `operationId = "listPodWards"`, tag `Wards`, `bearerAuth`, role pod_admin or higher.
- 200 → `PodWardListResponse { items: PodWardResponse[] }`, item `{ id: string (uuid), name: string }`, ordered by name; `items` is `[]` for a pod without wards.
- 401 no or invalid token (entry point, `UNAUTHENTICATED`); 401 `{ code: "unauthorized", message }` when the caller has no pod (same as `getPodSetupStatus`); 403 below pod_admin.

## Steps
There is no ward domain class yet; wards are read today only by native SQL in `PodDashboardRepository`. Create the `wards` feature package (`backend/CLAUDE.md` layers). `wards` has `center` and `boundary` columns this story does not map; `ddl-auto: validate` allows unmapped columns.

1. `backend/src/main/kotlin/com/munserv/wards/domain/Ward.kt` (new): `data class Ward(val id: WardId, val podId: PodId, val name: String)` (`com.munserv.shared.types.WardId`, `PodId`). No test of its own (no behaviour).
2. `backend/src/main/kotlin/com/munserv/wards/repository/WardEntity.kt` (new): `@Entity @Table(name = "wards")` with `id: UUID`, `@Column(name = "pod_id") podId: UUID`, `name: String`, and `toDomain()`. Read-only: no `fromDomain`, no save.
3. `backend/src/main/kotlin/com/munserv/wards/repository/WardRepository.kt` (new, interface `fun findByPodId(podId: PodId): List<Ward>`) and `JpaWardRepository.kt` (new, mirror `sectors/repository/JpaSectorRepository.kt`: `WardJpaRepository : JpaRepository<WardEntity, UUID> { fun findByPodIdOrderByNameAsc(podId: UUID): List<WardEntity> }`). Test: `backend/src/test/kotlin/com/munserv/wards/repository/WardRepositoryTest.kt` (copy the `SectorRepositoryTest` annotations): `should return seeded ward when pod has wards` (pod `...440000` → exactly `Test Ward North`, id `...440030`); `should return empty list when pod has no wards` (random `PodId`).
4. `backend/src/main/kotlin/com/munserv/wards/service/WardService.kt` (new): `@Transactional(readOnly = true) fun listForPod(podId: PodId): List<Ward>`. Test: `backend/src/test/kotlin/com/munserv/wards/service/WardServiceTest.kt` (MockK) `should return repository wards when pod is given`.
5. `backend/src/main/kotlin/com/munserv/wards/api/WardController.kt` (new) with `PodWardResponse` / `PodWardListResponse` in `wards/api/WardDto.kt` (`@field:Schema` on each property, `List<Ward>.toListResponse()`). `@RequestMapping("/api/v1/pod/wards")`, `@Tag(name = "Wards", ...)`, `@SecurityRequirement(name = "bearerAuth")`, class-level `@RequireRole(AdminRole.POD_ADMIN)`. Resolve the pod as `PodController` does: `com.munserv.pod.api.PodIdResolver`, and on null return 401 with `com.munserv.pod.api.ErrorResponse("unauthorized", ...)`. Full `@Operation`/`@ApiResponses` (200, 401, 403). Test: `backend/src/test/kotlin/com/munserv/wards/api/WardControllerTest.kt` (copy `PodControllerTest` setup: `@MockkBean` `WardService`, `PodIdResolver`, `AdminRepository`; tokens from `JwtService`): `should return 200 with wards when caller is pod admin`; `should return 200 when caller is pod chief`; `should return empty items when pod has no wards`; `should return 403 when caller is ward chief`; `should return 401 when no token is sent`; `should return 401 when caller has no pod`. A 403 test also asserts `verify(exactly = 0) { wardService.listForPod(any()) }`.
6. `backend/src/main/kotlin/com/munserv/pod/api/PodController.kt`: in `getPodSetupStatus`'s description replace "The response has no wards or sectors (#59)." with "Wards come from listPodWards, sectors from listSectors." Test: step 8 regenerates the contract.
7. `domain/ward.md` Code names: Kotlin row adds `Ward`, `WardService`; TypeScript row stays. `domain/language.yaml`, `ward.code.kotlin`: add `com.munserv.wards.domain.Ward`. Test: `python3 scripts/validate-domain-language.py` exits 0.
8. `specs/contracts/api.md`: add a section `## Pod configuration lists` after `## Naming`, three lines: wards come from `GET /pod/wards` (`listPodWards`, pod_admin or higher, `{ items: [{ id, name }] }` ordered by name); sectors from `GET /sectors` (`listSectors`); `GET /pod/status` holds setup progress only. Then regenerate the contract as that guide says: `cd backend && ./gradlew test --tests '*OpenApiContractTest*'` (fails once and rewrites `specs/contracts/openapi.json`), read the diff (only `/api/v1/pod/wards`, its two schemas and the changed description), run it again; it passes. Never edit `openapi.json` by hand.

## Do not
- Do not add wards or sectors to `PodSetupStatusResponse`, and do not nest sectors in the ward response (see the decision above).
- Do not change `GET /api/v1/sectors` or its security rule; do not touch web or mobile.
- Do not read wards through `PodDashboardRepository` or add a Flyway migration; the `wards` table and seed ward exist (V027, V030).
- Do not put the controller under `@RequireRole(AdminRole.POD_CHIEF)`: pod admins read the sidebar too.
- Do not handle support-grant tokens here; `/pod/*` resolves the pod from an admin id everywhere today.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/validate-domain-language.py
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Pod admin reads the pod's wards
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Wards/listPodWards
  probe: {method: GET, path: /api/v1/pod/wards, expect_status: 200, expect_body: [Test Ward North, 550e8400-e29b-41d4-a716-446655440030]}
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin, Try it out, send {"email": "podadmin@munserv.local", "password": "podadmin123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - Open the listPodWards link above, press Try it out, then Execute.
  expect: The answer is 200 and lists one ward, Test Ward North, with only an id and a name.
  covers: [AC1]
- id: E2
  title: Ward chief is refused
  as: ward_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Wards/listPodWards
  probe: {method: GET, path: /api/v1/pod/wards, expect_status: 403}
  steps:
    - 'Log in at the adminLogin link from E1 with {"email": "wardchief@munserv.local", "password": "wardchief123"}.'
    - Press Authorize, paste the new accessToken, then close.
    - Run listPodWards again.
  expect: The answer is 403.
  covers: [AC1]
- id: E3
  title: No login, no wards
  as: none
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Wards/listPodWards
  probe: {method: GET, path: /api/v1/pod/wards, expect_status: 401, expect_body: UNAUTHENTICATED}
  steps:
    - Press Authorize, then Logout, then close.
    - Run listPodWards again.
  expect: The answer is 401 with the code UNAUTHENTICATED.
  covers: [AC1]
```
