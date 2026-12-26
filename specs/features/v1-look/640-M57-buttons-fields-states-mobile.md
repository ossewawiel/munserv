---
issue: 640
story: M57
title: "Buttons, fields and dialogs are large and clear on the phone"
platform: mobile
status: pending
depends_on: [639]
touches: [mobile/lib/shared, mobile/test/goldens, mobile/widgetbook, design/registry/mobile.md, mobile/lib/features/auth/presentation/widgets, mobile/lib/l10n]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC4, AC7]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-report-light.webp, design/directions/signpost-phone-report-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M57 · Buttons, fields and dialogs are large and clear on the phone (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The second part of the kit on the phone. It works through the theme, so that buttons and fields in a page follow by themselves.

## Outcome
Everything a member presses or fills in has the new look, on every page.

## Acceptance criteria
- [ ] AC1 The main button is `secondaryContainer` with `onSecondaryContainer` text. Every other button is `primaryLight` with `primary` text. All have radius 8 and are at least 48 high.
- [ ] AC2 The main button of a step is 60 high and as wide as the screen, in its own bar at the bottom.
- [ ] AC3 A field has a border of `outline`, radius 8, a label that stays readable, and its mistake under it in words with an icon.
- [ ] AC4 What has the focus of a keyboard shows a ring of 3 in `secondaryContainer`, 2 away.
- [ ] AC5 A dialog is one card with one question as title and the main button last. The sheet from below has the same look.
- [ ] AC6 Empty has an icon on its square, one sentence and one action. Loading shows grey rows in the shape of a card. A failure says what went wrong, with a button to try again. Above a form it has none, because the button of the form does that.
- [ ] AC7 `design/registry/mobile.md` and Widgetbook show all of it, the texts of the shared widgets come from `app_en.arb`, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas. "Buttons and targets", "Dialog", "Empty" and "Loading" in `design/direction.md` give every value. `signpost-phone-report` shows the button of a step.

The design reviewer looks first at `step_action_bar`, `empty_state`, `form_error_banner`, `pages/email_login`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/shared/theme/app_theme.dart`: `FilledButton` is the main button; `ElevatedButton`, `OutlinedButton` and `TextButton` are the other kind; radius 8, 48 high, `labelLarge`. `FloatingActionButton` as the main button. A button of any kind that is off, also an `IconButton` with a ground, is `onSurfaceVariant` on `surfaceContainerHighest`. `IconButton`, `Switch`, `Checkbox` and `ListTile`: 48 or more. A ring for focus through `side` or `overlayColor` with `WidgetState.focused`. `InputDecorationTheme`: radius 8, `outline`, ground of the card. `DialogThemeData`, `BottomSheetThemeData`, `SnackBarThemeData`: radius 12, solid. Sizes come from `TokensTarget`. Test: `mobile/test/shared/theme/app_theme_test.dart` (new), with the two colours of a button that is off, in light and dark.
2. `mobile/lib/shared/widgets/step_action_bar.dart` (new): a bar at the bottom, above the safe area, with one main button of 60 in the full width, `isLoading`, and an optional second button above it. A busy button takes no taps, but keeps its own colours and not those of a button that is off. Row in the registry, use case, golden.
3. `mobile/lib/features/auth/presentation/widgets/loading_button.dart`: the theme gives size and colour; busy as in step 2, with the words beside the spinner. `pin_input_field.dart`, `email_input_field.dart`, `password_input_field.dart`: from the theme. Tests of the folder stay green.
4. Three widgets in `mobile/lib/shared/widgets/`. Their English texts move to `mobile/lib/l10n/app_en.arb`; the factories stay and read them from the context.
   - `empty_state.dart`: the square of 44 in `tertiaryContainer` with the icon, the title, the sentence, one button. The button of `EmptyState.custom` is the light kind.
   - `error_display.dart`: the same shape, with an optional `icon` and `title` for a page that knows what went wrong.
   - `form_error_banner.dart`: a card with the square in `errorContainer` and its icon in `onErrorContainer`, an optional `title`, the sentence, and no button to try again. `onDismiss` stays optional, because the login page uses it. Its cross gets a target of 48.
   Tests: `empty_state_test.dart`, `form_error_banner_test.dart`, and `error_display_test.dart` (new): with and without the optional parts.
5. `mobile/lib/shared/widgets/loading_rows.dart` (new): grey rows in a card, still when the device asks for less motion. `LoadingSpinner` stays for a small place. Row, use case, golden.
6. `mobile/test/goldens/kit_guidelines_test.dart`: buttons, fields, bar, dialog, empty, failure. Registry and Widgetbook.
7. Make the pictures anew with `flutter test test/goldens --update-goldens`, and look at each one before you commit it.

## Do not
- Do not put a colour into a page to make a button right.
- Do not change which button does what.
- Do not make two main buttons on one page. A page that has two gets fixed by its own story.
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
  title: The buttons have two looks
  as: member
  services: [db, backend, mobile]
  url: ProfilePage
  steps:
    - Open Profile and tap Log Out.
    - Look at the two buttons, then cancel.
  expect: One question shows on a solid card, with a brick red main button last and a light green one beside it.
  covers: [AC1, AC5]
- id: E2
  title: A mistake in a field is easy to read
  as: none
  services: [mobile]
  url: EmailLoginPage
  steps:
    - Leave the address empty and tap the button.
    - Then switch on airplane mode, fill in both fields and tap it again.
  expect: The mistake stands under the field with an icon, and the failure says in words what went wrong.
  covers: [AC3, AC6]
- id: E3
  title: The button of a step
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Start a report.
  expect: The main button is wide, high and easy to reach with a thumb. Its own bar at the bottom comes with the report form.
  covers: [AC2]
```
