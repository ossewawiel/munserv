---
issue: 647
story: M64
title: "Getting into the app takes one field at a time"
platform: mobile
status: pending
depends_on: [642]
touches: [mobile/lib/features/auth/presentation]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp, design/directions/signpost-phone-report-light.webp, design/directions/signpost-phone-report-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M64 · Getting into the app takes one field at a time (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The fields come from M57 (#640), the head with the logo from M59 (#642). After this story, M50 (#513) adds the way to a forgotten password to two of these pages, and M20 (#413) changes when they show.

## Outcome
The four pages for getting in follow the look.

## Acceptance criteria
- [ ] AC1 Each of the four pages has its task as title, its fields on a solid card, and one wide main button of 60 at the bottom.
- [ ] AC2 The field for the PIN has large boxes, shows which one is next, and says a mistake in words.
- [ ] AC3 The other ways, such as another account or starting over, are quieter than the main button, and at least 48 high.
- [ ] AC4 Everything a member can do and read here today is still there.
- [ ] AC5 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas. This page is made only of widgets that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: one title, fields on a card, one main button in its bar at the bottom.

The design reviewer looks first at `pages/email_login`, `pages/pin_login`, `pages/pin_setup_email`, `pages/change_password`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/auth/presentation/widgets/auth_page_layout.dart`: the title on the left at 30, the content on a card, the main button in the `StepActionBar`. An open keyboard must not hide the button. The head of the login pages scrolls away with the content and the strip under the status bar stays green, as `PhoneLogin` and `PhoneLoginKeyboard` in `design/canvases/v1-look/` show (M59).
2. `mobile/lib/features/auth/presentation/pages/email_login_page.dart`, `change_password_page.dart`, `pin_setup_email_page.dart` and `pin_login_page.dart`: use it. The PIN pages, which send by themselves after the fourth digit, keep doing so and have no main button. The spinner in place of a page goes: the field stays and says that it is checking.
3. `mobile/lib/features/auth/presentation/widgets/pin_input_field.dart`: boxes of 56 with a border of `outline`; the next one has the border of the focus; a mistake is under them with an icon. Test: `pin_input_field_test.dart`.
4. `quick_login_dropdown.dart`, for demo builds only: from the theme. Its golden changes with it.
5. `mobile/lib/l10n/app_en.arb`: English texts that are left in these files. "Municipal Service Watchdog" stays as it is.
6. Tests in `mobile/test/features/auth/presentation/` stay green.
7. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `email_login_*`, `change_password_*`, `pin_setup_email_*`, `pin_login_*` and `quick_login_dropdown_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not change how many tries there are, or when the app asks for the PIN.
- Do not add a link to a forgotten password. M50 (#513) brings it.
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
  title: The first login
  as: none
  services: [db, backend, mobile]
  url: EmailLoginPage
  steps:
    - Open the app without being logged in.
    - Type a wrong password, and send.
  expect: One title, two large fields on a card and one wide red button show, and the mistake is in words.
  covers: [AC1, AC4]
- id: E2
  title: Coming back with the PIN
  as: member
  services: [db, backend, mobile]
  url: PinLoginPage
  steps:
    - Log in, set a PIN, close the app and open it again.
    - Type a wrong PIN, then the right one.
  expect: The boxes are large, the mistake is in words, and the other ways in are quieter.
  covers: [AC2, AC3]
```
