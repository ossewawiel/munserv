---
issue: 534
story: B95
title: "Members of a merged report hear about the main issue"
platform: backend
status: pending
depends_on: [532, 490]
touches: [backend/src/main/kotlin/com/munserv/issues/service]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B95 · Members of a merged report hear about the main issue (Backend)

Read `domain/README.md`, `domain/issue.md` (Merging a duplicate) and `domain/message.md` first. This handoff is complete on its own.

B71 (#490) sends `issue_state_changed` to the member who reported an issue. B83 (#502) sends every stored message for a member by push, so this story needs no code for push.

## Outcome
Every member who reported the problem gets the news, not only the first.

## Acceptance criteria
- [ ] AC1 Each change of the main issue's state leaves one `issue_state_changed` for its own reporter and one for each member of its merged reports.
- [ ] AC2 A member with two of these reports gets one message. A member who was erased gets none.
- [ ] AC3 The message names the main issue and its new state, and no other member. A merge itself sends no message.
- [ ] AC4 A member whose report was merged first into one issue and then with it into another gets the messages of the last one.

## Contract
No route changes. The message keeps the shape of B71 (#490): `related_entity_id` is the main issue's id, and the metadata holds its state.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/issues/api/MergedReportMessagesTest.kt` (new; set up as `IssueMessagesTest` of #490). Report as three members, merge through the API, change the state, and compare the whole set of recipients and the number of messages of each.
   - One test for each criterion. For AC1 make the change in three ways: the state route, the override by a chief, and a ground admin's answer.
   - `` `should message nobody when a merge is made` ``.
   - `` `should message nobody when the change is refused` ``.
2. `backend/src/main/kotlin/com/munserv/issues/service/IssueService.kt`, in the private function of #255: take the recipients from `findReporterIds` (from B93 (#532)), leave out deleted members with one query, and call `createMessagesForRecipients`. Test: `IssueServiceTest`.
3. `domain/message.md`: take "(story B95)" out of the table.

## Do not
- Do not send a message about the merge. No exit asks for it, and the member finds the main issue in their list.
- Do not call push here. It hangs on the stored message.
- Do not write the id of the merged report into the message. The app opens the main issue.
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
  title: Thandi hears that John's pothole is confirmed
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Messages/listMessages
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin with {"email": "thandi.nkosi@example.com", "password": "Member456"} and paste the token under Authorize.'
    - 'At http://localhost:8080/swagger-ui/index.html#/Issues/createIssue send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1381, "longitude": 27.9846} twice. Copy both ids.'
    - Take a token for the sector admin in a second browser window, and paste it under Authorize there.
    - 'In that window, open http://localhost:8080/swagger-ui/index.html#/Issues/mergeIssue. Merge both ids with {"mainIssueId": "550e8400-e29b-41d4-a716-446655440100"}.'
    - 'Then open http://localhost:8080/swagger-ui/index.html#/Issues/updateIssueState with 550e8400-e29b-41d4-a716-446655440100 and send {"state": "confirmed"}.'
    - As Thandi, open the address above and run it.
  expect: There is exactly one new message about the change, although Thandi reported twice.
  covers: [AC1, AC2]
- id: E2
  title: The news follows a second merge
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Messages/listMessages
  steps:
    - Do E1 first.
    - 'As the sector admin, merge 550e8400-e29b-41d4-a716-446655440100 with {"mainIssueId": "550e8400-e29b-41d4-a716-446655440101"}.'
    - 'Change the state of 550e8400-e29b-41d4-a716-446655440101 with {"state": "in_progress"}.'
    - As Thandi, open the address above and run it.
  expect: There is one more message, about the water leak on Doreen Road.
  covers: [AC4]
```
