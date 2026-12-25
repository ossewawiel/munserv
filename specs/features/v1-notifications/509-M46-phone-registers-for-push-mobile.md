---
issue: 509
story: M46
title: "The app registers the phone for push"
platform: mobile
status: pending
depends_on: [501]
touches: [mobile/pubspec.yaml, mobile/android, mobile/lib/main.dart, mobile/lib/app.dart, mobile/lib/features/push, mobile/lib/features/auth]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M46 · The app registers the phone for push (Mobile)

Read `domain/README.md`, `domain/device-registration.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

Android only; v1 has no iOS build. M47 (#510) shows what arrives. Firebase replaced registration tokens with installation ids in 2026, so most examples on the web are out of date: use the names below. The file `google-services.json` is not in git; I26 (#514) says where the owner puts it.

## Outcome
The server can reach the phone of a member who is logged in, and only that one.

## Acceptance criteria
- [ ] AC1 While a member is logged in, the app sends its installation id to the server: after the login, at each start, and when Firebase gives a new id.
- [ ] AC2 The first time a member reaches Home, Android asks whether the app may show notifications. The app asks once by itself, and works the same after a no.
- [ ] AC3 A logout takes the registration back on the server and at Firebase. Without signal the logout still works at once.
- [ ] AC4 The app builds, starts and passes its tests without `google-services.json`, and on a phone without Google Play services. It then registers nothing and says so in one debug line.
- [ ] AC5 The app sends no usage data to Google, and asks Firebase for an id only while a member is logged in.

## Contract
`PUT /members/me/devices/{installationId}` and `DELETE` on the same route, both `204` without a body (B82, #501).

Packages: `firebase_core: ^5.3.0` and `firebase_messaging: ^17.2.0`, with `register()`, `unregister()` and `onRegistered`. With the manifest entry of step 2, `getToken()` and `deleteToken()` no longer work. Gradle plugin `com.google.gms.google-services` 4.6.0.

## Steps
1. `mobile/android/settings.gradle.kts` and `app/build.gradle.kts`: the plugin, with `missingGoogleServicesStrategy` set to `IGNORE` in its `googleServices` block, so that a build without the file succeeds. Run `flutter build apk --debug` without the file now, before anything else. If a package needs a newer Android Gradle plugin than 8.11.1, end with `BLOCKED` and name #334; do not change that plugin here.
2. `mobile/android/app/src/main/AndroidManifest.xml`, meta-data: `firebase_messaging_installation_id_enabled` `true`, `firebase_messaging_auto_init_enabled` `false`, `firebase_analytics_collection_enabled` `false`. The plugin brings `POST_NOTIFICATIONS`. Test: `mobile/test/android_push_manifest_test.dart` reads the file.
3. `mobile/lib/features/push/data/push_messaging.dart` (new): an abstract `PushMessaging` with `start()`, `requestPermission()`, `register()`, `unregister()` and `Stream<String> onInstallationId`, and one implementation with Firebase. Everything else uses the abstract one, so that no test needs Firebase. `start()` catches a failed `Firebase.initializeApp()` and answers `false`. Check the exact names in the changelog of the package that `pub get` brings.
4. `mobile/lib/features/push/data/push_api.dart` (new): the two calls. Test: `push_api_test.dart`.
5. `mobile/lib/features/push/providers/push_registrar.dart` (new, `keepAlive`): it listens to `authProvider`. Authenticated: `start`, `requestPermission` the first time (a flag in shared preferences), `register`, and `PUT` for each id. A failed `PUT` is tried at the next start, not in a loop. Test: `push_registrar_test.dart` with a fake: login, start, new id, refused permission, no Firebase, no signal, another member on the same phone.
6. `mobile/lib/features/auth/providers/auth_providers.dart`, `logout`: before the tokens go, start the `DELETE` with a short timeout, and `unregister()`. The logout does not wait for either. A session that the server ended calls only `unregister()`. Test: `auth_providers_test.dart`.
7. `mobile/lib/app.dart`: watch the registrar from the private widget around the router, or make one. `mobile/test/widget_test.dart` must still pass.
8. `domain/device-registration.md` and `domain/language.yaml`: `PushRegistrar`.

## Do not
- Do not put `google-services.json`, or an example of it, in git. `flutterfire configure` writes keys into a Dart file: do not use it.
- Do not ask for the permission at the first start or on the login page. A person agrees more often when they know the app.
- Do not take the registration away when the member turns push off. The server looks at the switch.
- Do not log the installation id.
- Do not add Firebase Analytics, Crashlytics or any other package of Firebase.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The phone asks once and is registered
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Install a new build of the app, made with google-services.json in place, and log in as John.
    - Allow notifications when Android asks.
    - Close the app fully and open it again.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select m.email, d.created_at, d.updated_at from device_registrations d join members m on m.id = d.member_id"`'
  expect: Android asks only once, and there is one row for John with the time of the second start.
  covers: [AC1, AC2]
- id: E2
  title: A logout takes the phone away, and saying no changes nothing
  as: other_member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Log out as John.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select count(*) from device_registrations"`'
    - Install the app anew, log in as Thandi and say no to notifications.
  expect: The count is 0 after the logout, and the app works for Thandi.
  covers: [AC2, AC3]
```
