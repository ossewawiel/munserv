---
issue: 334
story: TD334
title: "Bump the Gradle wrapper to 9.3.1 and AGP to 9.1.0"
platform: mobile
status: pending
depends_on: [335]
touches:
  - mobile/android
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-04"
files_changed: []
tests_added: []
---

# TD334 · Bump the Gradle wrapper to 9.3.1 and AGP to 9.1.0 (Mobile, build config only)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so. Use the conventional title `chore(mobile): bump Gradle to 9.3.1 and AGP to 9.1.0 (#334)` and put `Plan step: none` and `Closes #334` in the PR body.

## Outcome
The Android build uses Gradle 9.3.1 and AGP 9.1.0, so the debug APK build no longer warns that Flutter will soon drop Gradle 8.14 and AGP 8.11.1.

## Acceptance criteria
The issue has no checklist. These criteria come from its title ("bump Gradle 9.1+, AGP 9.0.1+, Kotlin 2.3.20+ before Flutter drops support") and its body (the warnings in the PR #333 CI build). The Kotlin part is done: #344 set Kotlin to 2.3.21.
- [ ] AC1: The Gradle wrapper in `mobile/android/gradle/wrapper/gradle-wrapper.properties` is 9.1 or later. This handoff pins 9.3.1.
- [ ] AC2: The `com.android.application` plugin version in `mobile/android/settings.gradle.kts` is 9.0.1 or later. This handoff pins 9.1.0.
- [ ] AC3: The CI job `Mobile (Flutter)` stays green, including the steps `Build debug APK` and `No demo account in the APK`.
- [ ] AC4: The `flutter build apk --debug` log no longer contains a Flutter support warning for the Gradle, AGP or Kotlin version.

## Visual (ui stories only)
None.

## Contract
None.

## Background
- The versions live in two files. Gradle: `gradle/wrapper/gradle-wrapper.properties`, `distributionUrl=...gradle-8.14-all.zip`. AGP: `settings.gradle.kts` line 22, `id("com.android.application") version "8.11.1" apply false`. Kotlin is already `2.3.21` on line 23.
- Flutter 3.47.2 (`flutter_tools/gradle/src/main/kotlin/DependencyVersionChecker.kt`) warns below Gradle 9.1.0, AGP 9.0.1 and Kotlin 2.3.20. It fails the build below Gradle 8.14, AGP 8.11.1 and Kotlin 2.2.20.
- 9.3.1 and 9.1.0 are the versions in Flutter 3.47.2's own app template (`flutter_tools/lib/src/android/gradle_utils.dart`: `templateDefaultGradleVersion`, `templateAndroidGradlePluginVersion`). The same file says AGP 9.1.x needs Gradle 9.3.1 or later. It also accepts Kotlin 2.3.10 to 2.3.29 with AGP up to 9.2 and Gradle up to 9.5.
- A trial build on 2026-12-04 (Flutter 3.47.2, JDK 21, the same versions as CI) found one break. AGP 9 refuses `android.defaults.buildfeatures.buildconfig=true` in `gradle.properties`. The error is `The option 'android.defaults.buildfeatures.buildconfig' is deprecated ... It was removed in version 9.0 of the Android Gradle plugin.` Step 3 deletes that line.
- The deleted line is safe. App code under `android/app/src` never uses `BuildConfig`. Of the eleven Android plugins in `.flutter-plugins-dependencies`, only `url_launcher_android` uses `BuildConfig`, and its own `build.gradle` turns `buildConfig` on.
- With the line deleted, the trial build passed and `check-no-demo-accounts.py` passed. The log held no Gradle, AGP or Kotlin support warning.
- AGP 9 adds one new warning, and it is allowed: `applies the Kotlin Gradle Plugin, which will cause build failures in future versions of Flutter. Please migrate your app to Built-in Kotlin`. Issue #365 carries that migration. The log also keeps three older lines: `SDK XML version 4` and `source value 8 / target value 8 is obsolete`. Those are allowed too.
- `android.builtInKotlin=false` and `android.newDsl=false` let AGP 9 keep the Kotlin Android plugin and the old DSL. `app/build.gradle.kts` keeps compiling unchanged.

## Steps
1. `mobile/android/gradle/wrapper/gradle-wrapper.properties`: change `gradle-8.14-all.zip` to `gradle-9.3.1-all.zip` in `distributionUrl`. Change nothing else. Do not run `./gradlew wrapper`, because it rewrites `gradlew`, `gradlew.bat` and the jar. Test: the first `grep` in Done when finds the new URL.
2. `mobile/android/settings.gradle.kts`: in the `plugins { }` block, change `id("com.android.application") version "8.11.1" apply false` to `id("com.android.application") version "9.1.0" apply false`. Change nothing else. Test: the second `grep` in Done when finds the new version.
3. `mobile/android/gradle.properties`: delete the line `android.defaults.buildfeatures.buildconfig=true`. Keep the comment `# AGP compatibility for Flutter plugins using older build patterns` and the two lines under it (`android.nonTransitiveRClass=false`, `android.nonFinalResIds=false`). Test: `flutter build apk --debug` in Done when exits 0.
4. Only if the build fails after step 3 on another removed AGP option: delete that one property from `gradle.properties` too. Before you delete it, check the eleven plugins for code that needs it, the same way the Background checked `BuildConfig`. Name the property and the check in your summary. If the failure has another cause, set `status: blocked` and quote the error. Test: the same Done when commands.

## Do not
- Do not migrate to Built-in Kotlin. Do not remove `id("kotlin-android")`, the Kotlin plugin line in `settings.gradle.kts`, or the `kotlin { compilerOptions { } }` block. Do not flip `android.builtInKotlin` or `android.newDsl`. Issue #365 carries that work.
- Do not change the Kotlin version (`2.3.21`).
- Do not pick other versions without a build failure that forces it. If you must fall back, use Gradle 9.1.0 with AGP 9.0.1 and say why.
- Do not pass `--android-skip-build-dependency-validation` or add a property to silence a warning. The version bump must remove the warnings.
- Do not touch `compileSdk = 37`, `minSdk`, `targetSdk`, `ndkVersion` or the two `TODO` comments in `app/build.gradle.kts`.
- Do not edit `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `pubspec.yaml`, `pubspec.lock`, Dart code under `lib/` or `test/`, any golden PNG, or `.github/workflows/ci.yml`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile
grep -n 'gradle-9\.3\.1-all\.zip' android/gradle/wrapper/gradle-wrapper.properties
grep -n 'id("com.android.application") version "9.1.0" apply false' android/settings.gradle.kts
! grep -n 'android.defaults.buildfeatures.buildconfig' android/gradle.properties
flutter pub get
dart format --set-exit-if-changed lib test
flutter analyze --fatal-infos
flutter test
mkdir -p build && flutter build apk --debug 2>&1 | tee build/apk-build.log; test "${PIPESTATUS[0]}" -eq 0
! grep -n -E "Flutter support for your project's (Gradle|Android Gradle Plugin|Kotlin) version" build/apk-build.log
! grep -n -i "will soon be dropped" build/apk-build.log
python3 ../scripts/check-no-demo-accounts.py build/app/outputs/flutter-apk/app-debug.apk
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. In the summary, list every remaining `WARNING` or `warning:` line from `build/apk-build.log`. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
