---
issue: 500
story: B81
title: "A member can turn push off"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/members, backend/src/main/kotlin/com/munserv/auth/domain, backend/src/main/resources/db/migration, specs/contracts/openapi.json, domain/member.md]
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

# B81 · A member can turn push off (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/message.md` (Push) first. This handoff is complete on its own.

Issue #282 asks for these two routes: the app has a client for them and the server never had them. The app also sends `verificationAlerts` and `monthlyReports`. Neither comes: v1 has one switch, and monthly reports go to chiefs. M48 (#511) changes the app and closes #282. B83 (#502) reads the switch.

## Outcome
The server knows who does not want push.

## Acceptance criteria
- [ ] AC1 `GET /members/me/notification-settings` gives `pushEnabled`, which is true for every member until they change it.
- [ ] AC2 `PATCH` on the same route changes it for the caller only, and the next `GET` shows it. A body without `pushEnabled` gets `400` and changes nothing.
- [ ] AC3 A change of the profile at the same moment is not lost.
- [ ] AC4 An administrator's token gets the answer that `GET /members/me` gives it, and no token gets `401`.

## Contract
Tag `Members`. Both answer `200` with the same body, and `PATCH` takes it.
- `getNotificationSettings`: `GET /api/v1/members/me/notification-settings`
- `updateNotificationSettings`: `PATCH /api/v1/members/me/notification-settings`
```json
{"pushEnabled": true}
```

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/members/api/NotificationSettingsTest.kt` (new; `@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles("test")`, `@Import(TestContainersConfig::class)`): the default; a change, read again; a second member is untouched; `{}` and `{"pushEnabled": null}` get `400`; an administrator's token; no token.
2. Migration with the next free number, `V0NN__add_member_push_enabled.sql`: `ALTER TABLE members ADD COLUMN push_enabled BOOLEAN NOT NULL DEFAULT TRUE`, with a comment that says that messages still arrive in the app.
3. `backend/src/main/kotlin/com/munserv/auth/domain/Member.kt` and its entity: `pushEnabled: Boolean = true`. `MemberRepository.setPushEnabled(id, enabled)`: one `UPDATE` of that column and `updated_at`, not a save of the whole member. Test: `MemberRepositoryTest` or its neighbour.
4. `backend/src/main/kotlin/com/munserv/members/service/NotificationSettingsService.kt` and `members/api/NotificationSettingsController.kt` (new), with a sealed result.
5. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `specs/contracts/api.md`, Known gaps: delete the line on `notification-settings`.
6. When they are on master: the erasure of B54 (#452) sets the column back to `TRUE`, and the export of B56 (#454) gets `"pushEnabled"` in `profile`. `domain/member.md`: take out ", story B81" and leave the column's name.

## Do not
- Do not add a switch for each type of message, or a table for settings. v1 has one switch.
- Do not put `pushEnabled` in `GET /members/me`. The app reads it where it shows it.
- Do not write `Closes #282`. Write `Refs #282`; the app's part closes it.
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
  title: John turns push off and on again
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Members/updateNotificationSettings
  probe:
    - {method: PATCH, path: /api/v1/members/me/notification-settings, body: {pushEnabled: false}, expect_status: 200, expect_body: '"pushEnabled":false'}
    - {method: GET, path: /api/v1/members/me/notification-settings, expect_status: 200, expect_body: '"pushEnabled":false'}
    - {method: PATCH, path: /api/v1/members/me/notification-settings, body: {}, expect_status: 400}
    - {method: PATCH, path: /api/v1/members/me/notification-settings, body: {pushEnabled: true}, expect_status: 200, expect_body: '"pushEnabled":true'}
  steps:
    - Log in as John and send pushEnabled false to the address above.
    - Read the settings, send an empty body, then send pushEnabled true.
  expect: The settings follow each change, and the empty body gets 400.
  covers: [AC1, AC2]
- id: E2
  title: Without a login there is no answer
  as: none
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Members/getNotificationSettings
  probe: {method: GET, path: /api/v1/members/me/notification-settings, expect_status: 401}
  steps:
    - Open the address above without logging in and run it.
  expect: The answer is 401.
  covers: [AC4]
```
