---
issue: 532
story: B93
title: "A sector admin can merge a duplicate report into the main issue"
platform: backend
status: pending
depends_on: [254, 255, 258, 411]
touches: [backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/verification, backend/src/main/resources/db/migration, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC7]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B93 · A sector admin can merge a duplicate report into the main issue (Backend)

Read `domain/README.md`, `domain/issue.md` (Merging a duplicate), `domain/heat.md` and `domain/verification.md` first. This handoff is complete on its own.

Nothing raises `reportCount` today: `IssueService.incrementReportCount`, `updateHeat` and `calculateHeat` have no caller. B94 (#533) takes the merged report out of the lists, B95 (#534) sends its member the messages, and B96 (#535) covers erasure and retention.

## Outcome
Two reports of one pothole become one issue with the count and heat of both.

## Acceptance criteria
- [ ] AC1 A sector admin or higher merges a report into a main issue and gets the main issue back. Its `reportCount` rises by the number of members it did not have yet, and its heat by 5 for each of them, to at most 100.
- [ ] AC2 A report by a member who is already in the main issue adds nothing. No merge lowers a count or a heat.
- [ ] AC3 The merged report keeps its state, and the merge writes no state history. Its pending verifications expire.
- [ ] AC4 The merge is refused, and nothing changes, when: both ids are the same (`400`), one does not exist (`404`), the report is outside the caller's area (`403`), or the two cannot be merged (`409` with the reason).
- [ ] AC5 On a merged report, a state change, an override and a request for a verification answer `409` with the reason `already_merged`.
- [ ] AC6 The same merge sent twice, also at the same moment, counts once and answers `200` both times.
- [ ] AC7 Reports that were merged into the report before belong to the new main issue afterwards.

## Contract
New: `POST /api/v1/issues/{id}/merge`, operation `mergeIssue`, tag `Issues`. `{id}` is the report that goes; the body names the issue that stays: `{"mainIssueId": "…"}`. `200` answers `IssueDetailResponse` of the main issue. `409`:
```json
{"error": {"code": "CONFLICT", "message": "The two issues are in different sectors", "details": {"reason": "other_sector"}}}
```
Reasons, checked in this order: `already_merged` (the report is merged into another issue), `main_is_merged`, `other_sector`, `not_open` (one of the two). The three routes of AC5 get the same `409`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/issues/api/MergeIssueTest.kt` (new; class annotations and clean-up of `CreateIssueSectorTest` of #257, not `@Transactional`). One test per criterion, through the API, and a snapshot of issues, history and verifications for each refusal. Heat 98 becomes 100. A seed issue with heat 75 and count 3 becomes 80 and 4. For AC6, two threads behind a `CountDownLatch`, and two merges in opposite directions: one wins, none hangs.
2. A migration with the next free number on master, `V0NN__add_issue_merge.sql`, on `issues`: `merged_into_id UUID NULL REFERENCES issues(id) ON DELETE RESTRICT`, `merged_at TIMESTAMPTZ NULL`, `merged_by UUID NULL REFERENCES admins(id) ON DELETE SET NULL`; checks that a report is not merged into itself, and that id and time are set together; an index on `merged_into_id WHERE merged_into_id IS NOT NULL`; a comment on each column. `merged_by` is null for a support grant, whose act is in the audit log. The rollback goes in a comment.
3. `issues/domain/Issue.kt`: `val merge: IssueMerge? = null` with `IssueMerge(into: IssueId, at: Instant, by: AdminId?)`. `IssueEntity`: map it both ways, because `save` writes the whole row. `issues/domain/MergeRule.kt` (new, pure): `fun merge(report, main, membersOfReport, membersOfMain): MergeOutcome` gives the new main issue or the reason. `added = max(0, report.reportCount - members in both)`. Test: `MergeRuleTest`.
4. `issues/repository`: `findReporterIds(issueId)`, the issue's own reporter and those of its merged reports; `moveMergedReports(from, to)`.
5. `issues/service/IssueMergeService.kt` (new, `@Transactional`; `IssueRepository`, `SectorScopeService`, `VerificationService`, `Clock`): lock both rows with `findByIdForUpdate`, the smaller id first, so that two merges cannot wait for each other. Then the area, the rule, both saves, `moveMergedReports` and the verifications. A report that is already merged into this main issue answers `Success`.
6. `verification/service/VerificationService.kt`: pull the "expire all pending of this issue" out of `adminOverrideState` into `expirePendingFor(issueId)` and use it in both places. When B127 (#672) is on master, the override has no such part any more: write `expirePendingFor` on `expireAll`, for the merge alone. `requestVerification` refuses a merged report, and so does `startByItself` when B128 (#673) is there. `issues/service/IssueService.kt`: the private function of #255 refuses one with the new result `IssueResult.Merged`. Give every exhaustive `when` its branch.
7. `issues/api/IssueMergeController.kt` (new, `@RequireRole(AdminRole.SECTOR_ADMIN)`) and the `409` on the three routes. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
8. Delete `incrementReportCount`, `updateHeat`, `calculateHeat` and their tests. `domain/heat.md`, `domain/issue.md`, `domain/language.yaml`: the names `IssueMerge` and `MergeRule`.

## Do not
- Do not add an issue state, and do not set the report to `rejected`. The reports of M10 count rejections.
- Do not recalculate the main issue's heat from the formula. The demo issues have more heat than it gives, and would drop.
- Do not delete the merged report, and do not move its photos. B94 (#533) shows them from where they are.
- Do not search for duplicates here. The administrator chooses; a hint belongs to M11.
- Do not build an undo.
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
  title: Thandi reported John's pothole twice
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/mergeIssue
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin with {"email": "thandi.nkosi@example.com", "password": "Member456"} and paste the token under Authorize.'
    - 'At http://localhost:8080/swagger-ui/index.html#/Issues/createIssue send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1381, "longitude": 27.9846} twice. Copy both ids.'
    - 'Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin with {"email": "admin@ward42.example.com", "password": "admin123"} and use that token instead.'
    - 'Open the address above with the first id and send {"mainIssueId": "550e8400-e29b-41d4-a716-446655440100"}.'
    - Do the same with the second id, and then once more with the second id.
  expect: All three answers are 200 with reportCount 4 and heat 80, up from 3 and 75.
  covers: [AC1, AC2, AC6]
- id: E2
  title: The merged report cannot change any more
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/updateIssueState
  steps:
    - 'Open the address above with the first id of E1 and send {"state": "confirmed"}.'
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select i.state, count(h.id) as history_rows from issues i join issue_state_history h on h.issue_id = i.id where i.merged_into_id is not null group by i.id"`'
  expect: The answer is 409 with already_merged, and each row of the table shows reported with 1 history row.
  covers: [AC3, AC5]
- id: E3
  title: Merges that make no sense are refused
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/mergeIssue
  probe:
    - {method: POST, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440101/merge, body: {mainIssueId: 550e8400-e29b-41d4-a716-446655440101}, expect_status: 400, expect_body: VALIDATION_ERROR}
    - {method: POST, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440101/merge, body: {mainIssueId: 550e8400-e29b-41d4-a716-446655440104}, expect_status: 409, expect_body: other_sector}
    - {method: POST, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440104/merge, body: {mainIssueId: 550e8400-e29b-41d4-a716-446655440101}, expect_status: 403, expect_body: FORBIDDEN}
  steps:
    - Merge the water leak on Doreen Road into itself, and then into the issue in Fairlands.
    - Merge the issue in Fairlands into the water leak.
  expect: The answers are 400, 409 with other_sector, and 403.
  covers: [AC4]
```
