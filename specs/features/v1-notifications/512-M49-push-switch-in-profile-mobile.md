---
issue: 512
story: M49
title: "A member turns push on or off in Profile"
platform: mobile
status: pending
depends_on: [500, 509, 511, 649]
touches: [mobile/lib/features/profile, mobile/lib/features/push, mobile/lib/l10n, design/registry/mobile.md]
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

# M49 · A member turns push on or off in Profile (Mobile)

Read `domain/README.md`, `domain/message.md` (Push) and `domain/member.md` first. This handoff is complete on its own.

The entry Notifications in Profile says "Coming soon" today. The switch comes from `NotificationSettingsNotifier` of M48 (#511); `PushMessaging` of M46 (#509) knows whether push can work on this phone.

## Outcome
A member who wants quiet gets it with one tap.

## Acceptance criteria
- [ ] AC1 Notifications in Profile opens a page with one switch for push. It shows what the server has, and says that messages still arrive in the app.
- [ ] AC2 Changing it saves at once. When that fails, the switch goes back and the page says why.
- [ ] AC3 When Android does not let the app show notifications, the page says so and leads to the phone's settings. After coming back it shows the new state.
- [ ] AC4 On a phone that cannot get push, the page says that messages arrive in the app only.
- [ ] AC5 The texts stand in the `.arb` files. Widgetbook shows the states, and analyze, tests and goldens pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-notifications/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: on, off, while it loads, while it saves, a failed read, a failed change, blocked by Android, and a phone without push.

## Contract
Through M48 (#511): `pushEnabled`, with a failure as a failure. Two things decide whether a push shows: this switch, on the server, and the permission of Android, on the phone. The page tells them apart.

## Steps
1. `mobile/lib/features/push/data/push_messaging.dart`: `Future<PushPermission> permission()` with `allowed`, `denied` and `notAvailable`, and `openSettings()`. Use what `firebase_messaging` and `flutter_local_notifications` offer before adding a package. Test: the fake of M46 gets both.
2. `mobile/lib/features/push/presentation/pages/notification_settings_page.dart` (new) and the route `/profile/notifications` in `mobile/lib/routing/app_router.dart`. Ask for the permission again on resume, with an `AppLifecycleListener`. Test: `notification_settings_page_test.dart`, one case per state of the artboard, two quick taps, and a failed change.
3. When push is switched on and Android was never asked, ask now.
4. `mobile/lib/features/profile/presentation/pages/profile_page.dart`: the entry opens the page. Test: `profile_page_test.dart`.
5. `mobile/lib/l10n/*.arb`, Widgetbook use cases, goldens, `design/registry/mobile.md`, and a journey in `scripts/console/smoke.yaml`.

## Do not
- Do not add a switch for each type of message.
- Do not show the switch as on when it could not be read.
- Do not turn the switch off by yourself when Android says no. The member may allow it later.
- Do not touch the other entries that say "Coming soon".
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
  title: John turns push off and gets none
  as: member
  services: [db, backend, web, mobile]
  url: NotificationSettingsPage
  steps:
    - Log in on the phone as John, open Profile, then Notifications, and turn push off.
    - Close the app, and change the state of one of John's issues in the portal as the sector admin.
    - Wait two minutes, then open Messages on the phone.
    - Turn push on again and change the state once more.
  expect: No notification comes while push is off, the message is in the app, and one comes after push is on.
  covers: [AC1, AC2]
- id: E2
  title: The page notices what Android allows
  as: member
  services: [db, backend, mobile]
  url: NotificationSettingsPage
  steps:
    - Turn off notifications for MunServ in the settings of the phone, then open the page.
    - Follow the way to the settings, allow them and come back.
  expect: The page first says that the phone blocks notifications, and no longer does after you come back.
  covers: [AC3]
- id: E3
  title: A failed change goes back
  as: member
  services: [db, backend, mobile]
  url: NotificationSettingsPage
  steps:
    - Open the page, turn on airplane mode and tap the switch.
  expect: The switch goes back, and the page says that there is no signal.
  covers: [AC2]
- id: E4
  title: A build without Firebase says so
  as: member
  services: [db, backend, mobile]
  url: NotificationSettingsPage
  steps:
    - Install a build that was made without google-services.json, and open the page.
  expect: The page says that messages arrive in the app only.
  covers: [AC4]
```
