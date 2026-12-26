---
issue: 585
story: B125
title: "The export holds what the photo check found about a member's photos"
platform: backend
status: pending
depends_on: [582, 584, 454, 456]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/resources/db/migration, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B125 · The export holds what the photo check found about a member's photos (Backend)

Read `domain/README.md`, `domain/personal-data.md` and `domain/photo-check.md` first. This handoff is complete on its own.

The app hides the photo check from the member, so that nobody learns how to get around it. The law still gives them a right to their data when they ask. The export of B56 (#454) follows that for the photo facts already. This story does the same for the results. The retention job is B58 (#456).

## Outcome
Export, erasure and retention follow the rules of `domain/personal-data.md` for the check results.

## Acceptance criteria
- [ ] AC1 In `data.json` each photo of the member's own issues says whether it was marked as reused, and holds the reasons, date and model of its content check, when there is one. It does not say which other photo or member it matched.
- [ ] AC2 Erasure keeps the results and the hashes with the photo. The place and time reasons go, because the photo facts go. No table of the AI helpers points to a member.
- [ ] AC3 When a photo is deleted, by a person or by retention, its hashes, its results and its waiting work go with it. When an issue is deleted, its hints go, also those that name it.

## Contract
`data.json`, in each entry of `issues[].photos`:
```json
"reused": false, "contentCheck": {"reasons": ["unclear"], "checkedAt": "…", "model": "claude-haiku-5-5"}
```
`contentCheck` is null when there was none.

## Steps
Write step 1 first and see it fail.
1. Extend the tests of the privacy pack, with the real database: `MemberExportServiceTest` (a reused photo of two members, and a check with a reason; the other member's ids and the other photo's id are not in the file), `ErasureServiceTest` (AC2), `RetentionJobTest` (AC3, with a waiting job). `PersonalDataRulesTest`: the tables `ai_accounts`, `ai_calls`, `ai_jobs`, `photo_content_checks` and `duplicate_hints` have no reference to `members`.
2. `backend/src/main/kotlin/com/munserv/privacy/domain/MemberExport.kt` and `privacy/service/MemberExportReader.kt`: the two fields.
3. When a cascade is missing for AC3, add it in a migration with the next free number.
4. `domain/personal-data.md`: the names.

## Do not
- Do not show the results to the member anywhere else.
- Do not leave the results out because the app hides them.
- Do not put a duplicate hint into the export. It is about two issues, and names one of somebody else.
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
  title: The export says what the check found
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/exportOwnData
  steps:
    - Take a token for the member and paste it under Authorize.
    - Open the address above, run it, and open data.json in the downloaded file.
  expect: Every photo has reused with true or false, and contentCheck with reasons or null.
  covers: [AC1]
- id: E2
  title: The app's route still hides it
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos
  probe: {method: GET, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100/photos, expect_status: 200}
  steps:
    - Run the address above with 550e8400-e29b-41d4-a716-446655440100 and the member's token.
  expect: No photo in the answer has a check.
  covers: [AC1]
```
