---
issue: 533
story: B94
title: "A merged report counts nowhere and leads to its main issue"
platform: backend
status: pending
depends_on: [529, 532, 399, 470, 472]
touches: [backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/photos, specs/contracts/openapi.json]
ui: false
user_facing: true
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

# B94 · A merged report counts nowhere and leads to its main issue (Backend)

Read `domain/README.md`, `domain/issue.md` (Merging a duplicate) and `domain/photo.md` first. This handoff is complete on its own.

B93 (#532) marks a merged report with `merged_into_id`. Until this story it still stands in every list. The app needs no change: it takes the id of an issue from the answer, and shows as many photos as it gets.

## Outcome
Everybody sees one issue, whichever report they came from.

## Acceptance criteria
- [ ] AC1 A merged report is not in `GET /issues`, not on the map, not in the heat report, and in no figure of a dashboard or a monthly report.
- [ ] AC2 `GET /issues/{id}` with the id of a merged report answers `200` with the main issue. A report that the app sends again with the same id gets the same answer.
- [ ] AC3 `GET /issues/mine` shows the main issue in place of the merged report, once, also when the member reported both.
- [ ] AC4 The main issue shows its own photos first and then those of its merged reports, on the issue and in `GET /issues/{id}/photos`. The photo check compares each photo with the report it came with. A photo that the app sends later to the merged report is stored, and shows on the main issue.
- [ ] AC5 Administrators get `mergedReports` on the main issue, oldest first. Members do not get the field.

## Contract
No new route. `IssueDetailResponse` gains one field, for administrators and only when there are merged reports:
```json
{"mergedReports": [{"id": "…", "description": "Hole near the school", "createdAt": "2026-12-20T08:00:00Z"}]}
```
`description` is left out when there is none. The `id` in the answer of `GET /issues/{id}` is the main issue's, so it can differ from the id in the path; say so in the description of the operation.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/issues/api/MergedReportTest.kt` (new; set up as `MergeIssueTest`). Merge through the API, and one test per criterion:
   - AC1 asks every route of the list, for the pod, the ward and the sector, before and after. An issue that was fixed this month, reopened and then merged leaves the count too.
   - AC3 with a member who reported only the merged one, one who reported both, and paging: the total is right.
   - AC4 with a photo on each side, one uploaded after the merge as its reporter, and an upload of the merged report's photo 1 km from its own place and 5 m from the main issue: `differs`.
   - AC5 as an administrator, a support grant, the reporter and another member.
2. `issues/repository/IssueCountRepository.kt`: `COUNTED_ISSUE` becomes `i.deleted_at IS NULL AND i.merged_into_id IS NULL`. `pod/repository/PodDashboardRepository.kt` has its own queries: use the same text there.
3. `issues/repository/IssueListRepository.kt` (from B31, #470): the same condition in `count`, `find` and `findOnMap`. Keep the words `deleted_at IS NULL`; the index of the map needs them. The filter by reporter becomes `i.id IN (SELECT COALESCE(merged_into_id, id) FROM issues WHERE reporter_id = :reporterId AND deleted_at IS NULL)`. Test: `IssueListRepositoryTest`.
4. `issues/service/IssueService.kt`: `findShown(id)` answers the issue, or its main issue when it is merged. One step is enough: a merge moves older reports along. `IssueController.getIssue` and the `AlreadyReported` branch of `createIssue` use it, and read photos and history with the id of the result.
5. `photos/repository/IssuePhotoRepository.kt`: `findShownOn(issueId)`, the photos of the issue and of its merged reports, ordered by own first, then the report's `created_at`, then `sort_order`. `IssuePhotoService.getPhotoUrls`, `getPhotosForIssue` and `getPhotosWithChecks` (B20, #399) use it; the check takes place and time from the photo's own report. Upload, `getNextSortOrder` and the limit of photos stay with the report. Test: `IssuePhotoServiceTest`.
6. `issues/api/IssueResponse.kt`: `mergedReports`, filled only for `isAdmin()`, the way #380 hides the reporter. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
7. `specs/contracts/api.md`: a short section `## Merged reports` with AC2, AC3 and the field.

## Do not
- Do not answer with a redirect or a `404` for a merged id. Old messages and phones hold it.
- Do not move or copy photos. Retention, erasure and the photo check need to know whose report they came with.
- Do not send the reporter's name or id in `mergedReports`.
- Do not repeat the condition by hand in a query. One text, used everywhere.
- Do not change `issueCount` of a member. It counts what the member sent.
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
  title: Thandi opens her merged report and sees the main issue
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/getIssue
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin with {"email": "thandi.nkosi@example.com", "password": "Member456"} and paste the token under Authorize.'
    - 'At http://localhost:8080/swagger-ui/index.html#/Issues/createIssue send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1381, "longitude": 27.9846, "description": "Hole near the school"}. Copy the id.'
    - At http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto send any photo of yours with the copied id.
    - Take a token for the sector admin in a second browser window, and paste it under Authorize there.
    - 'In that window, open http://localhost:8080/swagger-ui/index.html#/Issues/mergeIssue with the copied id and send {"mainIssueId": "550e8400-e29b-41d4-a716-446655440100"}.'
    - As Thandi, open the address above with the copied id.
    - Then run http://localhost:8080/swagger-ui/index.html#/Issues/listMyIssues.
  expect: Both answers show the main pothole once. The first has two photos, John's before Thandi's, and no mergedReports.
  covers: [AC2, AC3, AC4]
- id: E2
  title: The portal shows one issue less
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Do E1 first, then log in as the sector admin and open Issues.
  expect: There is one pothole at that place, not two.
  covers: [AC1]
- id: E3
  title: The administrator sees which reports were merged
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/getIssue
  steps:
    - Do E1 first.
    - As the sector admin, open the address above with the id 550e8400-e29b-41d4-a716-446655440100.
  expect: The answer has mergedReports with Hole near the school, and names no member there.
  covers: [AC5]
```
