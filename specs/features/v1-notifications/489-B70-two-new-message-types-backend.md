---
issue: 489
story: B70
title: "Two new message types exist on every platform"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared/enums, backend/src/main/resources/db/migration, web/src/shared/types, web/src/features/messages, mobile/lib/shared/models, mobile/lib/features/messages, domain/message.md, domain/language.yaml]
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

# B70 · Two new message types exist on every platform (Backend)

Read `domain/README.md` and `domain/message.md` first. This handoff is complete on its own.

One PR for all platforms, because the app reads the type from a fixed list: one unknown type in an answer breaks the whole message list. Nothing creates the two types yet; B71 (#490) does.

## Outcome
The database, the backend, the portal and the app know the two types, so that a later story can send them.

## Acceptance criteria
- [ ] AC1 The database and Kotlin have the message types `issue_state_changed` and `issue_reported`, and a test compares the whole database enum with the Kotlin one.
- [ ] AC2 The portal and the app read a message of each new type and show its title and text like any other message.
- [ ] AC3 The app also reads `ground_admin_invitation_accepted`, which it does not know today.
- [ ] AC4 `domain/message.md`, `domain/language.yaml` and `specs/contracts/types.md` list all fifteen types, and the domain validation passes.

## Contract
No route changes. `type` in a message gets two more values: `issue_state_changed` and `issue_reported`.

## Steps
1. `backend/src/test/kotlin/com/munserv/shared/persistence/DomainEnumSchemaTest.kt`: `` `should match MessageType when reading message_type enum` ``, the way the test for `IssueType` does it. See it fail after step 2 and pass after step 3.
2. `backend/src/main/resources/db/migration/V0NN__add_issue_message_types.sql` (the next free number on master): two `ALTER TYPE message_type ADD VALUE` lines, in the form of `V036__add_admin_welcome_message_type.sql`. Do not use a new value in the same migration; PostgreSQL refuses that.
3. `backend/src/main/kotlin/com/munserv/shared/enums/MessageType.kt`: `ISSUE_STATE_CHANGED("issue_state_changed")` and `ISSUE_REPORTED("issue_reported")`.
4. `web/src/shared/types/message.ts`: both values in the union. `web/src/features/messages/components/MessageList.tsx` and `web/src/components/organisms/NotificationDropdown.tsx`: `issue_reported` gets the case of `member_registration`; the other one keeps the default, because no administrator gets it. Test: `message.test.ts` and `MessageList.test.tsx`, a message of each type.
5. `mobile/lib/shared/models/message.dart`: `issueStateChanged`, `issueReported` and `groundAdminInvitationAccepted`, each with `@JsonValue` and a display name (`Issue Update`, `New Issue`, `Invitation Accepted`). The two exhaustive `switch` blocks in `message_detail_page.dart` and `message_list_tile.dart` need them too: `issueStateChanged` as `verifyNewIssue` in blue, `issueReported` as `verifyNewIssue`, and `groundAdminInvitationAccepted` as `groundAdminApproved`. Test: `mobile/test/shared/models/message_test.dart` (new): each of the fifteen wire values reads and writes back to the same text.
6. `specs/contracts/types.md`, MessageType: the two new rows, and the missing one for `ground_admin_invitation_accepted`. `domain/message.md`: move the two names from the line "Milestone M8 adds two" into the list of types, and delete that line. `domain/language.yaml`: `message_type`.
7. Run `./gradlew test --tests '*OpenApiContractTest*'`. When the contract lists the types, the first run writes `specs/contracts/openapi.json` and fails, and the second passes.

## Do not
- Do not create a message of either type. B71 (#490) does.
- Do not design a new icon or colour. The new look comes later; these take one that exists.
- Do not add a value `unknown` to the enums. The domain has none.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd ../web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd ../mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
