---
issue: 257
story: FIX257
title: "A member can report an issue only in their own sector"
platform: backend
status: completed
depends_on: [254]
touches: [backend/src/main/kotlin/com/munserv/issues, specs/contracts/openapi.json]
ui: false
user_facing: true
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/issues/service/IssueService.kt
  - backend/src/main/kotlin/com/munserv/issues/api/IssueController.kt
  - backend/src/test/kotlin/com/munserv/issues/service/IssueServiceTest.kt
  - backend/src/test/kotlin/com/munserv/issues/api/CreateIssueSectorTest.kt
  - specs/contracts/openapi.json
tests_added:
  - CreateIssueSectorTest.should answer 403 and create nothing when a member reports in another sector
  - CreateIssueSectorTest.should answer 403 and create nothing when the caller has no member row
  - CreateIssueSectorTest.should answer 201 when a member reports in their own sector
  - IssueServiceTest.should return Unauthorized and save nothing when the sector is not the member's own
  - IssueServiceTest.should return Unauthorized and save nothing when the reporter is not a member
---

# #257 · A member reports only in their own sector (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/issue.md` first. This handoff is complete on its own. The evidence is in `254-issue-actors-and-records-investigation.md`; read it only if a step surprises you.

`depends_on` 254 is a file overlap: both stories edit `IssueService` and `IssueController`.

## Outcome
A member who sends another sector's id with a report gets `403` and no issue is created; today the issue is created in that sector.

## Acceptance criteria
- [ ] AC1 A member of sector `…0001` who posts an issue with `sectorId` `…0002` gets `403` `FORBIDDEN` with the message `You can only report issues in your own sector`. No `issues` row and no `issue_state_history` row is added.
- [ ] AC2 The same member gets `201` for sector `…0001`.
- [ ] AC3 A caller with no member row, such as an admin or a support grant, gets `403` `FORBIDDEN` and no row is added. Today an admin gets `500` from the foreign key on `reporter_id`.
- [ ] AC4 `specs/contracts/openapi.json` lists `403` on `createIssue`.

## Contract
`createIssue` gains a `403` response with the usual `{ error: { code, message } }` body. The request and the `201` body do not change. The mobile app always sends the member's own sector (`report_issue_page.dart:85`), so it never meets the new answer.

## Steps
Write step 1 first. Run it and see the refusal cases fail: `201` for the member, `500` for the admin.
1. `backend/src/test/kotlin/com/munserv/issues/api/CreateIssueSectorTest.kt` (new; same class annotations as `IssueAdminEndpointsAccessTest`, not `@Transactional`). Count `issues` and `issue_state_history` before and after each refused call.
   - `` `should answer 403 and create nothing when a member reports in another sector` ``: member `…0010`, sector `…0002`. Assert the code and the message.
   - `` `should answer 403 and create nothing when the caller has no member row` ``: admin `…0020`, sector `…0001`.
   - `` `should answer 201 when a member reports in their own sector` ``. Delete the created issue in `@AfterEach`.
2. `backend/src/test/kotlin/com/munserv/issues/service/IssueServiceTest.kt`: add a `memberService` mock to `setUp` that returns a member of `testSectorId`. In `CreateIssue` add `` `should return Unauthorized and save nothing when the sector is not the member's own` `` and `` `should return Unauthorized and save nothing when the reporter is not a member` ``. Both assert `verify(exactly = 0)` on both repositories.
3. `backend/src/main/kotlin/com/munserv/issues/service/IssueService.kt`: inject `com.munserv.members.service.MemberService`. At the start of `create`, load the reporter with `findById`. Return `IssueResult.Unauthorized("You can only report issues in your own sector")` when it is `MemberResult.NotFound`, or when `member.sectorId != command.sectorId`.
4. `backend/src/main/kotlin/com/munserv/issues/api/IssueController.kt`, `createIssue`: map `IssueResult.Unauthorized` to `403` `FORBIDDEN` with `result.reason`, the way `updateIssueState` does after #254. Add `ApiResponse(responseCode = "403", description = "The sector is not the member's own")`.
5. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not replace the caller's `sectorId` with the member's own without telling them. The rule is a refusal, and M2 needs the member to see the reason.
- Do not check the GPS point against the sector boundary. Boundaries are optional until M4 (`domain/sector.md`).
- Do not check the member's status; suspension belongs to M8.
- Do not change mobile, the request DTO or the seed data. Seed issue `…0104` keeps its reporter from another sector.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A report in another sector is refused
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  probe:
    method: POST
    path: /api/v1/issues
    body: {type: pothole, sectorId: 550e8400-e29b-41d4-a716-446655440002, latitude: -26.13, longitude: 28.02, description: Report in another sector}
    expect_status: 403
    expect_body: [FORBIDDEN, You can only report issues in your own sector]
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer is 403 and says you can only report issues in your own sector.
  covers: [AC1]
- id: E2
  title: A report in the own sector still works
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  probe:
    method: POST
    path: /api/v1/issues
    body: {type: pothole, sectorId: 550e8400-e29b-41d4-a716-446655440001, latitude: -26.135, longitude: 27.98, description: Report in the own sector}
    expect_status: 201
    expect_body: reported
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer is 201 and the new issue is in the reported state.
  covers: [AC2]
```
