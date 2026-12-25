---
issue: 580
story: B120
title: "The pod notices a picture that was sent with another report"
platform: backend
status: pending
depends_on: [399, 410]
touches: [backend/src/main/kotlin/com/munserv/photos, backend/src/main/resources/db/migration, domain]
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

# B120 · The pod notices a picture that was sent with another report (Backend)

Read `domain/README.md`, `domain/photo-check.md` and `domain/photo.md` first. This handoff is complete on its own.

This is our own code, without an AI service. B19 (#398) decodes each photo and writes it again, B28 (#410) inserts the row with `insertIfAbsent`. No answer shows the result yet; B121 (#581) does.

The visual hash compares each point of a 17 by 16 grey picture with its neighbour to the right: 256 bits. The **distance** is the number of bits that differ. Two pictures count as the same up to a distance of 20.

## Outcome
Each new photo knows whether its picture was in the pod before, under another issue.

## Acceptance criteria
- [ ] AC1 A picture that was sent with another issue is marked as reused when it is the same file, when it was saved again at JPEG quality 50, and when it was scaled to half its size.
- [ ] AC2 A different photo of the same place, taken a step aside, is not reused. Neither is a different picture of the same type of problem.
- [ ] AC3 Two photos of one issue are never reuse, whoever sent them: the reporter, a ground admin or an administrator. The same photo sent again by the app is not either.
- [ ] AC4 Only the later photo is marked. It stays marked when the earlier photo is deleted.
- [ ] AC5 A picture almost without contrast, such as a black one, is compared by its file only.
- [ ] AC6 The mark never refuses an upload, and an upload takes at most 50 ms longer with 20,000 photos in the pod.

## Contract
No route changes. On `issue_photos`: `file_sha256 BYTEA NULL`, `visual_hash BIT(256) NULL`, `reused BOOLEAN NOT NULL DEFAULT FALSE`. Photos from before have no hashes and are never matched.

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/photos/domain/VisualHashTest.kt` (new, pure). Draw two street-like pictures in the test and take the seed photos from `backend/uploads`. For each: saved again at quality 85 and 50, scaled to 50% and 25%, and all pairs of different ones. Print each distance. The same picture must stay at 10 or less, and different ones at 60 or more; put the highest and the lowest in the summary. If they do not, stop with `BLOCKED: the hash does not separate`, with the numbers.
2. `backend/src/test/kotlin/com/munserv/photos/api/ReusedPhotoTest.kt` (new; set up as `PhotoSentTwiceTest`): one test for each of AC1 to AC5 through the upload route, reading the column with JDBC. For AC2, take two crops of one large picture that are shifted by 15% as "a step aside".
3. `backend/src/main/kotlin/com/munserv/photos/domain/VisualHash.kt` (new, pure): from a `BufferedImage`, turned upright, to 256 bits or null when the grey values have a standard deviation below 8. The limit of 20 is a named constant with a comment that says what the tests measured.
4. A migration with the next free number: the three columns, and an index on `file_sha256`. Comments say what a null means.
5. `backend/src/main/kotlin/com/munserv/photos/repository/IssuePhotoRepository.kt`: `existsSamePicture(issueId, sha256, visualHash): Boolean`, over photos of other issues: the same `file_sha256`, or `bit_count(visual_hash # :hash) <= 20`. `insertIfAbsent` writes the new columns.
6. `backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt`: hash the bytes as they came in and the decoded picture that `PhotoRewriter` already has; do not decode twice. A failure of the hash leaves the photo without one. Test: `IssuePhotoServiceTest`.
7. Put 20,000 rows with random hashes into the test database once, by hand, and write the time of the query in the summary. `domain/photo-check.md` and `language.yaml`: the names.

## Do not
- Do not add a library for this. It is forty lines.
- Do not compare with photos of the same issue, and do not say in a log which photo matched whom.
- Do not fill in old photos.
- Do not raise the limit to make a test pass. A wrong mark costs an honest member their good name.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
