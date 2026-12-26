---
issue: 589
story: W93
title: "The issue page says whether a photo looks right or needs a look"
platform: web
status: pending
depends_on: [402, 582]
touches: [web/src/features/issues, web/src/locales, design/registry/web.md, domain/language.yaml]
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

# W93 · The issue page says whether a photo looks right or needs a look (Web)

Read `domain/README.md`, `domain/photo-check.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

W35 (#402) shows the time and the place of each photo on the issue page with `PhotoCheckInfo` and `useIssuePhotos`. This story puts the result and the other reasons there.

## Outcome
One quiet word per photo, and the reasons for whoever wants them.

## Acceptance criteria
- [ ] AC1 Each photo that needs a look says so, with every reason in plain words. The distance and the time stay beside the reasons they belong to.
- [ ] AC2 A photo that looks right says so quietly. A photo that nobody has looked at yet shows neither, and no error and no waiting sign.
- [ ] AC3 A reason by AI says that an AI helper noticed it, with the date. A reason by code does not.
- [ ] AC4 No text accuses anybody. The page offers no action because of a result.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-ai-helpers/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed on the issue page: needs a look with one reason of each kind and with three; looks right; no result; several photos with different results. It continues the canvas of W35 (#402).

## Contract
From B121 (#581) and B122 (#582), on each entry of `GET /issues/{issueId}/photos`:
```json
"check": {"result": "needs_a_look", "reasons": ["place_differs", "unrelated"], "place": "differs", "time": "matches",
          "distanceMeters": 1240, "minutesBeforeUpload": 3, "content": {"checkedAt": "…", "model": "claude-haiku-5-5"}}
```
`result`: `looks_right`, `needs_a_look` or left out. `reasons`: `place_differs`, `time_differs`, `reused`, `unrelated`, `other_problem`, `unclear`, `photo_of_screen`. `content` is left out when there was no content check.

## Steps
1. `web/src/features/issues/types.ts`: the two results and the seven reasons as `as const` arrays, and the new keys on the check. `domain/language.yaml`, `photo-check`: the names under `typescript`.
2. `web/src/features/issues/components/PhotoCheckInfo.tsx`: the result first, then the reasons. It still takes one check and fetches nothing. An unknown reason from a newer server shows nothing and does not break the page. Test: each reason, three reasons at once, `looks_right`, none, and the old answer without `result`.
3. `web/src/features/issues/IssueDetailPage.tsx`: only when the canvas asks for something outside the photo, such as a line above the pictures. Test: `IssueDetailPage.test.tsx`.
4. The texts under `issues.photoCheck.*`, `design/registry/web.md`, and stories for each state. Take the baselines from CI.

## Do not
- Do not write fake, fraud, verified, or a percentage.
- Do not use the colour of an error for `needs_a_look`. It is a reason to open the photo, nothing more.
- Do not show the name of the model. The date and "AI helper" are enough.
- Do not add the result to the list of issues, the map or a filter. No exit asks for it.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
pnpm test:visual
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A photo of something else needs a look
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - "`python3 scripts/fake-ai.py --background --photo-check unrelated`"
    - 'As John Doe, send {"type": "pothole", "sectorId": "550e8400-e29b-41d4-a716-446655440001", "latitude": -26.1381, "longitude": 27.9846} at http://localhost:8080/swagger-ui/index.html#/Issues/createIssue.'
    - Upload a picture to it at http://localhost:8080/swagger-ui/index.html#/Photos/uploadPhoto.
    - Wait ten seconds, log in to the portal as the sector admin and open the new issue.
  expect: The photo says that it needs a look, that an AI helper noticed it shows no problem, and since when.
  covers: [AC1, AC3, AC4]
- id: E2
  title: A picture that nobody looked at is quiet
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/550e8400-e29b-41d4-a716-446655440101
  steps:
    - Log in as the sector admin and open the address above, an issue of the seed.
  expect: The photo has no result, no warning and no waiting sign.
  covers: [AC2]
```
