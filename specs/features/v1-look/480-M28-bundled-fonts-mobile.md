---
issue: 480
story: M28
title: "The app brings the two typefaces of the look"
platform: mobile
status: completed
depends_on: []
touches: [mobile/pubspec.yaml, mobile/assets, mobile/lib/shared/theme, mobile/lib/main.dart, mobile/test/goldens, mobile/test/flutter_test_config.dart, specs/Mobile_Theming_Guide.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5, AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp, design/directions/signpost-phone-report-light.webp, design/directions/signpost-phone-report-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed:
  - mobile/assets/fonts/
  - mobile/pubspec.yaml
  - mobile/pubspec.lock
  - mobile/lib/main.dart
  - mobile/lib/shared/theme/typography.dart
  - mobile/lib/shared/theme/app_theme.dart
  - mobile/lib/shared/widgets/branding_header.dart
  - mobile/lib/shared/widgets/step_indicator.dart
  - mobile/lib/features/issues/presentation/widgets/heat_indicator.dart
  - mobile/lib/features/issues/presentation/widgets/issue_state_badge.dart
  - mobile/lib/features/issues/presentation/widgets/issue_timeline.dart
  - mobile/lib/features/issues/presentation/widgets/issue_type_badge.dart
  - mobile/lib/features/ground_admin/presentation/widgets/ground_admin_status_card.dart
  - mobile/lib/features/messages/presentation/pages/message_detail_page.dart
  - mobile/test/goldens/golden_test_helper.dart
  - mobile/test/goldens/goldens/
  - specs/Mobile_Theming_Guide.md
  - mobile/lib/features/issues/presentation/pages/report_issue_page.dart
  - mobile/lib/features/issues/presentation/widgets/location_step.dart
  - mobile/lib/shared/widgets/issue_card.dart
  - mobile/lib/shared/widgets/quick_action_card.dart
  - mobile/.gitignore
  - specs/privacy/processors.md
tests_added:
  - mobile/test/flutter_test_config.dart
  - mobile/test/shared/theme/typography_test.dart
  - mobile/test/shared/theme/fonts_test.dart
---

# M28 · The app brings the two typefaces of the look (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

This story was planned under v1-performance and waited for the pick of a look. The pick is made, so it opens the look on the phone. Today `typography.dart` calls `GoogleFonts.sourceSans3`: the app downloads the font at the first start, and the goldens draw a box for each letter.

## Outcome
The app shows its own typefaces from the first start, tells Google nothing, and the goldens can see a wrong letter.

## Acceptance criteria
- [ ] AC1 The first start without signal shows every text in the typefaces of `design/direction.md`: titles in Overpass 800, everything else in Atkinson Hyperlegible Next.
- [ ] AC2 The app asks no Google server for a font, and the package `google_fonts` is gone.
- [ ] AC3 The font files together are 1 MB or less, and the licence of both typefaces shows on the licence page.
- [ ] AC4 The step titles are 30, card titles 19, text 16, the second line 14 and the labels of the tabs 13. Nothing is smaller.
- [ ] AC5 The goldens show letters and icons in place of boxes, and the pull request shows a golden turn red with a wrong font name planted.
- [ ] AC6 Format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas. The type table in `design/direction.md` settles everything this story draws. Only letters and their sizes change. Colours, cards and buttons come later.

The design reviewer looks first at `branding_header`, `issue_card`, `empty_state`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/assets/fonts/` (new): four files and two licences, fetched one by one with `gh api -H "Accept: application/vnd.github.raw" repos/<repo>/contents/<path>` into a file. From `RedHatOfficial/Overpass`: `fonts/ttf/Overpass-ExtraBold.ttf` and `OFL.txt`. From `googlefonts/atkinson-hyperlegible-next`: `fonts/ttf/AtkinsonHyperlegibleNext-Regular.ttf`, `-SemiBold.ttf`, `-Bold.ttf` and `OFL.txt`. Together about 414 KB. Name the licences `OFL-Overpass.txt` and `OFL-AtkinsonHyperlegibleNext.txt`.
2. `mobile/pubspec.yaml`: a `fonts:` block with the families `Overpass` (800) and `AtkinsonHyperlegibleNext` (400, 600, 700), both licences under `assets:`, and no `google_fonts`.
3. `mobile/lib/shared/theme/typography.dart`: two constants with the family names, and `TextStyle` in place of every `GoogleFonts` call. `display*` and `headline*`: Overpass 800, 30, line height 1.1. `titleLarge`: Overpass 800, 19. `titleMedium` and `titleSmall`: Atkinson 700, 16. `bodyLarge` and `bodyMedium`: 400, 16, line height 1.4. `bodySmall` and `labelMedium`: 14. `labelLarge`: 700, 16. `labelSmall`: 600, 13, for the tabs only. Letter spacing 0. Test: `mobile/test/shared/theme/typography_test.dart` (new): family, size and weight of each, and nothing under 14 except `labelSmall`.
4. Search `mobile/lib` for `labelSmall` and for `fontSize`: what is not a tab gets `bodySmall`.
5. `mobile/lib/main.dart`: add both licences to `LicenseRegistry`. Test: the registry has an entry for each.
6. `mobile/test/flutter_test_config.dart` (new): before the tests, read `FontManifest.json` from the root bundle and load each family with `FontLoader`, also `MaterialIcons`. `mobile/test/goldens/golden_test_helper.dart`: take out `GoogleFonts`, and write the new font strategy in its comment. Test: a text has another width in `Overpass` than in a family that does not exist.
7. Make the pictures anew with `flutter test test/goldens --update-goldens`, and look at each one before you commit it.
8. Plant the fault: write `Overpas` in `typography.dart`, run the goldens, keep the red lines for the summary, and take the fault out.
9. `specs/Mobile_Theming_Guide.md`, section 4: the new typefaces.

## Do not
- Do not take the variable font files. Flutter draws the weights of a static file the same on every phone.
- Do not set `GoogleFonts.config.allowRuntimeFetching` and keep the package.
- Do not change a colour, a space or a button.
- Do not edit `mobile/lib/shared/theme/generated/tokens.dart`. W95 (#615) brings its new values.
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
  title: The first start without signal shows the right letters
  as: none
  services: [mobile]
  url: EmailLoginPage
  steps:
    - Remove the app from the phone and install it again.
    - Switch the phone to airplane mode.
    - Open the app, and compare the letters with the picture of Signpost.
  expect: The title is in heavy road sign letters and the rest in open, round ones, without any signal.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The licences show
  as: member
  services: [db, backend, mobile]
  url: ProfilePage
  steps:
    - Log in and open Profile, then About.
    - Tap the button that shows the licences.
    - Look for Overpass and for Atkinson Hyperlegible Next.
  expect: The page holds the licence of both.
  covers: [AC3]
```
