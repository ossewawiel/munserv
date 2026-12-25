---
issue: 480
story: M28
title: "The app brings its own fonts"
platform: mobile
status: pending
depends_on: []
touches: [mobile/pubspec.yaml, mobile/assets, mobile/lib/shared/theme, mobile/test, mobile/widgetbook]
ui: true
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

# M28 · The app brings its own fonts (Mobile)

Read `mobile/CLAUDE.md` first. This handoff is complete on its own.

**This story waits for the owner's design pick.** `design/direction.md` names the typeface, and it does not exist yet. While it is missing, end with `BLOCKED: design/direction.md is not on master`. No other story of this milestone waits for this one. When the pick comes with a new theme for the app, the planner folds this story into that work.

Today `mobile/lib/shared/theme/typography.dart` calls `GoogleFonts.sourceSans3`. The app downloads the font from Google at the first start, and shows the phone's own font without signal.

## Outcome
The app shows its own typeface from the first start, and tells Google nothing.

## Acceptance criteria
- [ ] AC1 The first start without signal shows every text in the typeface of `design/direction.md`.
- [ ] AC2 The app asks no Google server for a font, and the package `google_fonts` is gone.
- [ ] AC3 The font files together are 1 MB or less, and the licence of the typeface shows on the licence page.
- [ ] AC4 Format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match artboard: to be produced by designer. The typeface, its weights and its sizes come from `design/direction.md`. When it keeps Source Sans 3, nothing changes on a phone that had already downloaded it.

## Contract
None.

## Steps
1. `mobile/assets/fonts/` (new): the font files of the typeface, from its own release page, with its licence file. Take one variable font when there is one, else only the weights that `typography.dart` uses. All files together: 1 MB or less.
2. `mobile/pubspec.yaml`: the `fonts:` block, and no `google_fonts`.
3. `mobile/lib/shared/theme/typography.dart`: `TextStyle(fontFamily: …)` in place of every `GoogleFonts` call, with the family name as one constant. Sizes, weights and spacing as `design/direction.md` says. Test: `mobile/test/shared/theme/`: every style of the text theme has the family.
4. `mobile/lib/main.dart`: add the licence to `LicenseRegistry`. Test: the registry holds an entry for the typeface.
5. `mobile/test/goldens/golden_test_helper.dart`: load the bundled font when the direction asks for it in the goldens. The images move; that needs the owner's `design-approved` label.

## Do not
- Do not start before `design/direction.md` is on master.
- Do not set `GoogleFonts.config.allowRuntimeFetching` and keep the package.
- Do not take a font from the web portal. It names a typeface and loads none.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The first start without signal shows the right typeface
  as: none
  services: [mobile]
  url: EmailLoginPage
  steps:
    - Remove the app from the phone and install it again.
    - Switch the phone to airplane mode.
    - Open the app and compare the letters with the approved picture.
  expect: The letters have the shapes of the approved typeface, without any signal.
  covers: [AC1, AC2]
- id: E2
  title: The licence of the typeface shows
  as: member
  services: [db, backend, mobile]
  url: ProfilePage
  steps:
    - Log in and open Profile, then About.
    - Tap the button that shows the licences.
    - Look for the name of the typeface.
  expect: The page holds the licence of the typeface.
  covers: [AC3]
```
