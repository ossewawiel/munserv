---
issue: 380
story: FIX380B
title: "Only admins receive the reporter's id"
platform: backend
status: completed
depends_on: [254, 701]
touches: [backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/photos, backend/src/main/kotlin/com/munserv/shared/security, specs/contracts/openapi.json, specs/contracts/types.md, domain/issue.md]
ui: false
user_facing: true
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/issues/api/IssueController.kt
  - backend/src/main/kotlin/com/munserv/issues/api/IssueResponse.kt
  - backend/src/main/kotlin/com/munserv/photos/api/PhotoController.kt
  - backend/src/main/kotlin/com/munserv/shared/security/AdminActor.kt
  - backend/src/test/kotlin/com/munserv/issues/api/IssueReporterVisibilityTest.kt
  - backend/src/test/kotlin/com/munserv/issues/api/IssuesApiContractTest.kt
  - backend/src/test/kotlin/com/munserv/integration/scenarios/IssueReportingScenarioTest.kt
  - specs/contracts/openapi.json
  - specs/contracts/types.md
  - domain/issue.md
tests_added:
  - backend/src/test/kotlin/com/munserv/issues/api/IssueReporterVisibilityTest.kt
---

# #380 · Only admins receive the reporter's id (Backend)

Read `domain/README.md`, `domain/issue.md` and `domain/member.md` first. This handoff is complete on its own. The evidence is in `379-sector-scope-reporter-and-inbox-investigation.md`; read it only if a step surprises you.

`FIX380M` must be on master first. An app built before it cannot parse an issue without `reporterId`, and its issue detail screen shows an error. This PR writes `Closes #380`, and its body says: "Rebuild the app on every test phone before you update the stack it talks to." `depends_on` 254 is a file overlap in `IssueController` and `PhotoController`.

## Outcome
A member can no longer see who reported an issue; today every issue detail carries the reporter's member id.

## Acceptance criteria
- [ ] AC1 `GET /issues/{id}` with a member token has no `reporterId` key. This holds for a neighbour, a member of another sector, a ground admin and the reporter.
- [ ] AC2 `GET /issues/{id}` with an admin token of any of the six roles, or with an active support grant, has `reporterId`. `PATCH /issues/{id}/state` keeps it.
- [ ] AC3 `POST /issues` answers `201` without `reporterId`. `GET /issues/mine` still returns the member's own issues.
- [ ] AC4 `openapi.json` shows `reporterId` as a string or null.

## Contract
`IssueDetailResponse.reporterId` changes from `string` to `string | null`. The backend leaves out null fields (`default-property-inclusion: non_null`), so a member sees no key. No other field, path or status code changes. The web type `Issue.reporterId` stays a string: only admins use the portal.

## Steps
Write step 1 first and see the member cases fail because the key is there.
1. `backend/src/test/kotlin/com/munserv/issues/api/IssueReporterVisibilityTest.kt` (new; same class annotations and grant helper as `IssueAdminEndpointsAccessTest`). Create the issue as member `…0010`.
   - `` `should leave out reporterId when a member reads an issue` ``: a neighbour, a member of sector `…0002`, an active ground admin and the reporter. Assert `jsonPath("$.reporterId") { doesNotExist() }`, and that the raw body does not hold the reporter's id anywhere.
   - `` `should send reporterId when an admin reads an issue` ``, parameterised over the six admin ids, and `` `should send reporterId when a support grant reads an issue` ``.
   - `` `should leave out reporterId when a member creates an issue` ``.
   - `` `should send reporterId when an admin changes the state` ``.
2. `backend/src/main/kotlin/com/munserv/shared/security/AdminActor.kt` (from #254): add `fun Authentication?.isAdmin(): Boolean`, true for the authority `ROLE_ADMIN` or `JwtAuthenticationFilter.SUPPORT_GRANT_AUTHORITY`. `PhotoController.kt` has the same set as a private `ADMIN_AUTHORITIES`: delete it there and call `isAdmin()`.
3. `backend/src/main/kotlin/com/munserv/issues/api/IssueResponse.kt`: make `IssueDetailResponse.reporterId` a `String?`. `toDetailResponse` gets a last parameter `showReporter: Boolean = false`, and sends the id only when it is true. The default hides it, so a new caller cannot leak it by accident.
4. `backend/src/main/kotlin/com/munserv/issues/api/IssueController.kt`: `getIssue` takes `@Parameter(hidden = true) authentication: Authentication?` and passes `showReporter = authentication.isAdmin()`. `updateIssueState` passes `true`. `createIssue` passes nothing.
5. Three tests expect the field with a member token. In `IssuesApiContractTest`, `` `GET api-v1-issues-id should return issue details` `` and `` `issue detail response should match mock API contract format` ``, and in `IssueReportingScenarioTest`, step 5: expect that it is absent.
6. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. The diff holds one line, the type of `reporterId`.
7. `specs/contracts/types.md`, Issue: `reporterId` becomes `MemberId?`, "Admins only; left out for members". `domain/issue.md`, last invariant: "Reporter identity is visible to admins only: the API leaves `reporterId` out for every member, the reporter included."

## Do not
- Do not decide with `toAdminActor()`. A member token has a UUID subject too, so it gives an `Administrator`.
- Do not send the reporter their own id, and do not add an `isMine` field. No client reads either; `GET /issues/mine` answers that question.
- Do not limit the id to admins of the issue's area. `GET /issues/{id}` has no area rule, and the domain says "admins".
- Do not change `infrastructure/mock-api`, the web type, or `changedBy` in the state history.
- Do not remove `reporter_id` from the domain class or the database. Photo rights and `GET /issues/mine` need it.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Run `python3 scripts/dev-seed.py` once before the checks. John Doe reported the issue that all three checks open.

```yaml
- id: E1
  title: A neighbour does not see who reported an issue
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/getIssue
  steps:
    - Get Thandi's token at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.
    - Execute getIssue with the id 550e8400-e29b-41d4-a716-446655440100.
    - Search the answer for the word reporterId.
  expect: The answer is 200 and shows the pothole, and the word reporterId is not in it.
  covers: [AC1]
- id: E2
  title: An admin still sees who reported an issue
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/getIssue
  probe: {method: GET, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100, expect_status: 200, expect_body: [reporterId, 550e8400-e29b-41d4-a716-446655440010]}
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer holds reporterId with the id of John Doe.
  covers: [AC2]
- id: E3
  title: A member reports an issue and finds it in their own list
  as: member
  services: [db, backend, mobile]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/listMyIssues
  steps:
    - Install an app built from this branch and log in as John Doe.
    - Report a pothole with one photo.
    - Open My Reports and tap the new report.
  expect: The new report is in the list, and its detail screen opens without an error.
  covers: [AC3]
```
