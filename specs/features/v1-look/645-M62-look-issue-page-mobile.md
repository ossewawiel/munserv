---
issue: 645
story: M62
title: "The page of one issue shows its way first"
platform: mobile
status: pending
depends_on: [642]
touches: [mobile/lib/features/issues/presentation/pages/issue_detail_page.dart, mobile/lib/features/issues/presentation/pages/fullscreen_map_page.dart, mobile/lib/features/issues/presentation/pages/photo_gallery_page.dart]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M62 · The page of one issue shows its way first (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The road comes from M58 (#641). The page has a second, hand-made history for issues without one: it goes.

## Outcome
The page of an issue, its photos and its map follow the look.

## Acceptance criteria
- [ ] AC1 The page opens with the type on its square, its name and the state. Then come the road, the photos, and a card with the place, the heat, how many reported it and the description.
- [ ] AC2 Photos and the map open large with one tap, and an issue without a photo says so in one sentence.
- [ ] AC3 On the large photo and the large map every button is at least 48 and easy to see on a light and on a dark picture.
- [ ] AC4 Everything a member can do and read here today is still there.
- [ ] AC5 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-look/`. `signpost-web-issue` shows the same page for the portal: take its order. Needed for the phone, in light and dark: the page from top to bottom, one without a photo, a rejected issue, the large photo and the large map.

The design reviewer looks first at `pages/issue_detail`, `pages/photo_gallery`, `pages/fullscreen_map`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/issues/presentation/pages/issue_detail_page.dart`, 371 lines: move the head card to `widgets/issue_title_card.dart` and the facts to `widgets/issue_facts_card.dart`. `_StatCard`, `_InfoSection`, `_FallbackTimeline` and `_TimelineEntry` go: without a history, `IssueWay` gets one entry `reported` with `createdAt`, and one with the state of today when it differs.
2. Same page: `LoadingRows` while it loads. Test: `mobile/test/features/issues/presentation/pages/issue_detail_page_test.dart` (new): with a history, without one, without a photo, without a description.
3. `photo_gallery_page.dart` and `fullscreen_map_page.dart`: the head of M59 (#642), buttons on a solid ground, no literal white or black.
4. `mobile/lib/l10n/app_en.arb`: every English text of these files, such as "Status History", which is wrong too: an issue has a state.
5. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `issue_detail_*`, `fullscreen_map_*` and `photo_gallery_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not show who reported the issue.
- Do not show a photo of before and after. The owner has not picked that.
- Do not add or take away an action or a fact.
- Do not change a file under `mobile/lib/shared` or `mobile/lib/shell`. A shared widget that does not fit is a finding for the summary: other pages are being built at the same time.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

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
  title: The page from top to bottom
  as: member
  services: [db, backend, mobile]
  url: IssueDetailPage
  steps:
    - Log in and open an issue with a photo.
    - Scroll to the end.
  expect: Type and state come first, then the road, then photos, then the facts, each on a solid card.
  covers: [AC1, AC4]
- id: E2
  title: Photo and map in large
  as: member
  services: [db, backend, mobile]
  url: PhotoGalleryPage
  steps:
    - Tap a photo, and go back.
    - Tap the map, and go back.
  expect: Both open large, and the way back is easy to see and to hit.
  covers: [AC2, AC3]
```
