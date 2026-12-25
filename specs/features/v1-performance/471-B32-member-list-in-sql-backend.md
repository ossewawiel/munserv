---
issue: 471
story: B32
title: "The member list reads one page from the database"
platform: backend
status: pending
depends_on: [379, 470]
touches: [backend/src/main/kotlin/com/munserv/admin, backend/src/main/kotlin/com/munserv/issues/repository, backend/src/main/kotlin/com/munserv/auth/repository]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3, AC4, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B32 · The member list reads one page from the database (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/ground-admin.md` first. This handoff is complete on its own.

`depends_on` 379 puts a check of the caller's area at the start of `getMembers` and `getPendingMemberCount`. Keep that check before every query. B31 (#470) gives `SqlRecorder`, `pageRequestWithin` and `Page.toPagination()`. #149 (the administrators list) uses other classes; #431 changes `approveMember` in the same controller.

Measured today with 2,000 members and 20,000 issues: 0.1 to 0.17 s and 22 statements for 20 members. The query of step 1 takes 2 ms.

## Outcome
The member list reads one page from the database, however many members the sector has.

## Acceptance criteria
- [ ] AC1 `GET /admin/members` answers as before: the same shape, filters and page rules. The newest member comes first, in a fixed order, so that each member stands on one page only.
- [ ] AC2 The number of statements of a request is the same for a page of 1 and of 100 members.
- [ ] AC3 The database sends at most one page of member rows, not all of them.
- [ ] AC4 The issue count and the pending application of each member come from the same query as the member.
- [ ] AC5 `GET /admin/members/pending-count` counts in the database and reads no member rows.
- [ ] AC6 `openapi.json` does not change, and lint and tests pass.

## Contract
No shape changes. `MembersListResponse` is `{items: MemberResponse[], pagination: {page, limit, totalItems, totalPages}}`. `MemberResponse` is `{id, firstName, surname, phoneNumber, address, status, issueCount, joinedAt, isGroundAdmin, groundAdminStatus, hasPendingApplication, hasInvitationPending, pendingApplicationId}`.

Only one filter counts, and this order decides, as today: `isGroundAdmin=true`, then `hasPendingApplication=true`, then `hasInvitationPending=true`, then `status`, then none. An empty phone number shows as `***-***-****`. Today the list has no order; now the newest member comes first.

## Steps
1. `admin/repository/MemberListRepository.kt` (new), in the style of `pod/repository/PodDashboardRepository.kt`, with `count(sectorId, filter)`, `find(sectorId, filter, pageable: Pageable): List<MemberWithStats>` and `countPendingApproval(sectorId)`. `MemberListFilter` is a sealed interface: `CurrentGroundAdmins`, `PendingApplication`, `PendingInvitation`, `WithStatus(status)`, `All`.
   ```sql
   SELECT m.*, a.id AS application_id, a.type AS application_type,
          (SELECT count(*) FROM issues i WHERE i.reporter_id = m.id AND i.deleted_at IS NULL) AS issue_count
   FROM members m
   LEFT JOIN ground_admin_applications a
     ON a.member_id = m.id AND a.sector_id = m.sector_id AND a.status = 'pending'
   WHERE m.sector_id = :sectorId -- AND the filter
   ORDER BY m.created_at DESC, m.id LIMIT :limit OFFSET :offset
   ```
   The unique index `uq_ga_applications_pending` allows one pending row for each member and sector, so the join adds no rows. Name the columns; do not use `m.*`. `CurrentGroundAdmins` is the rule of `Member.isCurrentGroundAdmin`, written in SQL; read it in `auth/domain/Member.kt`. Status: `m.status = CAST(:status AS member_status)`. Test: `MemberListRepositoryTest`, one case for each filter.
2. `admin/service/MemberListService.kt` (new, `@Service`): the count, the page request and the rows, returned as a `Page`. Test: `MemberListServiceTest`.
3. `admin/api/AdminController.kt`: `getMembers` keeps the parsing of `status` and the area check, turns the parameters into a `MemberListFilter` and calls the service. `getPendingMemberCount` calls `countPendingApproval`. Remove `toMemberWithStatsAndGAInfo` and the repositories that the controller no longer uses. Update `AdminControllerTest`.
4. Delete the repository methods that have no caller now. Look first at `IssueRepository.findByReporterId`. Tests alone do not count as a caller.
5. `backend/src/test/kotlin/com/munserv/admin/api/MemberListPagingTest.kt` (new; class annotations of `AdminControllerTest`): insert 120 members with JDBC in sector `…0002`, some with an application, an invitation, issues or an empty phone number. Remove them in `@AfterEach`. Ask as a pod admin. The statements of a page of 1 and of 100 are equal in number. `rowsRead` is at most the page plus 10. Walk the pages of 20 and see each member once, newest first. `status=active` together with `isGroundAdmin=true` gives the ground admins, as today. The pending count reads at most 10 rows.

## Do not
- Do not combine the filters. That changes what a caller gets.
- Do not add a search. The portal sends `search`, and the backend ignores it; that is a story of its own.
- Do not count issues with a `GROUP BY` over the sector. That reads every issue.
- Do not change `approveMember` or `rejectMember`.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The member list and its filters still answer
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/listMembers
  probe:
    - {method: GET, path: "/api/v1/admin/members?sectorId=550e8400-e29b-41d4-a716-446655440001&limit=1", expect_status: 200, expect_body: ['"limit":1', issueCount, joinedAt]}
    - {method: GET, path: "/api/v1/admin/members?sectorId=550e8400-e29b-41d4-a716-446655440001&status=active", expect_status: 200, expect_body: [items, active]}
    - {method: GET, path: "/api/v1/admin/members?sectorId=550e8400-e29b-41d4-a716-446655440001&status=nonsense", expect_status: 400, expect_body: invalid_status}
    - {method: GET, path: "/api/v1/admin/members/pending-count?sectorId=550e8400-e29b-41d4-a716-446655440001", expect_status: 200, expect_body: count}
  steps:
    - Read the four answers in the automatic evidence.
  expect: The three correct questions answer 200, and the wrong status answers 400.
  covers: [AC1, AC5]
- id: E2
  title: The members page shows members and the number that wait
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Log in as the sector admin.
    - Open Members.
    - Open each tab above the list.
  expect: Each tab shows its members, the newest first, and the number that wait matches the pending tab.
  covers: [AC1, AC5]
```
