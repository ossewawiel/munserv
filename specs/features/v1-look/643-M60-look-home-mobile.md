---
issue: 643
story: M60
title: "Home opens on the one thing a member comes for"
platform: mobile
status: pending
depends_on: [642]
touches: [mobile/lib/features/home]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M60 · Home opens on the one thing a member comes for (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The head with the greeting comes from M59 (#642). The reference screen also shows a report that waits to be sent, and how far away an issue is. M25 (#418) puts waiting reports into My Reports. No story asks for the distance.

## Outcome
Home looks like the reference screen, with what the app has today.

## Acceptance criteria
- [ ] AC1 "Report an issue" is the largest thing on the page: at least 124 high, radius 16, in the colour of the main button, with an icon, the words and one short second line.
- [ ] AC2 Below it lie the way to My Reports and a card with the newest issues, as rows, with a way to all of them.
- [ ] AC3 Loading, empty and a failure show inside the card of the issues, and the button to report works in all three.
- [ ] AC4 Everything a member can do and read here today is still there, except the heat and the coordinates in the rows, which M58 (#641) takes out.
- [ ] AC5 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas: home is one of the reference screens. Match `signpost-phone-home` in light and dark, with three differences that the plan settles: the four tabs of today, no card "1 report waiting to send", and the age in place of the distance, under the title of today for the newest issues.

The design reviewer looks first at `pages/home` against `signpost-phone-home`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/home/presentation/widgets/report_button.dart` (new): a `Material` button, `TokensTarget.report` high, `Radii.xl`, icon at 54, the words in Overpass at 25, and the second line. One name for a screen reader. Test: it opens `/report`.
2. `mobile/lib/features/home/presentation/pages/home_page.dart`: the button; a row to My Reports; the card with `IssueRows` of M58 (#641) and at most five issues. The three states use `LoadingRows`, `EmptyState` and `ErrorDisplay` inside the card, in place of the hand-made one. The map stays in the head. The code that offers the login by fingerprint stays as it is.
3. `QuickActionCard` loses its last user here: say so in the summary, a clean-up story deletes it.
4. `mobile/lib/l10n/app_en.arb`: every English text in the file, also those in the dialog for the fingerprint.
5. Test: `mobile/test/features/home/presentation/pages/home_page_test.dart` (new): five issues, none, a failure with a new try, and the button in all three.
6. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `home_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not build the card for waiting reports, the distance or other tabs.
- Do not ask the phone for its place on this page.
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
  title: Home beside its picture
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Log in and hold home beside the picture of Signpost.
    - Tap the large button, and go back.
  expect: The large red button is the first thing you see, and one tap starts a report.
  covers: [AC1, AC2]
- id: E2
  title: Home without signal
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Switch on airplane mode and pull the page down.
  expect: The card says what went wrong with a button to try again, and the button to report is still there.
  covers: [AC3, AC4]
```
