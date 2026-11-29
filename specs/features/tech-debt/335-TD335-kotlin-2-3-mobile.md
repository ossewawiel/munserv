---
issue: 335
story: TD335
title: "Bump the Kotlin Gradle plugin to 2.3.21"
platform: mobile
status: completed
depends_on: []
touches:
  - mobile/android
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-29"
files_changed:
  - mobile/android/settings.gradle.kts
  - mobile/android/app/build.gradle.kts
tests_added: []
---

# TD335 · Bump the Kotlin Gradle plugin to 2.3.21 (Mobile, build config only)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so. Use the conventional title `chore(mobile): bump Kotlin Gradle plugin to 2.3.21 (#335)` and put `Plan step: none` and `Closes #335` in the PR body.

## Outcome
The Android build uses Kotlin 2.3.21, so the debug APK build no longer warns that Flutter will soon drop Kotlin 2.2.20.

## Acceptance criteria
The issue has no checklist. These criteria are derived from its body ("Bump the Kotlin Android plugin version ... to 2.3.20 or later, and confirm the CI mobile job stays green and the Kotlin warning is gone from the build log").
- [ ] AC1: The `org.jetbrains.kotlin.android` plugin version in `mobile/android/settings.gradle.kts` is 2.3.20 or later (this handoff pins 2.3.21).
- [ ] AC2: The CI job `Mobile (Flutter)` stays green, including the steps `Build debug APK` and `No demo account in the APK`.
- [ ] AC3: The `flutter build apk --debug` log no longer contains the Kotlin warning `Flutter support for your project's Kotlin version (2.2.20) will soon be dropped`.

## Visual (ui stories only)
None.

## Contract
None.

## Background
- The Kotlin plugin version lives in one place: `mobile/android/settings.gradle.kts` line 23, `id("org.jetbrains.kotlin.android") version "2.2.20" apply false`. `app/build.gradle.kts` applies it as `id("kotlin-android")` with no version; `gradle.properties` holds no Kotlin version.
- Flutter 3.47.2 (`flutter_tools/gradle/src/main/kotlin/DependencyVersionChecker.kt`) warns below Kotlin 2.3.20 and fails the build below 2.2.20.
- No Gradle or AGP bump comes with this story. Flutter's compatibility table (`flutter_tools/lib/src/android/gradle_utils.dart`) accepts Kotlin 2.3.10 to 2.3.29 with Gradle 7.6.3 to 9.5 and AGP 8.2.2 to 9.2. The repo pins Gradle 8.14 (`gradle/wrapper/gradle-wrapper.properties`) and AGP 8.11.1 (`settings.gradle.kts`), both inside those ranges.
- The build also warns about Gradle 8.14 (wants 9.1.0) and AGP 8.11.1 (wants 9.0.1). The issue puts those out of scope; they stay in the log after this story.
- Kotlin 2.3.21 still registers the `kotlinOptions { }` block inside `android { }` (it is in `KotlinAndroidPlugin`), so `app/build.gradle.kts` compiles unchanged. It may print a deprecation warning for that block; that warning is allowed.
- `gradle.properties` sets `android.builtInKotlin=false`; the Kotlin Android plugin stays the one that compiles Kotlin.

## Steps
1. `mobile/android/settings.gradle.kts`: in the `plugins { }` block, change `id("org.jetbrains.kotlin.android") version "2.2.20" apply false` to `id("org.jetbrains.kotlin.android") version "2.3.21" apply false`. Change nothing else in the file. If Gradle cannot resolve 2.3.21, use `2.3.20` and say so in your summary. Test: the `grep` on `settings.gradle.kts` in Done when finds the new version, the `flutter build apk --debug` command exits 0, and the `grep` on the build log finds no Kotlin support warning.
2. Only if step 1 makes `flutter build apk --debug` fail on the `kotlinOptions` block (an error, not a warning): in `mobile/android/app/build.gradle.kts`, delete the `kotlinOptions { jvmTarget = ... }` block from `android { }`. Add this top-level block after `android { }` and before `flutter { }`: `kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }`, formatted over five lines like the rest of the file. Flutter 3.47.2's app template uses this form. Name the change in your summary. Test: the same Done when commands.

## Do not
- Do not bump AGP (`8.11.1`) or the Gradle wrapper (`8.14`), even though the build log asks for 9.0.1 and 9.1.0. The issue puts them out of scope; a later issue carries them.
- Do not jump to Kotlin 2.4.x because Flutter's template uses 2.4.0. The issue asks for 2.3.20 or later, and the 2.3 line is the smallest change.
- Do not pass `--android-skip-build-dependency-validation` or add any property to `gradle.properties` to silence the warning. The version bump must remove it.
- Do not change `android.builtInKotlin`, `android.newDsl` or any other line in `gradle.properties`.
- Do not touch `compileSdk = 37`, `minSdk`, `targetSdk`, `ndkVersion`, or the two existing `TODO` comments in `app/build.gradle.kts`.
- Do not do step 2 when the build only warns about `kotlinOptions`; a warning is not a failure.
- Do not edit `pubspec.yaml`, `pubspec.lock`, Dart code under `lib/` or `test/`, any golden PNG, or `.github/workflows/ci.yml`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile
grep -n 'id("org.jetbrains.kotlin.android") version "2.3.2[0-9]" apply false' android/settings.gradle.kts
flutter pub get
dart format --set-exit-if-changed lib test
flutter analyze --fatal-infos
flutter test
mkdir -p build && flutter build apk --debug 2>&1 | tee build/apk-build.log; test "${PIPESTATUS[0]}" -eq 0
! grep -n "Flutter support for your project's Kotlin version" build/apk-build.log
python3 ../scripts/check-no-demo-accounts.py build/app/outputs/flutter-apk/app-debug.apk
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. In the summary, list any remaining Gradle, AGP or `kotlinOptions` warning lines from `build/apk-build.log`. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
