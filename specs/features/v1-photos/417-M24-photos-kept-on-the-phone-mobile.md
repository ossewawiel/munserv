---
issue: 417
story: M24
title: "Photos that were shown once show again without signal"
platform: mobile
status: pending
depends_on: [719]
touches: [mobile/lib/shared/widgets, mobile/lib/features/issues/presentation, mobile/test, mobile/widgetbook, mobile/pubspec.yaml, design/registry/mobile.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M24 · Photos that were shown once show again without signal (Mobile)

Read `domain/README.md`, `domain/photo.md`, `mobile/CLAUDE.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

`ui: false`, because nothing may look different: the same sizes, placeholders and error icons. The goldens prove it. Plan step S28 asks for this story; no exit names it.

## Outcome
A photo that the phone has loaded once shows again without signal, and does not use data twice.

## Acceptance criteria
- [ ] AC1 A thumbnail that was shown once in an issue card or in the photo row shows again without signal, also after a restart of the app.
- [ ] AC2 The full photo in the gallery behaves the same.
- [ ] AC3 A photo that was never loaded shows what it shows today without signal, namely the issue type icon in a card and the broken picture icon in the photo row and the gallery.
- [ ] AC4 No golden picture changes.

## Contract
None. Photo links stay public (`/uploads/<file name>`) and need no token.

## Steps
1. `mobile/pubspec.yaml`: add `cached_network_image` (4.1 or newer) and `flutter_cache_manager`, which the tests need by name.
2. `mobile/lib/shared/widgets/network_photo.dart` (new): `NetworkPhoto({required String url, BoxFit fit, WidgetBuilder? loading, required WidgetBuilder error})` around `CachedNetworkImage`, with `fadeInDuration` and `fadeOutDuration` set to `Duration.zero`, so that it looks like `Image.network`.
3. Replace the calls: `Image.network` in `issue_card.dart` (`_buildThumbnail`) and in `photo_thumbnail_carousel.dart`, and `NetworkImage` in `photo_gallery_page.dart` with `CachedNetworkImageProvider`. Keep each place's loading and error widgets as they are.
4. `mobile/test/support/fake_photo_cache.dart` (new): a fake `BaseCacheManager` that serves a file with a 1x1 transparent PNG (the picture that `network_image_mock` gives the goldens today) or fails. Tests set it through `CachedNetworkImageProvider.defaultCacheManager` and put the old one back in `tearDown`. `network_image_mock` does not reach this package: without the fake, widget tests ask for a missing plugin.
5. Tests: `mobile/test/shared/widgets/network_photo_test.dart`: the picture from the cache shows without a network call, and a failed load shows the `error` widget. Update `issue_card_test.dart`, `photo_thumbnail_carousel_test.dart` and the golden tests of both to the fake. Run `flutter test test/goldens` without `--update-goldens`.
6. `design/registry/mobile.md`: a row for `NetworkPhoto` ("Any photo from the server; never `Image.network`"). `mobile/widgetbook/use_cases/network_photo.dart`: loaded and failed.

## Do not
- Do not update a golden. If one differs, the widget is wrong.
- Do not load photos ahead of time. Members pay for data.
- Do not touch the map tiles.
- Do not ask the API for a second thumbnail size.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
cd .. && git diff --exit-code origin/master -- mobile/test/goldens/goldens
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Small photos show in airplane mode
  as: member
  services: [db, backend, mobile]
  url: IssueDetailPage
  steps:
    - Log in as John and open an issue with photos from Home.
    - Tap a photo, wait until it shows, then go back.
    - Turn on airplane mode.
    - Go back to Home, then open the same issue again.
  expect: The photos show in the row, and the large photo opens too.
  covers: [AC1, AC2]
- id: E2
  title: A photo that was never opened shows the usual icon
  as: member
  services: [db, backend, mobile]
  url: PhotoGalleryPage
  steps:
    - With signal, open an issue with two photos, but look at the first large photo only.
    - Turn on airplane mode, then swipe to the second large photo.
  expect: The first photo shows, and the second shows the photo or the broken picture icon, never a blank page.
  covers: [AC3]
```
