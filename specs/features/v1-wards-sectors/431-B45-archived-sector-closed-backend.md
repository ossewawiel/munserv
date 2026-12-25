---
issue: 431
story: B45
title: "An archived sector takes no new members and no new reports"
platform: backend
status: pending
depends_on: [430, 257, 379, 411]
touches: [backend/src/main/kotlin/com/munserv/auth, backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/admin, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B45 · An archived sector takes no new members and no new reports (Backend)

Read `domain/README.md` and `domain/sector.md` (the table of what goes on in an archived sector) first. This handoff is complete on its own.

`depends_on`: 257 and 411 change `IssueService.create`, and 379 changes `RegistrationService.approveMember`. Read what they left before you write.

## Outcome
An archived sector takes no new members and no new reports, and everybody in it can finish what is open.

## Acceptance criteria
- [ ] AC1 Registering in an archived or unknown sector gets `400` with the code `invalid_sector`, on both registration routes, and no member is stored.
- [ ] AC2 Approving a pending member of an archived sector gets `409` and sends no mail. Rejecting one still works.
- [ ] AC3 A member of an archived sector who reports gets `409` with a message that says the sector no longer takes reports. No issue is stored. A report that the server already accepted still answers `200` when it is sent again.
- [ ] AC4 Members of an archived sector can still log in, read issues and verify. Administrators can still change the state of its issues.
- [ ] AC5 `openapi.json` lists the new answers.

## Contract
No request changes. New answers:
- `POST /auth/register/web` and `POST /auth/complete-registration`: `400` `{"code": "invalid_sector", "message": "…"}`, the flat shape that both use today.
- `POST /admin/members/{memberId}/approve`: `409`, in the shape of the other refusals of that operation, with the code `sector_archived`.
- `POST /issues`: `409` `{"error": {"code": "CONFLICT", "message": "Your sector no longer takes reports"}}`. The app shows this message to the member.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/sectors/api/ArchivedSectorTest.kt` (new; the class annotations and the mock mail sender of `WebRegistrationApiContractTest`, not `@Transactional`). Set `sectors.archived_at` of `…0001` with JDBC, and put it back to null in `@AfterEach`. One test per criterion. For each refusal, count the rows and the mails before and after. AC3: a report that was accepted before the archiving and is sent again with the same `id` answers `200`. AC4: member login, reading an issue, answering a verification and a change of state.
2. `auth/service/RegistrationService.kt`: `registerMember` treats an archived sector as `InvalidSector`. `approveMember` returns the new `RegistrationResult.SectorArchived`, after the check of the caller's area and before a password is made. `rejectMember` does not change. Tests: `RegistrationServiceTest`.
3. `auth/service/AuthService.kt`, `completeRegistration`: today it checks only the form of the sector's id. Return `InvalidSectorId` for an unknown or archived sector. Test: `AuthServiceTest`.
4. `admin/api/AdminController.kt`, `approveMember`: map `SectorArchived` to `409`. Send it to the "should never occur" branch of the other `when` blocks.
5. `issues/service/IssueService.kt`, `create`: after the repeat of a known `id` and after the rule about the member's own sector, return the new `IssueResult.SectorArchived`. `IssueController.createIssue` maps it to `409`. Test: `IssueServiceTest`, and that a repeat passes.
6. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not refuse photos, verifications, changes of state or ground admin work in an archived sector. They finish what is open.
- Do not suspend or move the members. An administrator can bring the sector back.
- Do not check the archiving in the controller.
- Do not change the app. It shows the server's message for a refused report (M26, #419).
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
  title: Nobody can register in an archived sector, or report there
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "UPDATE sectors SET archived_at = now() WHERE id = ''550e8400-e29b-41d4-a716-446655440001''"`'
    - 'Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and send {"email": "john.doe@example.com", "password": "member123"}.'
    - Copy the accessToken, press Authorize, paste it, then close.
    - 'Open the link above and send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.135, "longitude": 27.98}.'
  expect: The login works, and the report is refused with 409 and the words "Your sector no longer takes reports".
  covers: [AC3]
- id: E2
  title: The registration form does not offer the archived sector
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/register
  steps:
    - Open the list of sectors in the form.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "UPDATE sectors SET archived_at = NULL WHERE id = ''550e8400-e29b-41d4-a716-446655440001''"`'
    - Load the page again and open the list once more.
  expect: Northcliff is missing from the first list, and shows in the second.
  covers: [AC1]
```
