---
issue: 470
story: B31
title: "Issue lists read one page from the database"
platform: backend
status: pending
depends_on: [408]
touches: [backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/photos/service, backend/src/main/kotlin/com/munserv/admin/service, backend/src/main/kotlin/com/munserv/shared/api, backend/src/test/kotlin/com/munserv/shared/persistence, backend/build.gradle.kts]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B31 · Issue lists read one page from the database (Backend)

Read `domain/README.md`, `domain/issue.md` and `domain/photo.md` first. This handoff is complete on its own.

`depends_on` 408 (B26) gives `issue_photos` the columns `file_name` and `thumbnail_file_name`, and the class `PhotoLinks` with `linkTo(fileName)`. #254, #257, #380 and #411 also change `IssueController.kt` and `IssueService.kt`; keep what they left.

Measured today with 20,000 issues: a list request takes 0.9 to 1.1 s, reads all 20,000 rows, and runs 21 statements for 20 issues. The query of step 2 takes 3 ms.

## Outcome
A list of issues reads one page from the database, however many issues there are.

## Acceptance criteria
- [ ] AC1 `GET /issues`, `GET /issues/mine` and `GET /admin/reports/heat` answer as before: the same shape, filters, order and page rules. Issues with equal heat and equal time come in a fixed order.
- [ ] AC2 Each list takes at most two statements for its issues, and the number of statements of a request is the same for a page of 1 and of 100.
- [ ] AC3 The database sends at most one page of issue rows, not all of them.
- [ ] AC4 The thumbnail of each issue is its first photo, read in the same query, and its link starts with the public address.
- [ ] AC5 `openapi.json` does not change, and lint and tests pass.

## Contract
No shape changes. `PaginatedIssuesResponse` is `{items: IssueSummaryResponse[], pagination: {page, limit, totalItems, totalPages}}`. `IssueSummaryResponse` is `{id, type, state, location: {latitude, longitude}, heat, thumbnailUrl, createdAt}`, where `thumbnailUrl` can be null.

Rules that must stay:
- A page above the last one answers the last page, and `page` in the answer says which one. An empty list has `totalPages` 1.
- `GET /issues` sorts by heat, highest first. `sortBy=createdAt` sorts by newest. Any other value sorts by heat.
- `GET /issues/mine` sorts by newest. The heat report holds the states `reported`, `confirmed`, `in_progress` and `reopened`.

## Steps
1. `backend/build.gradle.kts`: `testImplementation("net.ttddyy:datasource-proxy:1.11.2")`. `backend/src/test/kotlin/com/munserv/shared/persistence/SqlRecorder.kt` (new): a `@TestConfiguration` with a `BeanPostProcessor` that wraps the `DataSource`, and `record { }`, which returns the statements and the number of rows that `ResultSet.next()` gave. Test: `SqlRecorderTest`, `SELECT generate_series(1, 7)` gives 1 statement and 7 rows. B32 (#471) and PROOF-M3-2 (#482) use it too.
2. `issues/repository/IssueListRepository.kt` (new), in the style of `pod/repository/PodDashboardRepository.kt`: an interface and a `NamedParameterJdbcTemplate` class with `count(filter)` and `find(filter, order, pageable: Pageable): List<IssueListRow>`. `IssueListFilter` holds an optional sector, reporter and type, and a set of states. `IssueListOrder` is `HEAT` or `NEWEST`. Page first, then join the photo:
   ```sql
   SELECT i.*, p.thumbnail_file_name FROM (
     SELECT id, type::text, state::text, heat, report_count, created_at,
            ST_Y(location::geometry) AS latitude, ST_X(location::geometry) AS longitude
     FROM issues WHERE deleted_at IS NULL -- AND the filters
     ORDER BY heat DESC, created_at DESC, id LIMIT :limit OFFSET :offset
   ) i LEFT JOIN LATERAL (
     SELECT thumbnail_file_name FROM issue_photos ph
     WHERE ph.issue_id = i.id ORDER BY ph.sort_order, ph.id LIMIT 1
   ) p ON true ORDER BY i.heat DESC, i.created_at DESC, i.id
   ```
   `NEWEST` leaves out `heat` in both places. Cast parameters: `state = CAST(:state AS issue_state)`, `type = CAST(:type AS issue_type)`. Build the order from the enum, never from the request text. Test: `IssueListRepositoryTest`.
3. `shared/api/Pagination.kt`: replace `List<T>.paginate` with `fun pageRequestWithin(page: Int, limit: Int, totalItems: Long): PageRequest`, which keeps the page rules above, and `fun Page<*>.toPagination(): Pagination`. Change `PaginationTest` to the same cases.
4. `issues/service/IssueListService.kt` (new, `@Service`): counts, makes the page request, finds the rows, builds each link with `PhotoLinks` and returns a `Page`. Test: `IssueListServiceTest`.
5. `issues/api/IssueController.kt`: `listIssues` and `listMyIssues` call that service. `admin/service/HeatReportService.kt`: use it with the open states and the limit, page 1. Update `HeatReportServiceTest`.
6. Delete what has no caller now. Look first at `IssueService.findAll`, `findByReporter` and `findOpenIssues`, `IssueRepository.findAll` and `findOpenIssues`, and `IssuePhotoService.getThumbnailUrl`. `IssueRepository.findByReporterId` still has a caller until B32 (#471).
7. `backend/src/test/kotlin/com/munserv/issues/api/IssueListPagingTest.kt` (new; class annotations of `IssuesApiContractTest`): insert 120 issues with JDBC in sector `…0002`, many with equal heat, and remove them in `@AfterEach`. For all three routes: the statements of a page of 1 and of 100 are equal in number, and `rowsRead` is at most the page plus 10. Walk the pages of 20 and see each issue once. A page of 999 answers the last page.

## Do not
- Do not add an index: 20,000 issues take 3 ms without one. Do not join the photos before the limit: that reads a photo for each issue of the sector.
- Do not change who may read a list, and do not add filters.
- Do not change `DashboardService`. Milestone M9 reworks it.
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
  title: The issue list and own issues still answer
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/listIssues
  probe:
    - {method: GET, path: "/api/v1/issues?sectorId=550e8400-e29b-41d4-a716-446655440001&limit=1", expect_status: 200, expect_body: ['"limit":1', totalItems, heat]}
    - {method: GET, path: "/api/v1/issues/mine?limit=100", expect_status: 200, expect_body: ['"limit":100', thumbnailUrl, "-thumb.jpg"]}
    - {method: GET, path: "/api/v1/issues?page=9999&limit=100", expect_status: 200, expect_body: ['"limit":100', items]}
  steps:
    - Read the three answers in the automatic evidence.
  expect: Each answer is 200 and holds issues, and the links of the small photos end in thumb.jpg.
  covers: [AC1, AC4]
- id: E2
  title: The portal shows the issue list with small photos
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin and open Issues.
  expect: The list opens at once, the hottest issue comes first, and issues with a photo show it.
  covers: [AC1, AC4]
- id: E3
  title: The heat report still answers
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getHeatReport
  probe:
    - {method: GET, path: "/api/v1/admin/reports/heat?sectorId=550e8400-e29b-41d4-a716-446655440001&limit=5", expect_status: 200, expect_body: [items, reportCount]}
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer is 200 and holds the hottest open issues.
  covers: [AC1]
```
