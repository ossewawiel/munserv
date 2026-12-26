---
issue: 649
story: M66
title: "Profile and becoming a ground admin are calm cards"
platform: mobile
status: pending
depends_on: [642]
touches: [mobile/lib/features/profile, mobile/lib/features/ground_admin]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-phone-home-light.webp, design/directions/signpost-phone-home-dark.webp, design/directions/signpost-phone-report-light.webp, design/directions/signpost-phone-report-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M66 · Profile and becoming a ground admin are calm cards (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

Two folders in one story, because each has little that is its own. After this story, M39 (#463), M40 (#464) and M49 (#512) add rows to Profile: the privacy notice, the data of the member, and push. Several rows say "Coming soon" today, and stay.

## Outcome
Profile and the two pages about ground admins follow the look.

## Acceptance criteria
- [ ] AC1 Profile shows the person on one card and the settings as rows in two cards, each at least 48 high with an icon and a name. Logging out is the last thing on the page and asks first.
- [ ] AC2 The page to apply and the page of an invitation say in short sentences what a ground admin does, and have one main button at the bottom.
- [ ] AC3 Everything a member can do and read here today is still there.
- [ ] AC4 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
No canvas. This page is made only of widgets that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: cards with rows, one main button, a dialog with one question.

The design reviewer looks first at `pages/profile`, `pages/apply_ground_admin`, `pages/invitation_response`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/profile/presentation/pages/profile_page.dart`, 311 lines: move the card of the person to `widgets/profile_card.dart`, and the rows to `widgets/settings_rows.dart`, which takes a title and a list of rows, so that M39 (#463) only adds one. The button to log out is the second kind, in place of a red border. Test: `mobile/test/features/profile/presentation/pages/profile_page_test.dart` (new): every row is there, and logging out asks first.
2. `mobile/lib/features/ground_admin/presentation/pages/apply_ground_admin_page.dart` and `invitation_response_page.dart`: cards from the theme, the main button in the `StepActionBar`, "decline" as the second button.
3. `mobile/lib/features/ground_admin/presentation/widgets/ground_admin_status_card.dart` is used by no page: delete it, with its texts.
4. `mobile/lib/l10n/app_en.arb`: every English text of these files, with "ground admin" in the words of `domain/ground-admin.md`.
5. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `profile_*`, `apply_ground_admin_*` and `invitation_response_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not build what says "Coming soon", and do not take it out.
- Do not change what an answer to an invitation sends.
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
  title: Profile
  as: member
  services: [db, backend, mobile]
  url: ProfilePage
  steps:
    - Log in and open Profile.
    - Tap Log Out, and cancel.
  expect: The person is on one card, the settings are rows in cards, and logging out asks one question first.
  covers: [AC1, AC3]
- id: E2
  title: Becoming a ground admin
  as: member
  services: [db, backend, mobile]
  url: ApplyGroundAdminPage
  steps:
    - Open the files of the pull request.
    - Look at the pictures of the application and of the invitation.
  expect: Each says in short sentences what a ground admin does, with one wide main button at the bottom.
  covers: [AC2]
```
