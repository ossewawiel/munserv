---
issue: 476
story: I17
title: "The street map background weighs 150 KB or less"
platform: infra
status: completed
depends_on: []
touches: [web/public/assets, web/src/theme, web/src/components/templates, mobile/assets, mobile/pubspec.yaml, mobile/lib/shared/widgets/map_background.dart]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - web/public/assets/
  - web/src/theme/mapBackground.ts
  - web/src/components/templates/AuthLayout.tsx
  - web/src/components/templates/DashboardLayout.tsx
  - mobile/assets/
  - mobile/lib/shared/widgets/map_background.dart
  - mobile/test/goldens/golden_test_helper.dart
  - mobile/test/goldens/goldens/
  - specs/features/v1-performance/map-before-after.webp
tests_added:
  - web/src/theme/mapBackground.test.ts
  - mobile/test/shared/widgets/map_background_test.dart
---

# I17 · The street map background weighs 150 KB or less (Infra)

Read `web/CLAUDE.md` and `mobile/CLAUDE.md` first. The main session builds this story, in one PR for both platforms, so that every image change of the milestone is judged once. The owner fixed the picture: same map, same look, smaller file.

Today `web/public/assets/vintage-map.jpg` and `mobile/assets/vintage-map.jpg` are the same file: 17,837,924 bytes, 8284 by 5225, grey. The portal draws it under a tint of 85%, the app under 90%. `ui` is false, because no design changes.

A tall screen shows only the middle of the picture, enlarged. So a phone gets its own cut of that middle: under `cover` and `center`, a cut of 3:4 shows the same part of the map on every screen that is 3:4 or narrower.

## Outcome
The same map loads in a blink.

## Acceptance criteria
- [ ] AC1 The background looks the same in the portal and in the app: the same map, the same part of it and the same tint.
- [ ] AC2 Each map file is 150 KB or less, and a browser or a phone loads one of them.
- [ ] AC3 The portal shows the map in a browser that does not know AVIF.
- [ ] AC4 The two 17.8 MB files and the unused screenshot in `mobile/assets` are gone.
- [ ] AC5 The PR shows pictures from before and after with the difference in numbers. No visual or golden baseline changes, or the project owner approves the ones that do.

## Contract
The files, encoded by the planner with `sharp` 0.35 from the original:

| File | Pixels | Setting | Size |
|---|---|---|---|
| `vintage-map-landscape.avif` | 1600 by 1009 | quality 25, effort 6 | 134 KB |
| `vintage-map-landscape.webp` | 1600 by 1009 | quality 1, effort 6 | 138 KB |
| `vintage-map-portrait.avif` | 1200 by 1600 | quality 20, effort 6 | 120 KB |
| `vintage-map-portrait.webp` | 1200 by 1600 | quality 1, effort 6 | 141 KB |

Difference after the tint of 85%, in grey levels of 255, on five screens from 390 by 844 to 1920 by 1080: 1.7 to 4.4 on average, 38 at most. The visual gate counts a pixel from about 53, so no baseline should move.

## Steps
1. Encode the four files with a script in the scratch folder, not in the repository. Turn off `limitInputPixels`, use `greyscale()` and the kernel `lanczos3`. The portrait cut is `extract({ left: 2183, top: 0, width: 3919, height: 5225 })`. Quality 1 is right for this picture: the tint hides the loss.
2. `web/public/assets/`: add the four files and delete `vintage-map.jpg`.
3. `web/src/theme/mapBackground.ts` (new): `mapBackground(tint: string)` returns the `sx` for the background: the gradient of the tint over `image-set(url(….avif) type("image/avif"), url(….webp) type("image/webp"))`, and the portrait files inside `@media (max-aspect-ratio: 3/4)`. Size, position and attachment as today. Use it in `AuthLayout.tsx` (light and dark) and `DashboardLayout.tsx` (light only). Test: `mapBackground.test.ts`.
4. `mobile/assets/`: add the two WebP files. Delete `vintage-map.jpg` and `Screenshot_20260109_104448_Maroela Media.jpg`; nothing names that screenshot. The app does not take AVIF, because Flutter cannot read it on every phone.
5. `mobile/lib/shared/widgets/map_background.dart`: the portrait file when `MediaQuery.sizeOf(context)` is 3:4 or narrower, else the landscape file. That size does not change when the keyboard opens. Test: `mobile/test/shared/widgets/map_background_test.dart`, both sizes.
6. Proof for the reviewer, in the PR body: for 390 by 844, 768 by 1024, 1280 by 800 and 1920 by 1080, the old and the new background with the tint, side by side, and the average and largest difference. Add the size of the debug APK before and after.
7. Wait for the visual job of CI and the goldens. If an image moves, look at it, take the new ones from CI (`web/CLAUDE.md`), and say in the PR which moved and why. Those need the owner's `design-approved` label.

## Do not
- Do not cut the picture in another way, sharpen it, colour it or draw it again.
- Do not touch the copies under `design/`. The canvases use them.
- Do not add a preload to `index.html`. The trial reached 2.0 s without one.
- Do not change a tint or a layout. The new look does that.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
pnpm --dir web lint && pnpm --dir web typecheck && pnpm --dir web test:run && pnpm --dir web build
cd mobile && dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The login page of the portal looks the same
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Open the page on a computer with a wide window.
    - Compare the streets behind the form with specs/features/v1-performance/map-before-after.webp.
    - Make the window tall and narrow, as on a phone.
    - Compare again.
  expect: The map shows at once, in full, with the same streets at the same places as before.
  covers: [AC1, AC5]
- id: E2
  title: The app looks the same
  as: member
  services: [db, backend, mobile]
  url: http://localhost:3000/login
  steps:
    - Leave the browser. Install the app on the phone and open it.
    - Look at the map behind the login page.
    - Tap a field, so that the keyboard opens.
  expect: The map looks as before. When the keyboard opens it stays sharp, and shrinks a little to fit the smaller space.
  covers: [AC1]
```
