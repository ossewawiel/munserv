---
issue: 490
story: B71
title: "A new issue and each change of its state leave a message"
platform: backend
status: pending
depends_on: [489, 255, 257, 258, 411, 667]
touches: [backend/src/main/kotlin/com/munserv/issues, backend/src/main/kotlin/com/munserv/messages]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B71 · A new issue and each change of its state leave a message (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/issue-state.md` first. This handoff is complete on its own.

#255 brings one private function in `IssueService` through which every state change goes, #258 sends the override through it, #257 loads the reporter in `create`, and B29 (#411) makes `create` answer a repeated report without a new row.

## Outcome
The reporter finds each change of the issue in the app, and the sector's administrators find each new issue in the portal inbox.

## Acceptance criteria
- [ ] AC1 Every change of an issue's state leaves one `issue_state_changed` message for the member who reported it, whether an administrator, an override or a ground admin's answer made the change. A refused change leaves none.
- [ ] AC2 A new issue leaves one `issue_reported` message for each administrator of its sector, and for nobody else. A report that is sent twice with the same id leaves no second set.
- [ ] AC3 Both messages point to the issue. Neither holds the name of a member or the note of the change.
- [ ] AC4 The change and its message are stored together or not at all. A reporter whose account is deleted gets no message.

## Contract
No route changes. Two messages, both with `action_type` `acknowledge`, `related_entity_type` `issue`, the issue's id, and no sender:

| Type | Recipient | Title | Body | Metadata |
|---|---|---|---|---|
| `issue_state_changed` | the reporter, `member` | `Your issue was updated` | `Your pothole report is now in progress.` | `{"state": "in_progress"}` |
| `issue_reported` | each admin of the sector, `admin` | `New issue in your sector` | `A new pothole was reported at 12 Main Street.` | none |

The state stands in the text as its wire value with spaces in place of `_`. The type is the `wordInText` that #667 made in `MessageFactory`: small letters, and "issue" for `other`. Without a street address, the body ends with `in <sector name>.` B83 (#502) reads `metadata.state`, so its name and its wire value matter.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/issues/api/IssueMessagesTest.kt` (new; class annotations and clean-up of `CreateIssueSectorTest` of #257, not `@Transactional`). Read the rows with JDBC, and compare the whole set of recipients.
   - `` `should message the reporter when the state changes` ``, with three ways: `PATCH …/state`, `override-state` as the sector chief, and a ground admin's answer that confirms.
   - `` `should message nobody when the change is refused` ``: an illegal move, and an administrator of another sector.
   - `` `should message every admin of the sector and nobody else when an issue is reported` ``: `…0020`, `…0021`, an extra admin, a deleted admin, one of sector `…0002`, a ward admin and another member. The last four get none.
   - `` `should message once when the same report is sent twice` ``.
   - `` `should hold neither the reporter's name nor the note` ``.
   - `` `should message nobody when the reporter is deleted` ``: set the status with JDBC, then change the state.
2. `backend/src/main/kotlin/com/munserv/messages/service/MessageFactory.kt`: `issueStateChanged(…)` and `issueReported(…)`. Build the metadata with the `ObjectMapper` way that `adminWelcome` uses, not by hand. Test: `MessageFactoryTest`.
3. `backend/src/main/kotlin/com/munserv/issues/service/IssueService.kt`: inject `MessageService` and `AdminRepository`. In the private function of #255, directly after the history row, send the first message. In `create`, directly after the first history entry, call `createMessagesForRecipients` with the ids from `adminRepository.findBySectorId`. `MessageService` holds `GroundAdminService` lazily, so this makes no cycle. Test: `IssueServiceTest`: a legal move, an illegal one, a new and a repeated report.
4. Older tests may count messages or compare the table after a success. Give them the new rows, or clean up by issue. Do not change what they prove about refusals.

## Do not
- Do not send the messages from the controllers. There are three ways into a state change and one function behind them.
- Do not message ward or pod roles, and do not look for a stand-in when a sector has no administrator. #265 left that question open.
- Do not send a message for `reported` when the issue is made. The member has just sent it.
- Do not write to `EmailService`. No message type sends an email.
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
  title: John hears that his issue moved
  as: member
  services: [db, backend, web, mobile]
  url: http://localhost:3000/issues
  steps:
    - Log in on the phone as John and report a pothole.
    - Log in to http://localhost:3000/issues as the sector admin and confirm that issue, with the note Checked by Piet.
    - Open Messages on the phone.
  expect: The newest message says that the pothole report is now confirmed, and does not show the note.
  covers: [AC1, AC3]
- id: E2
  title: The sector's administrators hear about a new issue
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Do E1 first.
    - Log in as the sector admin and open Messages.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select type, title, body, recipient_type from messages order by created_at desc limit 5"`'
  expect: The inbox shows one new message about the pothole with its address and without John's name.
  covers: [AC2, AC3]
```
