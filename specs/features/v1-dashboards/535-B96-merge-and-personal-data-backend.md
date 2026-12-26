---
issue: 535
story: B96
title: "Erasure, export and retention follow a merge"
platform: backend
status: pending
depends_on: [532, 533, 453, 455, 456]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/kotlin/com/munserv/issues/repository]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B96 · Erasure, export and retention follow a merge (Backend)

Read `domain/README.md`, `domain/personal-data.md` and `domain/issue.md` (Merging a duplicate) first. This handoff is complete on its own.

`merged_into_id` points to an issue and not to a member, so the test that watches references to `members` says nothing about it. Three rules of the privacy pack need a merge all the same. B54 (#452) made `ErasureService` and `MemberErasureRepository`, B56 (#454) `MemberExportService`, B58 (#456) `RetentionRepository` and `RetentionJob`.

## Outcome
A merge changes nothing about a member's rights.

## Acceptance criteria
- [ ] AC1 When a member is erased, their name, email and phone are also replaced in the texts of the main issue that holds their merged report: the description, the notes of state changes and of verifications, and the messages about it. The photo facts are cleared only for photos of their own reports.
- [ ] AC2 An export holds each merged report with its own text, photos and history, and says into which issue it was merged and what state that issue has. It holds no text of another member.
- [ ] AC3 A merged report and its photos are deleted with the main issue, on the days that count for the main issue. Its own state, which is open for ever, plays no part.
- [ ] AC4 A main issue that is still open keeps its merged reports and their photos, however old they are.

## Contract
No route changes. In `data.json` of the export, an issue that was merged gains:
```json
{"mergedInto": {"id": "…", "state": "fixed"}, "mergedAt": "2026-12-20T08:00:00Z"}
```

## Steps
Write step 1 first and see it fail.
1. Extend the three tests with the real database:
   - `ErasureServiceTest`: two members, a merge, and the first member's rare name in each text of the main issue. The other member's name and photo facts stay.
   - `MemberExportServiceTest`: the merged report, and a rare name in the main issue's description that must not be in the file.
   - `RetentionJobTest`: a main issue with two merged reports, one day on both sides of both periods; the store holds none of the photos afterwards; an open main issue of five years.
2. `backend/src/main/kotlin/com/munserv/privacy/repository/MemberErasureRepository.kt`: "their issues" for the texts becomes the member's issues and the main issues of their merged reports. For the photo facts it stays the member's own.
3. `.../privacy/service/MemberExportReader.kt` and `.../privacy/domain/MemberExport.kt`: read the member's own rows, also the merged ones, with the photos of that row only, and add the two fields. Do not use `findShown` or `findShownOn`; they answer with the main issue.
4. `.../privacy/repository/RetentionRepository.kt`: `findFinishedBefore` leaves out merged reports and looks at main issues. `deleteIssue` deletes the merged reports first, with their messages. `.../privacy/service/RetentionJob.kt`: the photos of an issue are those of its merged reports too. An issue whose photos were deleted, but not those of a merged report, is taken again on the next run.
5. `domain/personal-data.md`: take "(story B96)" out.

## Do not
- Do not undo a merge when a member is erased. The main issue keeps its count and heat.
- Do not put the main issue's description into the export. Another member wrote it.
- Do not change the foreign key to `ON DELETE CASCADE`. A deletion must go through the job, because the photos lie outside the database.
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
  title: Thandi's export names the main issue
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/exportOwnData
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'Log in at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin with {"email": "thandi.nkosi@example.com", "password": "Member456"} and paste the token under Authorize.'
    - 'At http://localhost:8080/swagger-ui/index.html#/Issues/createIssue send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1381, "longitude": 27.9846}. Copy the id.'
    - Take a token for the sector admin in a second browser window, and paste it under Authorize there.
    - 'In that window, open http://localhost:8080/swagger-ui/index.html#/Issues/mergeIssue with the copied id and send {"mainIssueId": "550e8400-e29b-41d4-a716-446655440100"}.'
    - As Thandi, open the address above, run it, and open data.json in the downloaded file.
  expect: Her report has mergedInto with the state of the main issue, and John's words Large pothole are not in the file.
  covers: [AC2]
- id: E2
  title: Her name disappears from the main issue
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/getIssue
  steps:
    - Do E1 first.
    - 'As the sector admin, open http://localhost:8080/swagger-ui/index.html#/Issues/updateIssueState with 550e8400-e29b-41d4-a716-446655440100. Send {"state": "confirmed", "note": "Thandi Nkosi called about it"}.'
    - 'As Thandi, send {"password": "Member456"} at http://localhost:8080/swagger-ui/index.html#/Privacy/eraseOwnData.'
    - As the sector admin, open the address above with 550e8400-e29b-41d4-a716-446655440100.
  expect: The note in the state history reads [removed] called about it.
  covers: [AC1]
```
