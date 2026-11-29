---
issue: 57
story: TD57
title: "Ground admin responses carry real verification counts"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/verification, backend/src/main/kotlin/com/munserv/groundadmin, domain]
ui: false
user_facing: true
eyeball_exempt: [AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-29"
files_changed: [backend/src/main/kotlin/com/munserv/verification/domain/SectorPendingCounts.kt, backend/src/main/kotlin/com/munserv/verification/repository/JpaIssueVerificationRepository.kt, backend/src/main/kotlin/com/munserv/verification/repository/IssueVerificationRepository.kt, backend/src/main/kotlin/com/munserv/verification/repository/DefaultIssueVerificationRepository.kt, backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt, backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt, domain/verification.md]
tests_added: [SectorPendingCountsTest (2), IssueVerificationRepositoryTest (2), VerificationServiceTest (2), GroundAdminServiceTest (4)]
---

# TD57 · Ground admin responses carry real verification counts (Backend)

Read `domain/README.md`, `domain/verification.md` and `domain/ground-admin.md` first. This handoff is complete on its own. Use the title `fix(backend): source ground admin verification counts (#57)`; put `Plan step: none` and `Closes #57` in the PR body.

## Outcome
A ground admin (mobile) and a sector admin (portal) see the real pending and answered verification counts instead of a constant 0.

## Acceptance criteria
- [ ] AC1: Counts sourced from the verification repository per member
- [ ] AC2: Sector list query stays O(1) round trips (aggregate query, not N+1)
- [ ] AC3: Tests updated to assert real counts

Meaning, fixed for this story: **pending** for a ground admin is the set `listMyPendingVerifications` returns: status `pending`, issue in their sector, assigned to them or unassigned. An ended role (`isCurrentGroundAdmin` false) has 0 pending. **total** is verifications they answered: `verified_by` = them, status `completed` (existing `countCompletedByMember`).

## Visual (ui stories only)
None.

## Contract
No shape change; only the values change. `specs/contracts/openapi.json` must stay byte-identical.
- `GET /api/v1/members/me/ground-admin` (`getMyGroundAdminInfo`) → `GroundAdminInfoResponse` `{ status: "active"|"on_hold"|"inactive", since: date-time, responseRate: number(double), pendingVerifications: integer(int32), totalVerifications: integer(int32) }`
- `GET /api/v1/sectors/{sectorId}/ground-admins` (`listGroundAdmins`) → `GroundAdminListResponse` `{ items: GroundAdminResponse[], total: int32 }`, item `{ id, memberId, name, status, since, responseRate: double, pendingVerifications: int32 }`

## Steps
Module rule (`backend/CLAUDE.md`): `groundadmin` reaches verification data through `VerificationService`, never `IssueVerificationRepository`. `MessageService` already takes `GroundAdminService` `@Lazy`, so the new `GroundAdminService` → `VerificationService` edge needs no cycle work.

1. `backend/src/main/kotlin/com/munserv/verification/domain/SectorPendingCounts.kt` (new): `data class SectorPendingCounts(val unassigned: Long, val byAssignee: Map<MemberId, Long>)` with `fun forGroundAdmin(memberId: MemberId): Long = unassigned + (byAssignee[memberId] ?: 0)` and `companion object { val NONE = SectorPendingCounts(0, emptyMap()) }`. Test: `backend/src/test/kotlin/com/munserv/verification/domain/SectorPendingCountsTest.kt` `should add unassigned to assigned when member has assigned verifications`, `should return unassigned only when member has none assigned`.
2. `backend/src/main/kotlin/com/munserv/verification/repository/JpaIssueVerificationRepository.kt`: add `interface PendingByAssigneeRow { val assignedTo: UUID?; val pending: Long }` and one aggregate `@Query`: `SELECT v.assignedTo AS assignedTo, COUNT(v) AS pending FROM IssueVerificationEntity v JOIN com.munserv.issues.repository.IssueEntity i ON i.id = v.issueId WHERE i.sectorId = :sectorId AND v.status = 'pending' GROUP BY v.assignedTo`, named `countPendingInSectorByAssignee(sectorId: UUID): List<PendingByAssigneeRow>`. Delete `countPendingForMember` (no caller; counts assigned rows only, the wrong definition). Test: step 3's repository test.
3. `backend/src/main/kotlin/com/munserv/verification/repository/IssueVerificationRepository.kt` and `DefaultIssueVerificationRepository.kt`: replace `countPendingForMember` with `fun countPendingInSector(sectorId: SectorId): SectorPendingCounts` (null `assignedTo` row → `unassigned`, other rows → `byAssignee`). Test: `backend/src/test/kotlin/com/munserv/verification/repository/IssueVerificationRepositoryTest.kt` `should count pending per assignee and unassigned when sector has pending verifications`: on issue `...440103` (sector `...440001`) save two unassigned pending, one pending assigned to `john`, one completed by `john`; on issue `...440104` (sector `...440002`) one unassigned pending. Assert `unassigned == 2`, `byAssignee == mapOf(john to 1L)`. Add `should count completed verifications when member answered them` for `countCompletedByMember(john) == 1`. `assigned_to` and `verified_by` reference `members`; use only seeded member ids.
4. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`: add `fun pendingCountsForSector(sectorId: SectorId): SectorPendingCounts` and `fun countCompletedBy(memberId: MemberId): Long`, each one repository call. Test: `backend/src/test/kotlin/com/munserv/verification/service/VerificationServiceTest.kt` `should return repository counts when pending counts requested for sector`, `should return completed count when member answered verifications`.
5. `backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt`: inject `VerificationService`. In `getMyGroundAdminInfo` set `pendingVerifications = verificationService.pendingCountsForSector(member.sectorId).forGroundAdmin(member.id).toInt()` and `totalVerifications = verificationService.countCompletedBy(member.id).toInt()`. In `listGroundAdmins` call `pendingCountsForSector(sectorId)` once, before the `map`; each item gets `forGroundAdmin(member.id)` when `member.isCurrentGroundAdmin`, else 0. Skip the call (use `NONE`) when `members` is empty. Delete both `// Tracked in #57` comments. Test: `backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt`: add a `verificationService` mock to `setup()`; `should return real pending and total counts when member is a ground admin`; `should add unassigned sector verifications to each pending count when listing ground admins`; `should report zero pending when listed ground admin is inactive`; `should read sector pending counts once when listing several ground admins` (`verify(exactly = 1)`, proves AC2). Each asserts exact non-zero numbers.
6. `domain/verification.md`, Invariants: add "A ground admin's pending count is the pending verifications in their sector assigned to them or unassigned; an ended role has none." Test: `python3 scripts/validate-domain-language.py` exits 0.

## Do not
- Do not call `IssueVerificationRepository` from `groundadmin`, and do not loop per member with a count query (N+1, fails AC2).
- Do not change `GroundAdminInfoResponse`, `GroundAdminResponse` or any controller; regenerating `openapi.json` must give no diff.
- Do not remove `@Lazy` from `MessageService`, and do not touch web or mobile; they already read these fields.
- Do not count `expired` verifications as pending, or another sector's; do not add a Flyway migration (the indexes cover the query).

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/validate-domain-language.py
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
git diff --exit-code ../specs/contracts/openapi.json
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` once first: it leaves one pending, unassigned verification for Sipho. Run E1, E2, E3 in order; E3 answers it.

```yaml
- id: E1
  title: Ground admin sees a real pending count
  as: ground_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/getMyGroundAdminInfo
  probe:
    - {method: GET, path: /api/v1/members/me/pending-verifications, expect_status: 200, save: {first: "items.0.verificationId"}}
    - {method: GET, path: /api/v1/members/me/ground-admin, expect_status: 200, expect_body: [pendingVerifications, totalVerifications]}
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin, Try it out, send {"email": "sipho.dlamini@example.com", "password": "Ground456"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - Open http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications, Execute, and count the items.
    - Open the getMyGroundAdminInfo link above, press Try it out, Execute.
  expect: pendingVerifications equals the number of items in the list, and it is at least 1.
  covers: [AC1]
- id: E2
  title: Sector admin sees the same count in the list
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/listGroundAdmins
  probe: {method: GET, path: /api/v1/sectors/550e8400-e29b-41d4-a716-446655440001/ground-admins, expect_status: 200, expect_body: Sipho Dlamini}
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin, Try it out, send {"email": "admin@ward42.example.com", "password": "admin123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - Open the listGroundAdmins link above, press Try it out, type 550e8400-e29b-41d4-a716-446655440001 as sectorId, Execute.
  expect: The row for Sipho Dlamini shows the same pendingVerifications number as E1.
  covers: [AC1]
- id: E3
  title: Answering a verification moves both counts
  as: ground_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification
  probe:
    - {method: GET, path: /api/v1/members/me/pending-verifications, expect_status: 200, save: {vid: "items.0.verificationId", iid: "items.0.issueId"}}
    - {method: POST, path: "/api/v1/issues/{iid}/verify", body: {verificationId: "{vid}", result: cannot_verify, reason: busy}, expect_status: 200, expect_body: completed}
    - {method: GET, path: /api/v1/members/me/ground-admin, expect_status: 200, expect_body: totalVerifications}
  steps:
    - Log in as Sipho again as in E1, and copy the first verificationId and issueId from the list.
    - Open the submitVerification link above, press Try it out, paste the issueId.
    - 'Send {"verificationId": "<the copied id>", "result": "cannot_verify", "reason": "busy"} and press Execute.'
    - Run getMyGroundAdminInfo again.
  expect: pendingVerifications is one lower than in E1 and totalVerifications is one higher.
  covers: [AC1]
```
