---
issue: 639
story: M56
title: "The app has the colours, the ground and the cards of the look"
platform: mobile
status: pending
depends_on: [638, 615]
touches: [mobile/lib/shared, mobile/test/goldens, mobile/widgetbook, design/registry/mobile.md, mobile/CLAUDE.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5, AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M56 · The app has the colours, the ground and the cards of the look (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The first part of the kit on the phone. It changes ground, colours and cards everywhere at once, so that no page mixes two kinds. It closes #69: write `Closes #69` in the PR. The owner picked the look with the dark colours of the tokens, and that settles which of the two dark schemes is right. Some pages keep a thin line around a box until their own story: that is fine.

## Outcome
Every page of the app has the ground, the colours and the cards of the look.

## Acceptance criteria
- [ ] AC1 The app takes all its colours from the tokens, in light and in dark, and dark is the same as in the portal.
- [ ] AC2 The map lies behind every page under a veil of `tertiaryLight` at 72% in light and `background` at 85% in dark. No text sits on the map.
- [ ] AC3 A card has the colour, the radius of 12, the padding of 16 and the faint shadow of the direction, and no border.
- [ ] AC4 The head of the app is dark green in place of terracotta.
- [ ] AC5 A test checks the contrast of text and the size of targets on the parts that have the new look, and turns red with a planted light grey text.
- [ ] AC6 `design/registry/mobile.md` and `mobile/CLAUDE.md` say what a card is now, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas. "Ground and cards" in `design/direction.md` gives every value, and `signpost-phone-home` shows them.

The design reviewer looks first at `map_background`, `branding_header`, `pages/home`, `pages/issue_list`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/shared/theme/colors.dart`: `M3ColorSchemes.light` and `.dark` take every role from `TokensSchemeLight` and `TokensSchemeDark`. Thirteen roles change in dark. `primaryLight` and `tertiaryLight` are no roles of Material: put them into a `ThemeExtension` named `LookColors`, together with the colour of the head: `primary` in light and `surfaceContainerLowest` in dark. The two schemes for high contrast stay. Test: `mobile/test/shared/theme/colors_test.dart` (new): each role equals its token.
2. `mobile/lib/shared/theme/app_theme.dart`: `scaffoldBackgroundColor` and `CardThemeData`: `surfaceContainerLowest` in light and `surfaceContainerLow` in dark, `Radii.lg`, no border, shadow `0 1px 3px` of black at 13%, margin 0. `DividerThemeData`: `outlineVariant`, 1.
3. `mobile/lib/shared/widgets/map_background.dart`: the veil from `LookColors`, 72% and 85%. The parameter `overlayOpacity` goes. Test: `map_background_test.dart`.
4. `mobile/lib/shared/widgets/branding_header.dart`: the ground from `LookColors`. Its shape stays until M59 (#642).
5. Shared widgets that set `elevation`, `color` or `side` on a `Card` take that out, and so follow the theme: `QuickActionCard` and what a search for `outlineVariant` in `mobile/lib/shared` finds. Cards inside `mobile/lib/features` follow with their page.
6. `mobile/test/goldens/kit_guidelines_test.dart` (new): a list of widgets of the kit, and for each in light and dark `meetsGuideline(textContrastGuideline)` and `meetsGuideline(androidTapTargetGuideline)`, which means 48. Start with `MapBackground` with a card, and `BrandingHeader`. Each later kit story adds its own. Plant a light grey text once, and keep the red lines for the summary.
7. `design/registry/mobile.md`, "Standards", and `mobile/CLAUDE.md`, rule 6: the new card. Take out the paragraph on #69. The Widgetbook page of the tokens shows `LookColors`.
8. Make the pictures anew with `flutter test test/goldens --update-goldens`, and look at each one before you commit it.

## Do not
- Do not change a token. When a value looks wrong, say it in the summary.
- Do not change the map picture or the logo. They are fixed.
- Do not touch a button, a field or the tabs. Their stories follow.
- Do not edit `.claude/skills/mobile-design-system`. The main session does that.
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
  title: Home lies on the map
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Log in and look at home.
  expect: The head is dark green, the streets are easy to see behind the page, and the cards are solid without a border.
  covers: [AC2, AC3, AC4]
- id: E2
  title: Dark is the dark of the portal
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Switch the phone to dark.
    - Open home, issues and profile.
  expect: The pages are a dark green, not grey, and every text is easy to read.
  covers: [AC1, AC2]
```
