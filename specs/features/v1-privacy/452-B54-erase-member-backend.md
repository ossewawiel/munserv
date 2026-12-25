---
issue: 452
story: B54
title: "Erasing a member removes their data and keeps the issues"
platform: backend
status: pending
depends_on: [449, 255, 270, 399]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/kotlin/com/munserv/auth/service/RegistrationService.kt, backend/src/main/kotlin/com/munserv/verification, backend/src/main/kotlin/com/munserv/messages, domain]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B54 · Erasing a member removes their data and keeps the issues (Backend)

Read `domain/README.md`, `domain/personal-data.md` (the table "What erasure does" is the rule for this story), `domain/message.md` and `domain/verification.md` first. This handoff is complete on its own.

No route calls this yet; B55 (#453) adds them. #255 brings `changed_by_member_id`, #270 brings `VerificationService.expireAssignedTo`, B20 (#399) brings `taken_at` and `taken_location`. B51 (#449) brings `consents`.

## Outcome
One call takes a member out of the database, completely or not at all, and leaves every issue with its history.

## Acceptance criteria
- [ ] AC1 After an erasure no column of any table holds the member's name, email, phone, address, place of registration, password or PIN. The member's row has the status `deleted` and `deleted_at`.
- [ ] AC2 The member's issues keep their id, state, heat, report count, place, street address, photos and state history. The texts linked to them show `[removed]` where the member's name, email or phone stood.
- [ ] AC3 The photo facts of the member's photos, their consents, their ground admin applications, and all messages to them, from them or about them are gone.
- [ ] AC4 Verifications that the member did keep their outcome, reason and time, and are shown without a name. Pending ones assigned to them are `expired`.
- [ ] AC5 A failure halfway changes nothing. Two erasures at the same time end in one. A `pending_approval` member is refused.
- [ ] AC6 The same email can register again. Rejecting a registration deletes the messages about that person too.
- [ ] AC7 A test fails when a table gets a new reference to `members` that has no rule for erasure.

## Contract
No API change. `ErasureService.erase(memberId: MemberId): ErasureResult`, sealed: `Erased`, `NotFound`, `NotErasable(status: MemberStatus)` for a pending or an already deleted member.

The empty shell: `email` `erased-<id>@erased.invalid` and its hash, `first_name`, `surname` and `address` empty, `phone`, `phone_hash`, `pin_hash` and `password_hash` null, `registration_location` the centre of the sector, `is_ground_admin` false with the other ground admin columns null, `status` `deleted`, `deleted_at` now.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/service/ErasureServiceTest.kt` (new, with the real database; class annotations of `RegistrationConsentTest`). Give a member a rare name, email and phone, and through the services: two issues with those three in the description, an admin's state change with the name in the note, a photo with facts, a verification done and one pending, an application, messages of each type that names the member, and a consent.
   - One test for each of AC1 to AC6. For AC1, search every text, varchar and jsonb column of the schema for each value (build the queries from `information_schema.columns`), and compare the shell with the contract.
   - `` `should leave another member untouched` ``: a second member with a similar name keeps every row.
2. `backend/src/test/kotlin/com/munserv/privacy/PersonalDataRulesTest.kt` (new): read every foreign key to `members` from `information_schema`, and compare them with a list in the test. Each entry says what erasure and export do with it. The message on failure points to `domain/personal-data.md`.
3. `backend/src/main/kotlin/com/munserv/privacy/domain/NameScrubber.kt` (new, pure): `fun scrub(text: String): String` for one member. It replaces with `[removed]`:
   - the email, whatever the capitals;
   - the phone, by its last nine digits, with `0` or `+27` or `27` before them and spaces or dashes between them;
   - first name, surname and full name, as whole words whatever the capitals. Also with small letters directly before a capital, as in `uThandi`: isiZulu puts them there. Letters are Unicode letters. A name of one letter is skipped.
   Test: `NameScrubberTest.kt`, a case for each rule, `Hope` in `hopeless` (stays), and characters with a meaning in a regular expression.
4. `.../privacy/repository/MemberErasureRepository.kt` (new, `NamedParameterJdbcTemplate`, as `pod/repository/PodDashboardRepository.kt`), one function for each row of the domain table:
   - lock the member's row (`FOR UPDATE`), and empty it;
   - read and write back the texts: `issues.description` of their issues, `issue_state_history.note` and `issue_verifications.note` on their issues, `issue_verifications.note` that they wrote, and `messages.body` with their issue as related entity;
   - clear `taken_at` and `taken_location` of photos on their issues and of photos that their verifications point to;
   - delete consents and applications;
   - `deleteMessagesAbout(memberId)`: recipient, sender or related entity is the member, the related entity is one of their applications, or `metadata` holds their id.
5. `.../privacy/service/ErasureService.kt` (new, `@Transactional`): lock, check the status, call `expireAssignedTo`, flush the `EntityManager` (JDBC does not see what Hibernate still holds), then the functions above; messages before applications.
6. `.../verification/service/VerificationService.kt`: the verifier's name is null when that member is `deleted`. Test: `VerificationServiceTest`.
7. `.../auth/service/RegistrationService.kt`, `rejectMember`: call `deleteMessagesAbout` before the row goes. Test: `RegistrationServiceTest`. No message about a registration exists yet; M8 brings `member_registration`.
8. `domain/personal-data.md` and `domain/language.yaml`: `ErasureService`.

## Do not
- Do not delete the member's row or an issue. `issues.reporter_id` needs the row.
- Do not delete photo files. Their retention period decides (B58 (#456)).
- Do not search texts that are not linked to the member. A rare hit would damage somebody else's text.
- Do not log a name, an email or the text that was replaced.
- Do not send a message to administrators. It would name the person who just left.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
