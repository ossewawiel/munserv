---
issue: 379
story: FIX379
title: "Admins manage ground admins only in their own area"
platform: backend
status: completed
depends_on: [254, 267, FIX379B]
touches: [backend/src/main/kotlin/com/munserv/groundadmin, specs/contracts/openapi.json, domain/admin-role.md, domain/ground-admin.md]
ui: false
user_facing: true
eyeball_exempt: [AC5, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt
  - backend/src/main/kotlin/com/munserv/groundadmin/api/GroundAdminController.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminEndpointsAccessTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminControllerTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt
  - specs/contracts/openapi.json
  - domain/admin-role.md
  - domain/ground-admin.md
tests_added:
  - "GroundAdminEndpointsAccessTest: should answer 403 and change nothing when a sector role acts on another sector"
  - "GroundAdminEndpointsAccessTest: should answer 403 and change nothing when a ward role acts outside the ward"
  - "GroundAdminEndpointsAccessTest: should answer 200 in every sector when the token is a pod role"
  - "GroundAdminServiceTest.OutsideArea: one refusal per admin action (7)"
---

# #379 · Admins manage ground admins only in their own area (Backend)

Read `domain/README.md`, `domain/admin-role.md`, `domain/ground-admin.md` and `domain/ward.md` first. This handoff is complete on its own. The evidence is in `379-sector-scope-reporter-and-inbox-investigation.md`; read it only if a step surprises you.

It uses `AdminActor`, `toAdminActor()` and `SectorScopeService.mayActIn(actor, sectorId)` in `com.munserv.shared.security`, all from #254. Do not write a second area check. `depends_on` 267 is a file overlap in `GroundAdminService`. `FIX379B` is the other half of #379 and merges first, so this PR writes `Closes #379`.

## Outcome
An admin outside the member's sector or ward can no longer approve, decline, revoke, pause or list ground admins there; today only invite refuses them.

## Acceptance criteria
- [ ] AC1 A sector role gets `403` `FORBIDDEN` for a member or sector outside its own from all seven routes: invite, revoke invitation, approve, decline, revoke, `PATCH status` and `GET /sectors/{sectorId}/ground-admins`. The member row, the applications and the messages stay unchanged.
- [ ] AC2 A ward role gets the same `403` from all seven when the sector is in another ward or in no ward.
- [ ] AC3 A sector role in its sector, a ward role in its ward and a pod role in every sector get `200` from all seven. For invite this is new for ward and pod roles, which get `403` everywhere today.
- [ ] AC4 The area check runs before the status checks, so a refused caller does not learn whether the member is a ground admin. A missing member or application still answers `404`.
- [ ] AC5 A support grant keeps `200` from all seven in every sector, with null `invited_by` and `processed_by` and the sender type `system`.
- [ ] AC6 `openapi.json` describes the new `403` meaning on all seven.

## Contract
No path, body or status code changes. The seven operations already list `403`; only the text changes. The message is `Member is outside your area`, or `Sector is outside your area` on the list.

## Steps
Write step 1 first. Run it and see each refusal case except invite fail with `200` before you change a `main` file.
1. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminEndpointsAccessTest.kt`. It has the `Call` enum, `prepare`, `invoke` and `assertRefused` that these cases need. Give `newTarget`, `prepare` and `invoke` a sector parameter that defaults to `…0001`, and let `prepare` insert the invitation with JDBC when the sector is not `…0001`.
   - `` `should answer 403 and change nothing when a sector role acts on another sector` ``: `…0020` and `…0021` over all seven calls, target in `…0002`.
   - `` `should answer 403 and change nothing when a ward role acts outside the ward` ``: `…0034` and `…0033` over all seven, target in `…0001`, which is in no ward.
   - `` `should answer 200 in every sector when the token is a pod role` ``: `…0032` and `…0031` over all seven, target in `…0002`.
   - `` `should answer 200 and record the admin when the token is an admin` ``: for the two ward ids, put sector `…0001` in ward `550e8400-e29b-41d4-a716-446655440030`. Restore `ward_id` to null in `@AfterEach`; `AdminManagementWardScopeTest` needs it null.
   - `` `should answer 200 and set invited_by when a sector admin or chief invites` ``: add the four ward and pod ids, with the same ward set-up.
   - Delete `` `should keep answering 403 on invite when the admin is not in the sector` ``. The cases above replace it.
2. `backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt`: inject `SectorScopeService`. The six admin actions take `actor: AdminActor` in place of `adminId: MemberId?`, and `listGroundAdmins` takes it as its first parameter and returns `GroundAdminResult`.
   - `invite`, `revoke`, `updateStatus`: return `GroundAdminResult.Forbidden` directly after the member is loaded, when `mayActIn(actor, member.sectorId)` is false. This replaces the `admin.sectorId` comparison in `invite`. The `INACTIVE` check in `updateStatus` stays first.
   - `approveApplication`, `declineApplication`, `revokeInvitation`: the same with `application.sectorId`, directly after the `memberId` comparison.
   - `listGroundAdmins`: check first, then return `Success` with the list.
   - `invited_by`, `processed_by` and `senderId` keep their values: the admin's id for `Administrator`, null for `SupportGrant`. Put the mapping in one private function, and keep `GroundAdminApplication` as it is.
   - `invite` still reads the admin row for the inviter's name. `Admin not found` goes: `mayActIn` is false for an unknown admin.
3. `backend/src/main/kotlin/com/munserv/groundadmin/api/GroundAdminController.kt`: delete the private `toAdminActor(): MemberId?` and use the shared one. Null answers `401`. `listGroundAdmins` takes the hidden `authentication` parameter and maps the result like its neighbours.
4. `GroundAdminServiceTest` and `GroundAdminControllerTest`: change to the new signatures, with a `SectorScopeService` mock that allows. Add one refusal per action to the service test, asserting `verify(exactly = 0)` on the save and on `createMessage`. Delete `` `should return NotFound when admin not found` ``.
5. The seven `@ApiResponse` `403` texts: say "outside the caller's sector or ward". Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
6. `domain/admin-role.md`, first invariant: add ground admins to the list of things the scope applies to. `domain/ground-admin.md`, Invariants: add "Only an admin whose area holds the member's sector may invite, approve, decline, revoke, pause or list ground admins there."

## Do not
- Do not put the check in `RoleAuthorizationAspect` or the controller. The member's sector is known only after the service loads it.
- Do not add an actor to `approveStepDown`. The inbox is its only caller, and #381 limits that call to admins.
- Do not change who receives a message; #265 decided that.
- Do not touch the member's own routes under `/members/me/ground-admin`.
- Do not change the web portal. It hides nothing and sends only the admin's own sector.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A ward admin is refused on a member outside the ward
  as: ward_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/revokeGroundAdmin
  probe:
    - {method: PATCH, path: /api/v1/members/550e8400-e29b-41d4-a716-446655440010/ground-admin/status, body: {status: on_hold}, expect_status: 403, expect_body: outside your area}
    - {method: POST, path: /api/v1/members/550e8400-e29b-41d4-a716-446655440010/ground-admin/revoke, body: {reason: Checking access}, expect_status: 403, expect_body: outside your area}
    - {method: GET, path: /api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins, expect_status: 403, expect_body: outside your area}
  steps:
    - Read the three answers in the automatic evidence.
  expect: All three answers are 403 and say outside your area. None says that John is not a ground admin.
  covers: [AC2, AC4]
- id: E2
  title: A sector admin lists ground admins of their own sector only
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/listGroundAdmins
  probe:
    - {method: GET, path: /api/v1/sectors/550e8400-e29b-41d4-a716-446655440002/ground-admins, expect_status: 403, expect_body: FORBIDDEN}
    - {method: GET, path: /api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins, expect_status: 200, expect_body: items}
  steps:
    - Read the two answers in the automatic evidence.
  expect: The call for Fairlands answers 403, and the call for Northcliff answers 200 with a list.
  covers: [AC1, AC3]
- id: E3
  title: A pod admin invites a member and takes the invitation back
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/inviteGroundAdmin
  probe:
    - {method: POST, path: /api/v1/members/550e8400-e29b-41d4-a716-446655440010/ground-admin/invite, body: {message: Access check}, expect_status: 200, save: {invitation: applicationId}}
    - {method: DELETE, path: "/api/v1/members/550e8400-e29b-41d4-a716-446655440010/ground-admin/invite/{invitation}", expect_status: 200, expect_body: revoked}
  steps:
    - Read the two answers in the automatic evidence.
  expect: The invitation answers 200, and taking it back answers 200 with the status revoked.
  covers: [AC3]
```
