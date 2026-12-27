---
issue: 667
story: FIX667
title: "A message about a check names the type of the issue in words"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/messages/service, backend/src/main/kotlin/com/munserv/verification/service]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-26"
files_changed:
  - backend/src/main/kotlin/com/munserv/messages/service/MessageFactory.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/test/kotlin/com/munserv/messages/service/MessageFactoryTest.kt
  - backend/src/test/kotlin/com/munserv/verification/api/CheckMessageWordsTest.kt
tests_added:
  - "CheckMessageWordsTest: should name the type in words when a check is requested"
  - "MessageFactoryTest: should say issue in the text when a new issue is of type other"
  - "MessageFactoryTest: should say issue in the text when a fixed issue is of type other"
---

# #667 · A message about a check names the type of the issue in words (Backend)

Read `domain/README.md`, `domain/issue-type.md` and `domain/message.md` first. This handoff is complete on its own. The evidence is in `667-check-message-words-investigation.md`.

`VerificationService` gives the wire value to `MessageFactory`, which takes any `String`. The fix lets the factory take the `IssueType` itself, so that no caller can choose the wrong text again.

## Outcome
A ground admin reads "Verify Issue: water leak" in place of "Verify Issue: water_leak".

## Acceptance criteria
- [ ] AC1 The title and the text of `verify_new_issue` and `verify_fix` name the type in words, for all seven types. No underscore stands in them.
- [ ] AC2 For the type `other` the text says "issue", because "a new other" says nothing.
- [ ] AC3 `metadata.issueType` keeps the wire value. The description of the member stays as the member wrote it.
- [ ] AC4 The factory takes an `IssueType` and no `String`.

## Contract
No route changes, and `openapi.json` stays as it is. The texts:

| Type of message | Type of issue | Title | First sentence |
|---|---|---|---|
| `verify_new_issue` | `water_leak` | `Verify Issue: water leak` | `A new water leak has been reported and needs verification.` |
| `verify_new_issue` | `other` | `Verify Issue: other` | `A new issue has been reported and needs verification.` |
| `verify_fix` | `water_leak` | `Verify Fix: water leak` | `The water leak has been marked as fixed.` |
| `verify_fix` | `other` | `Verify Fix: other` | `The issue has been marked as fixed.` |

The rest of both texts stays. "The" takes the place of "A", which is wrong before "illegal dumping" and "issue". Small letters are what the approved artboards of M65 (#648) show.

## Steps
Write step 1 first and see it fail: the title holds `water_leak`.
1. `backend/src/test/kotlin/com/munserv/verification/api/CheckMessageWordsTest.kt` (new; class annotations, ids and clean-up of `VerificationFlowIntegrationTest`, not `@Transactional`). Set type and state of the issue with JDBC, and put both back in `@AfterEach`.
   - `` `should name the type in words when a check is requested` ``, over all `IssueType.entries` and both kinds of check (`reported` with `existence`, `fixed` with `fix`): request the check, and read the message through `GET /messages` as the ground admin. Compare title and first sentence with words that are written out in the test, never with `displayName`. `metadata.issueType` is the wire value.
2. `backend/src/main/kotlin/com/munserv/messages/service/MessageFactory.kt`:
   - `verifyNewIssue` and `verifyFix` take `issueType: IssueType`. The title uses `issueType.displayName.lowercase()`.
   - Add `private fun wordInText(type: IssueType): String`: "issue" for `OTHER`, else `displayName.lowercase()`. The text uses it. B71 (#490) uses it next.
   - The metadata gets `issueType.toApiString()`.
3. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`, `createVerificationMessage`: pass `issue.type`, twice. The `toApiString()` in `getPendingVerifications` is part of the API and stays.
4. `backend/src/test/kotlin/com/munserv/messages/service/MessageFactoryTest.kt`: three cases pass "Pothole", "Water Leak" and "Broken Streetlight". Give them the enum and expect the words of the contract. Add `OTHER` for both messages.

## Do not
- Do not change `IssueType.displayName` or `domain/issue-type.md`. Which words are right for a type is a question for the owner.
- Do not translate. S33 brings the language of the recipient to all messages at once.
- Do not let the clients repair the text. The app shows the words of the server as they come.
- Do not add a migration for old messages. No production pod exists.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin with `{"email": "admin@ward42.example.com", "password": "admin123"}`, copy the `accessToken` and paste it under Authorize.

```yaml
- id: E1
  title: The request to look at a new issue names the type in words
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'Send {"type": "existence"} for issue 550e8400-e29b-41d4-a716-446655440103. A 409 is fine: it was asked before.'
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select title, body from messages where type = ''verify_new_issue'' order by created_at desc limit 2"`'
  expect: 'One title is "Verify Issue: illegal dumping", and no title or text holds an underscore.'
  covers: [AC1]
- id: E2
  title: The request to look at a fix does too, and "other" reads well
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update issues set state = ''fixed'', type = ''other'' where id = ''550e8400-e29b-41d4-a716-446655440102''"`'
    - 'Send {"type": "fix"} for issue 550e8400-e29b-41d4-a716-446655440102.'
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select title, body from messages where type = ''verify_fix'' order by created_at desc limit 1"`'
  expect: 'The title is "Verify Fix: other", and the text starts with "The issue has been marked as fixed."'
  covers: [AC1, AC2]
```
