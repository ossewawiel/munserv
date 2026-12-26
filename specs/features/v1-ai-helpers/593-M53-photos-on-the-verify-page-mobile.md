---
issue: 593
story: M53
title: "A ground admin sees the report's photos and what needs a look"
platform: mobile
status: pending
depends_on: [582, 650]
touches: [mobile/lib/shared/models, mobile/lib/features/verification, mobile/lib/features/issues, mobile/lib/l10n, mobile/test, mobile/widgetbook, design/registry/mobile.md, domain/language.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M53 · A ground admin sees the report's photos and what needs a look (Mobile)

Read `domain/README.md`, `domain/photo-check.md`, `domain/verification.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

`verify_issue_page.dart` shows the type, the text and the address of the issue, but not its photos. The server gives a ground admin the result and the reasons only for an issue they may verify, and never the distance or the time.

## Outcome
The ground admin knows what the reporter saw, and what the pod noticed.

## Acceptance criteria
- [ ] AC1 The page of a verification shows the photos of the report. A tap opens one in full size.
- [ ] AC2 A photo that needs a look says so with its reasons in plain words. A photo that looks right says so quietly. Without a result there is nothing.
- [ ] AC3 The words help on site and accuse nobody. Confirm and reject work as before and do not depend on a result.
- [ ] AC4 Nowhere else in the app does a check show: not on the page of the issue, not in My Reports, also not for a ground admin.
- [ ] AC5 When the photos or the checks do not load, the ground admin can still verify.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-ai-helpers/`, at 390x844. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed on the verify page: one photo that needs a look with one reason and with three; a photo that looks right; no result; three photos with different results; photos that did not load.

## Contract
From B121 (#581), `GET /issues/{issueId}/photos`, for a ground admin who may verify:
```json
[{"id": "…", "url": "…", "thumbnailUrl": "…", "sortOrder": 0, "createdAt": "…", "check": {"result": "needs_a_look", "reasons": ["reused"]}}]
```
`check` is left out without a result. The results and the seven reasons stand in `domain/photo-check.md`.

## Steps
Write each test before its code.
1. `mobile/lib/shared/models/issue_photo.dart` (new, Freezed): the photo with an optional check, and the two enums with wire values. An unknown reason is left out and breaks nothing. `domain/language.yaml`, `photo-check`: the names under `dart`.
2. `mobile/lib/features/issues/data/issue_api.dart` and `issue_repository.dart`: `getPhotos(issueId)`, with a provider. Test: with a check, without one, a failure.
3. `mobile/lib/features/verification/presentation/widgets/report_photos.dart` (new): the photos with `photo_thumbnail_carousel.dart`, and the check as the canvas shows it. A tap opens `PhotoGalleryPage`. Tests, goldens in light and dark, a Widgetbook use case, a row in `design/registry/mobile.md`.
4. `mobile/lib/features/verification/presentation/pages/verify_issue_page.dart`: the photos under the card with the issue. The photo of the ground admin's own stays where it is. Test: `verify_issue_page_test.dart`, for both kinds of verification and for a failed load.
5. A test for AC4: `issue_detail_page.dart` and `my_reports_page.dart` never call the route, also with a ground admin logged in.
6. The texts in `mobile/lib/l10n/app_en.arb`, and in the other languages when M7 has added them.

## Do not
- Do not show a distance, a time or "AI" with a percentage.
- Do not fill in a reason to reject because of a result.
- Do not write fake or fraud. For `reused`: this picture came with an earlier report.
- Do not remove the gallery button of this page. The owner decides about it.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The ground admin sees what to watch for
  as: ground_admin
  services: [db, backend, mobile]
  url: VerifyIssuePage
  steps:
    - "`python3 scripts/fake-ai.py --background --photo-check unclear`"
    - 'As John Doe, send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1381, "longitude": 27.9846} at http://localhost:8080/swagger-ui/index.html#/Issues/createIssue.'
    - Upload a picture to it at http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto and wait ten seconds.
    - As the sector admin, ask for a verification of that issue at http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification, with the ground admin as the person.
    - Log in to the app as the ground admin and open that verification.
    - Tap the photo, go back, and confirm the issue.
  expect: The photo says that it needs a look because it is unclear, opens in full size, and confirming works.
  covers: [AC1, AC2, AC3]
- id: E2
  title: The reporter sees nothing of it
  as: member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - Log in as John, open My Reports and open the same issue.
  expect: The photo is there, without a word about a check.
  covers: [AC4]
```
