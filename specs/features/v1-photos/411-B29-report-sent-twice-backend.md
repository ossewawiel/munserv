---
issue: 411
story: B29
title: "A report that is sent twice makes one issue"
platform: backend
status: completed
depends_on: [257]
touches: [backend/src/main/kotlin/com/munserv/issues, specs/contracts, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/issues/api/IssueController.kt
  - backend/src/main/kotlin/com/munserv/issues/api/IssueRequest.kt
  - backend/src/main/kotlin/com/munserv/issues/repository/IssueRepository.kt
  - backend/src/main/kotlin/com/munserv/issues/repository/JpaIssueRepository.kt
  - backend/src/main/kotlin/com/munserv/issues/service/CreateIssueCommand.kt
  - backend/src/main/kotlin/com/munserv/issues/service/IssueResult.kt
  - backend/src/main/kotlin/com/munserv/issues/service/IssueService.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/test/kotlin/com/munserv/issues/api/ReportSentTwiceTest.kt
  - backend/src/test/kotlin/com/munserv/issues/service/IssueServiceTest.kt
  - specs/contracts/openapi.json
  - domain/issue.md
tests_added:
  - backend/src/test/kotlin/com/munserv/issues/api/ReportSentTwiceTest.kt
  - backend/src/test/kotlin/com/munserv/issues/service/IssueServiceTest.kt
---

# B29 · A report that is sent twice makes one issue (Backend)

Read `domain/README.md`, `domain/issue.md` and `domain/queued-report.md` first. This handoff is complete on its own.

`depends_on` 257 adds the sector rule to the same function. #380 may have removed `reporterId` from the answers; leave that as it is. Without this story, a report whose answer got lost comes back as a second issue, and its photos then hang on two issues.

## Outcome
A phone that lost the answer to a report can send it again, and gets the issue it already made.

## Acceptance criteria
- [ ] AC1 A report with an `id` that the server does not know answers `201`, and the issue has that id.
- [ ] AC2 The same member who sends the same `id` again gets `200` with the first issue, its photo links and its history. There is still one issue and one history entry. A changed type or description in the repeat changes nothing.
- [ ] AC3 Two reports with the same `id` at the same moment leave one issue and one history entry. One gets `201` and the other `200`.
- [ ] AC4 An `id` that belongs to another member's issue gets `409` with the code `CONFLICT`. The answer holds nothing of that issue, and nothing changes.
- [ ] AC5 An `id` that is not a UUID gets `400` with the code `VALIDATION_ERROR`. A report without an `id` works as before.
- [ ] AC6 `openapi.json` lists the field, `200` and `409` on `createIssue`.

## Contract
`POST /api/v1/issues` (`createIssue`). `CreateIssueRequest` gains one optional field; the required fields stay `sectorId` and `type`:
```json
{"id": {"type": ["null", "string"], "description": "Id the app gave the report. Sending the same id again returns the issue that it already made.", "pattern": "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"}}
```
`201` and `200` both answer with `IssueDetailResponse`. `409`: `{"error": {"code": "CONFLICT", "message": "This report id is already in use"}}`.

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/issues/service/IssueServiceTest.kt`, in `CreateIssue`: a new id is saved with that id; a known id of the same reporter returns `AlreadyReported` and saves nothing; it does so even when the member has moved to another sector since; a known id of another reporter returns `IdTaken` and saves nothing; a lost insert writes no history entry and returns `AlreadyReported`.
2. `backend/src/test/kotlin/com/munserv/issues/api/ReportSentTwiceTest.kt` (new; class annotations and clean-up of `CreateIssueSectorTest`, not `@Transactional`). One test for each of AC1 to AC5, with the count of `issues` and `issue_state_history` before and after. For AC3, send two calls from two threads behind a `CountDownLatch`, and assert the two statuses as a set. For AC4, assert that the body has only `error`.
3. `CreateIssueCommand.kt`: add `val id: IssueId?`. `IssueResult.kt`: add `AlreadyReported(issue)` and `IdTaken(id)`. Several exhaustive `when` blocks use `IssueResult`; send the two new results to each one's "should never occur" branch.
4. `IssueRepository.kt` and `JpaIssueRepository.kt`: add `fun insertIfAbsent(issue: Issue): Boolean`, a native `INSERT ... ON CONFLICT (id) DO NOTHING` with `@Modifying`. `location` is `ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography`; `type` and `state` need a cast to the database enums (`V002`, `V008` and `IssueEntity` show the names). `save` stays for updates.
5. `IssueService.create`, in this order:
   1. With an id: `findById`. Same reporter: `AlreadyReported`. Another reporter: `IdTaken`. This comes before the sector rule of #257, because a repeat only confirms what the server already accepted.
   2. The sector rule, as #257 left it.
   3. `insertIfAbsent`. False: read the row again and answer as in 1. True: write the history entry.
6. `IssueRequest.kt`: add `val id: String? = null` with the `@Pattern` of `sectorId` and `@field:Schema`. `IssueController.createIssue`: map `AlreadyReported` to `200` with `toDetailResponse(photoService.getPhotoUrls(id), history)`, the way `getIssue` builds it, and `IdTaken` to `409`. Add both `ApiResponse` entries; the `200` names the `IssueDetailResponse` schema.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
8. `specs/contracts/api.md`: a section `## Sending again` (it may exist): the client may give an id, and the same id returns the first result with `200`. `domain/issue.md`, invariants: `- The app gives each report the id of its issue. The same id sent again is the same issue.`

## Do not
- Do not treat this as a duplicate report. `reportCount` and heat stay as they are; a duplicate is another member's report (`domain/issue.md`).
- Do not update the first issue from the repeat.
- Do not catch the database's duplicate key error. It ends the transaction; `ON CONFLICT` does not.
- Do not use an `Idempotency-Key` header. The app needs the issue's id before it has an answer, because the photos follow.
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
  title: The same report sent twice makes one issue
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  steps:
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and send {"email": "john.doe@example.com", "password": "member123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - 'Open the link above and send {"id": "22222222-3333-4444-8555-666666666666", "type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.135, "longitude": 27.98}.'
    - Change pothole to water_leak, then press Execute again.
  expect: The second answer is 200, has the same id, and still says pothole.
  covers: [AC1, AC2]
- id: E2
  title: A report id that is not an id is refused
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  probe:
    method: POST
    path: /api/v1/issues
    body: {id: abc, type: pothole, sectorId: 550e8400-e29b-41d4-a716-446655440001, latitude: -26.135, longitude: 27.98}
    expect_status: 400
    expect_body: VALIDATION_ERROR
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer is 400 with the code VALIDATION_ERROR.
  covers: [AC5]
- id: E3
  title: The interface page lists the new field and answers
  as: none
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  steps:
    - Open the link and look at the request fields.
    - Look at the list of answers.
  expect: The request has an optional id, and the answers include 200 and 409.
  covers: [AC6]
```
