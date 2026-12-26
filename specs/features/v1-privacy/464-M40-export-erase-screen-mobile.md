---
issue: 464
story: M40
title: "A member gets or erases their data on Profile"
platform: mobile
status: pending
depends_on: [453, 455, 462, 649]
touches: [mobile/lib/features/privacy, mobile/lib/features/profile, mobile/lib/routing, mobile/lib/l10n, mobile/pubspec.yaml, mobile/widgetbook, design/registry/mobile.md, scripts/console/smoke.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M40 · A member gets or erases their data on Profile (Mobile)

Read `domain/README.md`, `domain/personal-data.md` and `domain/queued-report.md` first. This handoff is complete on its own.

It uses `PrivacyActions.export` and `erase` of M38 (#462), and the wipe of M37 (#461). M26 (#419) also changes how waiting reports are shown.

## Outcome
A member can take their data along and leave, from the phone in their hand.

## Acceptance criteria
- [ ] AC1 Profile has an entry that gets the member's data. When the file is there, the phone's own share sheet opens, so that the member can save or send it. The file does not stay in the app.
- [ ] AC2 Profile has an entry to erase the account. It opens a page that says what goes, what stays, and that there is no way back, and asks for the password.
- [ ] AC3 When reports are still waiting on the phone, the page says how many will be lost.
- [ ] AC4 After an erasure the app shows the login page with one line that it is done, and offers no PIN or fingerprint. A wrong password or a missing signal says so and changes nothing.
- [ ] AC5 The texts stand in the `.arb` files. Widgetbook shows the states, and analyze, tests and goldens pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-privacy/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the entries on Profile; the export while it runs, when it is ready to be saved or shared, and when it fails; the erase page with what goes and what stays, with reports still waiting on the phone, a wrong password, while it works, and without signal; the login page after an erasure.

## Contract
Through M38 (#462): `export()` gives `ExportReady(File)`, `ExportUnavailable` or `ExportFailed`; `erase(password)` gives `Erased`, `WrongPassword` or `EraseFailed`. The number of waiting reports comes from `reportQueueProvider` (M22 (#415)).

## Steps
1. `mobile/pubspec.yaml`: `share_plus`, the newest version that resolves. Put it behind a small `ShareService` in `mobile/lib/shared/services/share_service.dart`, so that tests can replace it.
2. `mobile/lib/features/privacy/presentation/widgets/export_tile.dart` (new): the entry with its states. It deletes the file when the share sheet closes, whatever the member chose. Test: `export_tile_test.dart`: ready, unavailable, no signal, a second tap while it runs, and the file is gone afterwards.
3. `mobile/lib/features/privacy/presentation/pages/erase_account_page.dart` (new) and the route `/profile/erase` in `mobile/lib/routing/app_router.dart`. The password field is empty and obscured. The page closes itself only after `Erased`. Test: `erase_account_page_test.dart`: the count of waiting reports, wrong password, no signal, success.
4. `mobile/lib/features/auth/presentation/`: the login page shows the line once after an erasure. Pass it as route data, not through storage: nothing of the member may stay. Test: `email_login_page_test.dart`.
5. `mobile/lib/features/profile/presentation/pages/profile_page.dart`: both entries. Test: `profile_page_test.dart`.
6. `mobile/lib/l10n/*.arb`, Widgetbook use cases, goldens, `design/registry/mobile.md`, and a journey for the export in `scripts/console/smoke.yaml`.

## Do not
- Do not ask for the PIN or the fingerprint in place of the password. They only unlock what the phone has stored.
- Do not write the file to a public folder by yourself. The member picks the place in the share sheet.
- Do not send waiting reports before the erasure. The page tells the member about them.
- Do not say that the photos and issues disappear. They stay, without a name.
- Do not hide the erasure behind an email to an administrator.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Thandi saves a copy of her data
  as: other_member
  services: [db, backend, mobile]
  url: ProfilePage
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Log in as Thandi, open Profile and get your data.
    - Save the file on the phone and open it.
  expect: The share sheet opens, and the saved file holds Thandi's data.
  covers: [AC1]
- id: E2
  title: The page warns about a report that still waits
  as: other_member
  services: [db, backend, mobile]
  url: EraseAccountPage
  steps:
    - Turn on airplane mode and report an issue with a photo.
    - Open Profile and choose to erase the account.
    - Type the password Member456 and confirm.
  expect: The page says that one report will be lost, then that there is no signal, and nothing is erased.
  covers: [AC2, AC3]
- id: E3
  title: Thandi erases her account
  as: other_member
  services: [db, backend, mobile]
  url: EraseAccountPage
  steps:
    - Turn off airplane mode.
    - Open the same page, type a wrong password and confirm.
    - Type Member456 and confirm.
    - Close the app fully and open it again.
  expect: The wrong password is refused, then the login page says that it is done, and no PIN is asked.
  covers: [AC4]
```
