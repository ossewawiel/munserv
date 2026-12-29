---
issue: 400
story: M10
title: "The report page takes photos with the camera only"
platform: mobile
status: completed
depends_on: []
touches: [mobile/lib/features/issues/presentation/pages]
ui: false
user_facing: true
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - mobile/lib/features/issues/presentation/pages/report_issue_page.dart
  - mobile/test/features/issues/presentation/pages/report_issue_page_test.dart
tests_added:
  - mobile/test/features/issues/presentation/pages/report_issue_page_test.dart
---

# M10 · The report page takes photos with the camera only (Mobile)

Read `domain/README.md` and `domain/photo.md` first. This handoff is complete on its own.

`ui: false` on purpose: the story takes a choice away and adds nothing to the screen, so it needs no canvas.

## Outcome
A report holds photos taken on the spot, because the report page no longer offers the phone's gallery.

## Acceptance criteria
- [ ] AC1 Without a photo, the report page offers Take Photo and no gallery choice.
- [ ] AC2 With one to four photos, a tap on the add tile opens the camera at once, without a menu.
- [ ] AC3 The limit of five photos, removing a photo, and the messages for a photo that is too large or of the wrong format work as before.

## Contract
None.

## Steps
Write step 1 first and see AC1 and AC2 fail.
1. `mobile/test/features/issues/presentation/pages/report_issue_page_test.dart` (new). Pump `ReportIssuePage` the way `email_login_page_test.dart` pumps its page (`ProviderScope`, `MaterialApp`, the `S` delegates). Answer the method channel `plugins.flutter.io/image_picker` with `TestDefaultBinaryMessengerBinding`: keep each call, and return the path of a small `.jpg` that the test writes to a temporary folder. Use `tester.runAsync` for a tap that takes a photo, because the page reads the real file size.
   - `` `offers the camera and no gallery without a photo` ``: finds `Take Photo`; finds no `Choose from Gallery` and no `Icons.photo_library`.
   - `` `opens the camera at once from the add tile` ``: take one photo, tap `Icons.add`; there is no `BottomSheet`, and the second call's `source` argument is `0`, the camera.
   - `` `hides the add tile at five photos and shows it after one is removed` ``.
   - `` `shows the format message for a photo of the wrong format` ``: return a `.gif` path.
2. `mobile/lib/features/issues/presentation/pages/report_issue_page.dart`:
   - `_pickAndValidatePhoto` loses its `source` parameter and always uses `ImageSource.camera`.
   - `_PhotoPickerButtons`: delete the gallery button, the space above it and `onGallery`. One button is left, so rename the class `_TakePhotoButton`, with `onTap`.
   - `_AddPhotoTile`: take one `onTap`, call it directly, and delete `_showOptions`.

## Do not
- Do not change `verify_issue_page.dart`. It has a gallery button too, and the owner decides about it.
- Do not remove `PhotoGalleryPage`. It shows an issue's photos full screen and picks nothing.
- Do not move the hard-coded texts to the ARB file. Milestone M7 does that for the whole app.
- Do not change the size, quality or format limits, and do not move or restyle what stays.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
test -z "$(grep -n 'ImageSource.gallery' lib/features/issues/presentation/pages/report_issue_page.dart)"
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The report page offers the camera only
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Log in as John Doe and start a new report.
    - Look at the first step.
  expect: The page offers Take Photo, and nothing on it mentions the gallery.
  covers: [AC1]
- id: E2
  title: The plus tile opens the camera
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Take one photo.
    - Tap the tile with the plus sign and take four more photos, one at a time.
    - Remove one photo with its cross.
  expect: Each tap opens the camera without a menu, the plus tile goes away at five photos and comes back after you remove one.
  covers: [AC2, AC3]
```
