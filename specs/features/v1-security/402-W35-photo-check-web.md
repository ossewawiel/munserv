---
issue: 402
story: W35
title: "The issue page shows an administrator the photo check"
platform: web
status: pending
depends_on: [399, 628]
touches: [web/src/features/issues, web/src/locales, design/registry/web.md, domain/language.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W35 · The issue page shows an administrator the photo check (Web)

Read `domain/README.md` and `domain/photo.md` (the section on photo facts and the photo check) first. This handoff is complete on its own.

## Outcome
An administrator who opens an issue sees whether each photo was taken near it and shortly before it was sent.

## Acceptance criteria
- [ ] AC1 The issue page shows, for each photo, the place result and the time result of the photo check.
- [ ] AC2 A result that differs says by how much: the distance, or how long before the upload the photo was taken.
- [ ] AC3 An unknown result reads as missing information, not as a warning.
- [ ] AC4 When the photo check does not load, the photos still show.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer. States needed on the issue page: both results match, the place differs, the time differs, both unknown, and several photos with different results. The artboard decides where the check stands (beside the carousel, in the full-screen view, or both), the words and the colours.

## Contract
`GET /api/v1/issues/{issueId}/photos` (`listIssuePhotos`, from B20) gives a list, in the order of `photoUrls` on the issue:
```json
[{"id": "…", "url": "…", "thumbnailUrl": "…", "sortOrder": 0, "createdAt": "2026-01-15T10:30:00Z",
  "check": {"place": "differs", "time": "matches", "distanceMeters": 1240, "minutesBeforeUpload": 3}}]
```
`place` and `time` are `matches`, `differs` or `unknown`. `distanceMeters` is absent when the place is unknown, `minutesBeforeUpload` when the time is unknown. The minutes are negative for a photo taken after the upload.

## Steps
1. `web/src/features/issues/types.ts`: `PHOTO_CHECK_RESULTS` as an `as const` array with its union, `PhotoCheck` and `IssuePhoto`. `domain/language.yaml`, `photo`: add the names under `typescript`.
2. `web/src/features/issues/api.ts`: `getPhotos(id)`. `hooks.ts`: `useIssuePhotos(id)` with the key `['issues', id, 'photos']`. Test: `hooks.test.tsx`.
3. `web/src/features/issues/components/PhotoCheckInfo.tsx` (new) with a test and a story for each state above. It takes one `check` and fetches nothing. Test each result, the distance in metres below 1 km and in kilometres above it, the time in minutes, hours or days, and a photo taken after the upload.
4. `web/src/features/issues/IssueDetailPage.tsx`, and `PhotoCarousel.tsx` when the artboard puts the check there: match a photo and its check by `url`, not by position. Test (`IssueDetailPage.test.tsx`, new): the check shows for each photo, and the photos show without it when the request fails.
5. `web/src/locales/{en,af,zu}/translation.json`: the texts under `issues.photoCheck.*`.
6. `design/registry/web.md`: a row for `PhotoCheckInfo`. Take the baselines from CI, as `web/CLAUDE.md` says.

## Do not
- Do not call the check proof, and do not write "fake" or "fraud". A sender can change what a file hides, and many phones write no place.
- Do not work out the results in the browser. The server owns the limits.
- Do not block a state change because of the check.
- Do not add the check to the issue list, the map or the app.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: An old photo shows that its time does not fit
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/550e8400-e29b-41d4-a716-446655440100
  steps:
    - Copy a photo that your phone took more than two days ago to your computer.
    - Get John's token at http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and paste it in Authorize.
    - Execute uploadPhoto at http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto with the id 550e8400-e29b-41d4-a716-446655440100 and that photo.
    - Log in to the portal as the sector admin and open the page above.
  expect: The new photo shows that its time does not fit the report, and says how long before the upload it was taken.
  covers: [AC1, AC2]
- id: E2
  title: A photo without hidden data does not alarm
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/550e8400-e29b-41d4-a716-446655440101
  steps:
    - Log in as the sector admin and open the page above.
  expect: The photo shows that its time and place are not known, and it does not look like a warning.
  covers: [AC3]
```
