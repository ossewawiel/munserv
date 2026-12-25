---
issue: 581
story: B121
title: "Each photo reads as looks right or needs a look"
platform: backend
status: pending
depends_on: [580, 412]
touches: [backend/src/main/kotlin/com/munserv/photos, specs/contracts, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B121 · Each photo reads as looks right or needs a look (Backend)

Read `domain/README.md` and `domain/photo-check.md` first. This handoff is complete on its own.

B20 (#399) gives administrators the time and place results, B120 (#580) marks reused pictures. This story makes one result of them. B122 (#582) adds the reasons by AI to the same list.

## Outcome
Photos say `needs_a_look` with reasons, and nobody who should not know sees it.

## Acceptance criteria
- [ ] AC1 A photo whose place or time differs, or whose picture was reused, has the result `needs_a_look` with each reason that holds. No AI key is needed.
- [ ] AC2 A photo without a reason has no result, as long as no content check has finished. An unknown time or place gives no reason.
- [ ] AC3 `GET /issues/{issueId}/photos` gives administrators and a support grant all of the check. A ground admin with a pending verification of that issue gets only the result and the reasons, without distance, minutes, or the time and place results.
- [ ] AC4 Nobody else gets the key `check`: not the reporter, not a ground admin who reported the issue, not another member. The upload never answers with it.

## Contract
`check` on `PhotoResponse` of `listIssuePhotos`. For an administrator:
```json
"check": {"result": "needs_a_look", "reasons": ["place_differs", "reused"], "place": "differs", "time": "matches", "distanceMeters": 1240, "minutesBeforeUpload": 3}
```
For a ground admin who verifies: `"check": {"result": "needs_a_look", "reasons": ["place_differs", "reused"]}`. `result` is `looks_right`, `needs_a_look` or left out; `reasons` is then empty. A ground admin gets no `check` when there is no result. Order of reasons: as in `domain/photo-check.md`.

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/photos/domain/PhotoCheckTest.kt`: the result for every mix of place, time and reuse, and with a finished content check without reasons (`looks_right`).
2. `backend/src/test/kotlin/com/munserv/photos/api/PhotoCheckVisibilityTest.kt` (from B20): a ground admin with a pending verification, assigned and open to the sector; the same one after the answer; one without a verification; one who is the reporter; the reporter; a neighbour; each admin role and a support grant. Compare the whole `check` object. B20 has a case that an active ground admin gets none: it stays true for one without a verification of the issue.
3. `backend/src/main/kotlin/com/munserv/photos/domain/PhotoCheck.kt`: `PhotoCheckReason` with the seven wire values, `PhotoCheckOutcome` with the two, and one pure function from the facts, the reuse mark and an optional content check to the result. The content check is an empty place for B122 (#582).
4. `backend/src/main/kotlin/com/munserv/photos/service/IssuePhotoService.kt`: `getPhotosWithChecks` adds both. `backend/src/main/kotlin/com/munserv/photos/api/PhotoController.kt`: three kinds of viewer as a sealed type, made in one place from `isAdmin()` and `verificationService.mayVerify`. Leave out the reporter.
5. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `specs/contracts/types.md`; `domain/photo-check.md` and `language.yaml` with `photo_check_reason` and `photo_check_outcome`.

## Do not
- Do not give a ground admin the distance or the time. An old photo can show where a member lives.
- Do not sort or hide a photo by its result, and do not touch the state or the heat of the issue.
- Do not put the result into `GET /issues/{id}` or a list of issues. Members read those.
- Do not write a result into the database. It follows from the facts.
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
  title: The administrator sees the check of a photo
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos
  probe: {method: GET, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100/photos, expect_status: 200, expect_body: [check, reasons]}
  steps:
    - Take a token for the sector admin and paste it under Authorize.
    - Open the address above and run it with 550e8400-e29b-41d4-a716-446655440100.
  expect: Each photo has a check with a list of reasons.
  covers: [AC3]
- id: E2
  title: The same picture in a second report needs a look
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/listIssuePhotos
  steps:
    - 'With a token of John Doe, make two issues at http://localhost:8080/swagger-ui/index.html#/Issues/createIssue with {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1381, "longitude": 27.9846}.'
    - At http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto send the same picture to both.
    - With a token of the sector admin, run the address above for the second issue.
  expect: The photo of the second issue says needs_a_look with the reason reused.
  covers: [AC1]
```
