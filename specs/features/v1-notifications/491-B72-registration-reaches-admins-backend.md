---
issue: 491
story: B72
title: "A new registration reaches the sector's administrators"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/auth/service, backend/src/main/kotlin/com/munserv/messages]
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

# B72 · A new registration reaches the sector's administrators (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/member.md` first. This handoff is complete on its own.

`MessageFactory.memberRegistration` exists and nothing calls it. It puts the phone number in the text, and gives the message the buttons Approve and Reject, which do nothing in `MessageService.performAction`. B51 (#449), B45 (#431) and #379 edit the same service in other places.

## Outcome
A sector administrator finds each new registration in the portal inbox.

## Acceptance criteria
- [ ] AC1 A registration on the portal leaves one `member_registration` message for each administrator of the chosen sector (`sector_admin` and `sector_chief`), and for nobody else.
- [ ] AC2 The message names the person and the sector, points to the member, and holds no phone number, email or address. The portal offers only to dismiss it.
- [ ] AC3 A refused registration leaves no message, and a registration and its messages are stored together or not at all.

## Contract
No route changes. The message: type `member_registration`, `recipient_type` `admin`, sender and related entity the member (`member`), `action_type` `acknowledge`, no metadata. Title `New registration`. Body `Thandi Nkosi wants to join Ward 42. Open Members to approve or reject the registration.`

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/api/RegistrationMessageTest.kt` (new; class annotations of `WebRegistrationApiContractTest`, a new email in each test, and a clean-up of members and messages).
   - `` `should message the live admins of the sector when somebody registers` ``: `…0020`, `…0021` and an extra admin get one; a deleted admin, one of sector `…0002`, a ward admin and a member get none. Compare the whole set.
   - `` `should hold no phone number, email or address` ``: rare values, searched in every column of the row.
   - `` `should leave no message when the registration is refused` ``: an email that is taken, and an unknown sector.
2. `backend/src/main/kotlin/com/munserv/messages/service/MessageFactory.kt`, `memberRegistration`: the parameters become `recipientId`, `memberId`, `memberName` and `sectorName`, and the message is that of the contract. Test: `MessageFactoryTest`.
3. `backend/src/main/kotlin/com/munserv/auth/service/RegistrationService.kt`, `registerMember`: inject `MessageService` and `AdminRepository`. After the save, call `createMessagesForRecipients` with the ids from `adminRepository.findBySectorId(command.sectorId)`. Use the sector that the function has already loaded for the name. Test: `RegistrationServiceTest`.

## Do not
- Do not add an approve or reject action to the message. The Members page has both, with their checks.
- Do not remove the message when the member is approved. It is a record. A rejection removes it, and B54 (#452) builds that.
- Do not send an email to the administrators.
- Do not write the name into the metadata. The link to the member is what erasure looks for.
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
  title: A registration reaches the sector admin's inbox
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Open http://localhost:3000/register and register Sam Test with the phone number 082 555 0199 in the sector of the sector admin.
    - Log in as the sector admin and open Messages.
    - Open the newest message.
  expect: The message says that Sam Test wants to join, shows no phone number, and offers Dismiss and no Approve button.
  covers: [AC1, AC2]
- id: E2
  title: An administrator of the pod does not get it
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Do E1 first.
    - Log in as the pod admin and open Messages.
  expect: There is no message about Sam Test.
  covers: [AC1]
```
