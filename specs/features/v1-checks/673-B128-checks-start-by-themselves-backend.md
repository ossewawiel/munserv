---
issue: 673
story: B128
title: "A new report and a finished repair ask for a check by themselves"
platform: backend
status: pending
depends_on: [672, 411, 663]
touches: [backend/src/main/kotlin/com/munserv/verification, backend/src/main/kotlin/com/munserv/issues, backend/src/main/resources/application.yml, domain/verification.md, domain/language.yaml]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# B128 · A new report and a finished repair ask for a check by themselves (Backend)

Read `domain/README.md`, `domain/verification.md` (When one starts) and `domain/sector.md` first. This handoff is complete on its own.

B127 (#672) brings `candidatesFor(issue)`, the people who can be asked, and the event `IssueStateChanged`. B29 (#411) makes `IssueService.create` answer a repeated report without a new row. `VerificationService.triggerAutoVerification` exists, has no caller, and looks at neither the people nor a pending verification: this story replaces it.

## Outcome
A ground admin hears about a new issue, and about a repair that is said to be done, without an administrator who thinks of it.

## Acceptance criteria
- [ ] AC1 A new report in a sector whose mode for new issues is `all_notified`, `nearest_auto` or `first_come` starts one pending, unassigned `existence` verification, with one `verify_new_issue` message for each person who can be asked, and for nobody else.
- [ ] AC2 Each change to `fixed`, by the state route, by an override or by a support grant, starts one of the type `fix` with `verify_fix` messages in the same way, by the sector's mode for fixes. That holds again when an issue is fixed a second time.
- [ ] AC3 In the mode `admin_assigns` nothing starts, and no ground admin gets a message.
- [ ] AC4 Nothing starts when nobody can be asked, when one of the same type is pending, or when the issue has left the state in the meantime. A report that is sent twice starts one.
- [ ] AC5 The report or the change is stored and answered first, and does not wait. When the start fails, both stay, no verification without its messages is left, and one line in the log names the issue's id and the error, and no person.

## Contract
None. No route or DTO changes. A caller sees more: a pending verification a moment after a report, in `GET /issues/{issueId}/verifications` and `GET /members/me/pending-verifications`.

## Steps
Write step 1 first and see it fail: no row appears.
1. `backend/src/test/kotlin/com/munserv/verification/api/VerificationStartsByItselfTest.kt` (new; class annotations and clean-up of `VerificationRulesTest`, not `@Transactional`). Report through `POST /issues` as a fresh member. Restore the `sector_settings` row in `@AfterEach`.
   - Each of the four modes for a new report, with two active ground admins, one `on_hold` and one of sector `…0002`. Compare the whole set of recipients.
   - `fixed` by `PATCH`, by the chief's override and by a support grant; then `reopened`, and to `fixed` once more. The two modes differ, so that a mix-up shows.
   - No ground admin; the only one is the reporter; the same report twice; a refused report; a refused move to `fixed`.
   - A failure: a spied `MessageService` throws on `createMessage`. The report answers `201`, the issue is there, and no verification row is.
2. `backend/src/main/kotlin/com/munserv/issues/domain/IssueReported.kt` (new): `data class IssueReported(val issueId: IssueId)`. `issues/service/IssueService.kt`, `create`: publish it directly after the first history entry, so only for a new row. Test: `IssueServiceTest`: one event for a new report, none for a repeated or a refused one.
3. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`: replace `triggerAutoVerification` with `startByItself(issueId: IssueId, type: VerificationType)`, `@Transactional(propagation = Propagation.REQUIRES_NEW)`. In this order: load the issue with `findByIdForUpdate`; stop unless its state fits the type; read the mode; stop for `ADMIN_ASSIGNS`; stop when one of this type is pending; stop without candidates; save and notify. The three other modes share one branch. When `Issue.merge` exists (#532), a merged report starts nothing. Test: `VerificationServiceTest`: one case per stop, with nothing saved and nothing sent.
4. `backend/src/main/kotlin/com/munserv/verification/service/VerificationStarter.kt` (new):
   - Two methods with `@TransactionalEventListener(phase = AFTER_COMMIT)`: `IssueReported` starts `EXISTENCE`, and `IssueStateChanged` with `to == Fixed` starts `FIX`.
   - Each hands the call to one worker thread of its own, `verification-start`, and catches and logs what goes wrong around the call. One thread, so that a burst of reports never takes more than one extra database connection. On shutdown it finishes what waits, for at most 10 seconds.
   - With `munserv.verification.start-in-background: false` it calls directly. `application.yml` sets `true` and `application-test.yml` `false`, so that no test races with the thread.
   - Test: `VerificationStarterTest`: a service that throws reaches nobody; a service that blocks does not hold the caller when the setting is `true`; a change to another state calls nothing.
5. Older tests that count verifications or messages after a report or a fix, in a sector with an active ground admin: take the new rows into account, or clean up by issue.
6. `domain/language.yaml`, `verification`: add `com.munserv.verification.service.VerificationStarter`. The rule itself is in `domain/verification.md` already: take the "(story B128)" mark off.

## Do not
- Do not start it inside the transaction of the report. A failed insert there would undo the report.
- Do not use `@Async` without an executor of its own, and do not define an `Executor` bean: the bean would replace Spring's own for every other `@Async`.
- Do not work out who is nearest. The pod does not know where a ground admin is, and `nearest_auto` asks everybody in v1.
- Do not store a waiting row for `admin_assigns`. An unassigned pending verification means that everybody was asked. `issue_reported` (B71, #490) tells the administrator about the new issue.
- Do not send a push here. B83 (#502) sends each stored message.
- Do not start verifications for issues that were there before. An administrator can ask.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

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
  title: Sipho hears about a new pothole and about its repair
  as: ground_admin
  services: [db, backend, web]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'At http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin send {"email": "thandi.nkosi@example.com", "password": "Member456"}, and paste the token under Authorize.'
    - 'At http://localhost:8080/swagger-ui/index.html#/Issues/createIssue send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1385, "longitude": 27.9849, "description": "Hole at the gate"}.'
    - Log in the same way as sipho.dlamini@example.com with Ground456, and open the address above.
    - Log in at http://localhost:3000/issues as the sector admin, and take that issue through Confirmed and In progress to Fixed.
    - Open the address above again as Sipho.
  expect: The hole at the gate is in the first list as existence, and in the second list as fix only.
  covers: [AC1, AC2]
- id: E2
  title: Where an administrator chooses, nobody is asked by itself
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/sector
  steps:
    - Log in as the sector chief, set the mode for new issues to Admin assigns Ground Admin, and save.
    - Report another pothole as Thandi, as in E1, with the text Hole at the school.
    - Open the list of E1 as Sipho.
    - Set the mode back to Notify all Ground Admins, and save.
  expect: Sipho's list does not hold the hole at the school.
  covers: [AC3]
- id: E3
  title: A report by the only ground admin starts nothing
  as: ground_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/listIssueVerifications
  steps:
    - Report a pothole as Sipho, as in E1, and copy its id.
    - Open the address above with that id.
  expect: The answer is 200 with an empty list.
  covers: [AC4]
```
