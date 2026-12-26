---
issue: 676
story: W117
title: "An administrator asks for a check on the page of the issue, and reads the answers"
platform: web
status: pending
depends_on: [675, 628]
touches: [web/src/features/issues, web/src/features/verification, web/src/shared/types/verification.ts, web/src/test/mocks, web/src/locales, design/registry/web.md, scripts/console/smoke.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W117 · An administrator asks for a check on the page of the issue, and reads the answers (Web)

Read `domain/README.md`, `domain/verification.md`, `design/direction.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

`web/src/features/verification/` has a dialog, a list and two hooks from before, and no page uses them. This story writes both components anew in the look of the portal and puts them on the page that W108 (#628) made. A check mostly starts by itself (B128, #673), so the page shows one that waits more often than it is used to ask.

## Outcome
An administrator sees what a ground admin found on site, and can send somebody.

## Acceptance criteria
- [ ] AC1 The page of an issue shows each check on site: whether it was about a new issue or a fix, who was asked, the answer, who gave it, the reason, the note, the photo and the times. One that waits stands first and says since when. Without any, the page says so.
- [ ] AC2 While the server offers a request, the administrator can ask for a check, with a message if they like. In a sector where an administrator chooses, the dialog lists the people who can be asked and works only after a choice. In every other sector it says how many people will be asked.
- [ ] AC3 When a check waits already, the dialog says that the new request takes its place.
- [ ] AC4 When nobody can be asked, the page says so and offers no request. In a state without a check it offers none either, and the earlier checks stay.
- [ ] AC5 After a request and after a change of the state, the page shows the new check without a reload. A refusal stays in the dialog, in plain words, and keeps what was typed.
- [ ] AC6 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, no unused part from before is left, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-checks/`. Draw it by `design/direction.md`, on the page of W108. The row "On site" in `signpost-web-issue` shows the place of the newest answer. The build waits for an approved canvas.

States needed, in light and dark: no check yet; one that waits, for everybody and for one person; a yes with a note and a photo; a no; one that could not be done, with its reason; one that ended without an answer; five checks in a row; nobody can be asked. The dialog: for everybody, with a choice of one of six, while one waits, while it works, and refused. Both at 390 wide. The button to ask is a second button: the next state stays the main one. Leave the places beside it that W75 (#542) and W94 (#590) need.

## Contract
From B130 (#675), `GET /issues/{issueId}/verifications`; a field without a value is absent:
```json
{"items": [{"id": "…", "issueId": "…", "verificationType": "existence", "status": "completed", "result": "confirmed",
            "assignedTo": "…", "assignedToName": "…", "verifiedBy": "…", "verifiedByName": "…", "reason": "…",
            "note": "…", "photoId": "…", "requestedAt": "…", "respondedAt": "…"}],
 "nextRequest": {"type": "existence", "mode": "admin_assigns", "people": [{"memberId": "…", "name": "…"}]}}
```
`POST /issues/{issueId}/request-verification` takes `{type, assignTo?, message?}` and answers the new verification. Refusals: `400` `VALIDATION_ERROR` (the state changed, or the person cannot be asked any more), `403` `FORBIDDEN`, `409` `CONFLICT` (nobody can be asked), all as `{"error": {"code", "message"}}`. `GET /issues/{issueId}/photos` gives `[{"id", "url", "thumbnailUrl", …}]`; a check's `photoId` is one of these ids.

## Steps
1. `web/src/shared/types/verification.ts`: `NextRequest`, `AskablePerson` and `nextRequest?` on `VerificationHistoryResponse`. Delete `VERIFICATION_REASONS`. `web/src/test/mocks/handlers.ts`: the mock answers in the shape above, so that types and mock agree.
2. `web/src/features/verification/hooks.ts`: `useVerificationHistory` asks again every 15 seconds while the page is in front, because a check starts a moment after a change and an answer comes at any time. `useRequestVerification` stops loading messages again. `web/src/features/issues/hooks.ts`: `useUpdateIssueState` also loads `['verifications', id]` again. The photo comes from `useIssuePhotos(id)`: W35 (#402) makes it in `features/issues/hooks.ts`; when it is not there, add it with the key `['issues', id, 'photos']`. Test: both `hooks.test.tsx`.
3. `web/src/features/verification/components/VerificationHistory.tsx`: written anew, as the canvas shows. It takes the checks and the photos, and fetches nothing. Use `VERIFICATION_RESULT_LABELS` and `VERIFICATION_REASON_LABELS`: today it looks up the wire value and finds no text. Test and stories (new): each state above, a photo that is gone, a name that is absent.
4. `web/src/features/verification/components/RequestVerificationDialog.tsx`: written anew on the dialog of W104 (#624). It takes `nextRequest`, whether one waits, the problem, and the two callbacks. Test and stories (new): both kinds of asking, no choice yet, one waits, busy, each refusal, and what was typed stays.
5. `web/src/features/issues/IssueDetailPage.tsx`: the list and the button. When the checks do not load, the rest of the page works. Test: `IssueDetailPage.test.tsx` (new, unless another story made it): from the click to the new check, a refusal, no `nextRequest`, an empty `people`.
6. `web/src/locales/{en,af,zu}/translation.json`, `verification.*`: the page says "check on site" and "ground admin". Delete `modeNearestAuto` and `modeFirstCome` and every key that is not used any more. `cannotFind` is "Could not find it", not "Issue location unclear".
7. When nothing imports `@mui/lab` any more, `pnpm remove @mui/lab`. `design/registry/web.md`: a row for each component. `scripts/console/smoke.yaml`: one journey, from asking to the check that waits. Take the baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--issue-detail` and the new stories may differ.

## Do not
- Do not read the sector settings or the list of ground admins here. A sector admin gets `403` from the first, and only the server knows who may check this issue.
- Do not say that the nearest person is asked. In v1 everybody is.
- Do not work out from the state whether a check can be asked for. `nextRequest` says it.
- Do not change the state from the answer of a check. The server has done it, and closing an issue stays a decision.
- Do not show a response rate.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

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
  title: Asking for a check, and reading the answer
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/550e8400-e29b-41d4-a716-446655440103
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Log in as the sector admin, open the address above, and ask for a check.
    - Press the button to ask once more, read the dialog, and close it.
    - 'At http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin log in with {"email": "sipho.dlamini@example.com", "password": "Ground456"}, and paste the token under Authorize.'
    - Find this issue at http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications, and copy the verificationId.
    - 'At http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification send {"verificationId": "<id>", "result": "cannot_verify", "reason": "wrong_location", "note": "Nothing at the pin"}.'
    - Wait 15 seconds on the page of the issue.
  expect: The check waits at once, the dialog says that a new request replaces it, and then Sipho's answer shows with reason and note.
  covers: [AC1, AC2, AC3, AC5]
- id: E2
  title: Choosing who goes
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/sector
  steps:
    - Log in as the sector chief, set the mode for new issues to Admin assigns Ground Admin, and save.
    - Open the issue of E1 and press the button to ask.
    - Choose Sipho Dlamini and send it.
    - Set the mode back to Notify all Ground Admins, and save.
  expect: The dialog cannot be sent before a choice, and then the page says that Sipho was asked.
  covers: [AC2]
- id: E3
  title: When there is nobody to ask
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/ground-admins
  steps:
    - Log in as the sector admin, and put Sipho Dlamini on hold.
    - Open the issue of E1, and then an issue that is in progress.
    - Make Sipho active again.
  expect: The first page says that nobody can check it, the second one offers no check, and the answers of before are still there.
  covers: [AC4]
```
