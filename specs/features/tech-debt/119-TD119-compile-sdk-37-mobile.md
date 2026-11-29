---
issue: 119
story: TD119
title: "Compile the app against Android SDK 37"
platform: mobile
status: completed
depends_on: []
touches:
  - mobile/android/app
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-29"
files_changed:
  - mobile/android/app/build.gradle.kts
tests_added: []
---

# TD119 · Compile the app against Android SDK 37 (Mobile, build config only)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so. Use the conventional title `chore(mobile): compile against Android SDK 37 (#119)` and put `Plan step: none` and `Closes #119` in the PR body.

## Outcome
The Android app compiles against SDK 37, so the debug APK build no longer warns that `flutter_secure_storage` needs a higher SDK than the app uses.

## Acceptance criteria
- [ ] AC1: `compileSdk` is 37 in `mobile/android/app/build.gradle.kts`.
- [ ] AC2: The CI debug APK job (`Mobile (Flutter)`, step `Build debug APK`) stays green.
- [ ] AC3: `flutter build apk --debug` no longer warns that `flutter_secure_storage` compiles against Android SDK 37 (the warning the issue reports).

## Visual (ui stories only)
None.

## Contract
None.

## Background
- `mobile/android/app/build.gradle.kts` line 10 reads `compileSdk = flutter.compileSdkVersion`. Flutter 3.47.2 sets that default to 36 (`FlutterExtension.kt`: `val compileSdkVersion: Int = 36`).
- `flutter_secure_storage` 11.0.0 (`pubspec.yaml`: `^11.0.0`) declares `compileSdk = 37` in its own `android/build.gradle`. The plugin module already builds against 37 today with AGP 8.11.1, so the app module can do the same.
- `compileSdk` only picks the API the code compiles against. `minSdk` and `targetSdk` decide runtime behaviour; they stay on the Flutter defaults.
- CI (`.github/workflows/ci.yml`, job `Mobile (Flutter)`) runs on ubuntu with Java 21 and Flutter 3.47.2; AGP downloads the SDK 37 platform there when it is missing.

## Steps
1. `mobile/android/app/build.gradle.kts`: in the `android { }` block, replace `compileSdk = flutter.compileSdkVersion` with `compileSdk = 37`. Put one comment line above it: `// flutter_secure_storage 11 compiles against API 37, one above Flutter's default.` Change nothing else in the file. Test: the `flutter build apk --debug` command in Done when exits 0, and the grep after it finds no `higher Android SDK version` line.

## Do not
- Do not change `minSdk`, `targetSdk`, `ndkVersion`, `versionCode` or `versionName`; they stay on the `flutter.*` values.
- Do not bump AGP (`8.11.1`), Kotlin (`2.2.20`) or the Gradle wrapper (`8.14`) in `mobile/android/settings.gradle.kts` or `gradle-wrapper.properties`. If AGP prints "We recommend using a newer Android Gradle plugin to use compileSdk = 37", leave it, do not add `android.suppressUnsupportedCompileSdk` to `gradle.properties`, and name the warning in your summary so a follow-up issue can carry it.
- Do not touch the two existing `TODO` comments (application id, release signing) in `build.gradle.kts`; they are out of scope.
- Do not downgrade `flutter_secure_storage` or edit `pubspec.yaml` / `pubspec.lock`.
- Do not edit `.github/workflows/ci.yml`; the job must stay green as it is.
- Do not touch Dart code under `lib/` or `test/`, or any golden PNG.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile
flutter pub get
dart format --set-exit-if-changed lib test
flutter analyze --fatal-infos
flutter test
mkdir -p build && flutter build apk --debug 2>&1 | tee build/apk-build.log; test "${PIPESTATUS[0]}" -eq 0
! grep -n "higher Android SDK version" build/apk-build.log
python3 ../scripts/check-no-demo-accounts.py build/app/outputs/flutter-apk/app-debug.apk
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
