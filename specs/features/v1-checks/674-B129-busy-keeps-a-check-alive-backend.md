---
issue: 674
story: B129
title: "One ground admin who is busy does not end the check for the others"
platform: backend
status: pending
depends_on: [672]
touches: [backend/src/main/kotlin/com/munserv/verification, backend/src/main/kotlin/com/munserv/messages, domain/verification.md]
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

# B129 · One ground admin who is busy does not end the check for the others (Backend)

Read `domain/README.md`, `domain/verification.md` and `domain/message.md` first. This handoff is complete on its own.

**The owner has not answered yet whether this rule is right (question 1 in `spec.md` of this folder). The main session dispatches this story after the answer, or on the default, which is this text.**

Today any `cannot_verify` completes the verification, and FIX664B then dismisses the messages of all others. B127 (#672) brings `candidatesFor(issue)` and the lock on the issue in `requestVerification`; FIX664B brings `closeVerificationMessages(verification)`.

## Outcome
When everybody was asked and one person has no time, the others still can.

## Acceptance criteria
- [ ] AC1 On a verification that is assigned to nobody, the answer `cannot_verify` with the reason `busy` or `away` is kept as that person's own answer. The verification stays `pending` while somebody else who can be asked has not given such an answer to it.
- [ ] AC2 For that person it is over: their message is `actioned`, the verification is gone from their pending list and count, and a second answer gets `409`. The messages of the others stay open, and nobody gets a new one.
- [ ] AC3 When the last person who can be asked is `busy` or `away` too, the verification itself becomes `completed` with that answer.
- [ ] AC4 Every other answer completes the verification as before, and so does every answer to one that is assigned to a person.
- [ ] AC5 Two such answers at the same moment never leave a pending verification that nobody can answer.

## Contract
No route or DTO changes. `submitVerification` answers `200` with an `IssueVerificationResponse` as before. For an answer of AC1 it is the person's own entry: its own `id`, `status` `completed`, `result` `cannot_verify`, their `reason` and `note`, and the `requestedAt` of the verification. `GET /issues/{issueId}/verifications` lists these entries beside the pending one.

## How it is stored
No migration. Such an answer is one more row in `issue_verifications`: `completed`, not assigned, with the same `issue_id`, `verification_type` and `requested_at` as the pending row. The same `requested_at` ties it to that request. So a new request asks everybody again.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/verification/api/BusyKeepsCheckAliveTest.kt` (new; class annotations and clean-up of `VerificationRulesTest` from B127, not `@Transactional`). Three active ground admins, fresh issues, both types, all through the API.
   - One says `busy`, one `away`, and the third confirms: the issue becomes `confirmed`, and three entries are listed.
   - All three are busy: `completed` with the last answer, and the issue keeps its state.
   - A second answer by the same person; the unread counts of all three after each step; the reporter as a fourth ground admin does not count as somebody who is left.
   - `wrong_location`, and an assigned verification with `busy`: completed at once.
   - A new request after one `busy`: that person is asked again.
   - Two threads behind a `CountDownLatch`, with two people left: one entry of its own, and one completed verification.
2. `backend/src/main/kotlin/com/munserv/verification/domain/IssueVerification.kt`: `val VerificationReason.concernsThePerson` (`BUSY`, `AWAY`; a `when` without `else`) and `fun declinedBy(memberId, outcome, reason, note, photoId): IssueVerification`, which gives the extra row with a new id. Test: `IssueVerificationTest`.
3. `backend/src/main/kotlin/com/munserv/verification/repository/`: `findDecliners(verification): Set<MemberId>`, the `verified_by` of the rows tied to it. `findPendingForGroundAdmin` leaves out what the member declined, with a `NOT EXISTS` on the same tie. The count per sector takes those off too, next to `unassignedByReporter` in `SectorPendingCounts`. Tests: `IssueVerificationRepositoryTest`, `SectorPendingCountsTest`.
4. `backend/src/main/kotlin/com/munserv/messages/service/MessageService.kt`: `closeMessageOf(verificationId, memberId, outcome)`, which marks that one message `actioned` and leaves the others. Share the lookup with `closeVerificationMessages`. Test: `MessageServiceTest`.
5. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`, `submitVerification`: load the issue with `findByIdForUpdate` first, then the verification. A caller who has declined gets `Conflict("Verification already completed")`. For a reason that concerns the person, on a verification that is assigned to nobody: when somebody is left in `candidatesFor(issue)` without the decliners and without the caller, save the extra row, call `closeMessageOf`, and answer with that row. In every other case go on as before. Test: `VerificationServiceTest`.
6. `domain/verification.md`: take the "(story B129)" mark off the rule about `busy` and `away`.

## Do not
- Do not send the others a second message. They have the first one, and it still works.
- Do not treat `cannot_find`, `wrong_location` or `not_an_issue` like this. They say something about the place, and the next person would find the same.
- Do not pass an assigned verification on to everybody. An administrator chose that person, sees the answer on the page of the issue, and chooses again.
- Do not add a status, an enum value or a table.
- Do not change the phone. It sends the same answer, and B127 and FIX664B already make its list and message right.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin or http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin, and paste the `accessToken` under Authorize.

```yaml
- id: E1
  title: Sipho is busy, and Thandi can still check
  as: ground_admin
  services: [db, backend, web]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Log in at http://localhost:3000/ground-admins as the sector admin, and invite Thandi Nkosi.
    - 'Log in as {"email": "thandi.nkosi@example.com", "password": "Member456"}. Copy the id of the newest message at http://localhost:8080/swagger-ui/index.html#/Messages/listMessages.'
    - 'At http://localhost:8080/swagger-ui/index.html#/Messages/performMessageAction send {"action": "accept"} for that message.'
    - 'As {"email": "admin@ward42.example.com", "password": "admin123"}, send {"type": "existence"} at http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification for issue 550e8400-e29b-41d4-a716-446655440103. Copy the id in the answer.'
    - 'As {"email": "sipho.dlamini@example.com", "password": "Ground456"}, open the address above for that issue and send {"verificationId": "<id>", "result": "cannot_verify", "reason": "busy"}.'
    - Open http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications as Sipho, and then as Thandi.
  expect: Sipho's list no longer holds that issue, and Thandi's list still does.
  covers: [AC1, AC2]
- id: E2
  title: When nobody has time, the check ends
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification
  steps:
    - Do E1 first, and stay logged in as Thandi.
    - 'Open the address above for the same issue and send {"verificationId": "<id>", "result": "cannot_verify", "reason": "away"}.'
    - Open http://localhost:8080/swagger-ui/index.html#/Verifications/listIssueVerifications for that issue.
  expect: The list shows one entry with busy and one with away, and none of this request is pending.
  covers: [AC3]
- id: E3
  title: A wrong place ends the check at once
  as: ground_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification
  steps:
    - Ask for a check of the same issue again as the administrator, as in E1, and copy the new id.
    - 'As Sipho, send {"verificationId": "<id>", "result": "cannot_verify", "reason": "wrong_location"} for that issue.'
    - Open http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications as Thandi.
  expect: Thandi's list no longer holds that issue.
  covers: [AC4]
```
