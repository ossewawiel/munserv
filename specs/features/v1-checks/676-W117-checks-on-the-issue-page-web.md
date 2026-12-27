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
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [WebIssueChecksNone, WebIssueChecksNoneDark, WebIssueChecksWaiting, WebIssueChecksWaitingDark, WebIssueChecksWaitingOne, WebIssueChecksWaitingOneDark, WebIssueChecksYes, WebIssueChecksYesDark, WebIssueChecksNo, WebIssueChecksNoDark, WebIssueChecksCouldNot, WebIssueChecksCouldNotDark, WebIssueChecksEnded, WebIssueChecksEndedDark, WebIssueChecksFive, WebIssueChecksFiveDark, WebIssueChecksRepairWaiting, WebIssueChecksRepairWaitingDark, WebIssueChecksNobody, WebIssueChecksNobodyDark, WebIssueChecksNobodyNone, WebIssueChecksNobodyNoneDark, WebIssueChecksLoading, WebIssueChecksLoadingDark, WebIssueChecksError, WebIssueChecksErrorDark, WebIssueChecksPlaces, WebIssueChecksPlacesDark, WebIssueChecksTablet, WebIssueChecksTabletDark, WebIssueChecksPhoneNone, WebIssueChecksPhoneNoneDark, WebIssueChecksPhoneWaiting, WebIssueChecksPhoneWaitingDark, WebIssueChecksPhoneWaitingOne, WebIssueChecksPhoneWaitingOneDark, WebIssueChecksPhoneYes, WebIssueChecksPhoneYesDark, WebIssueChecksPhoneNo, WebIssueChecksPhoneNoDark, WebIssueChecksPhoneCouldNot, WebIssueChecksPhoneCouldNotDark, WebIssueChecksPhoneEnded, WebIssueChecksPhoneEndedDark, WebIssueChecksPhoneFive, WebIssueChecksPhoneFiveDark, WebIssueChecksPhoneRepairWaiting, WebIssueChecksPhoneRepairWaitingDark, WebIssueChecksPhoneNobody, WebIssueChecksPhoneNobodyDark, WebIssueChecksPhoneLargeText, WebIssueChecksPhoneLargeTextDark, WebIssueAskAll, WebIssueAskAllDark, WebIssueAskOne, WebIssueAskOneDark, WebIssueAskOneList, WebIssueAskOneListDark, WebIssueAskOneChosen, WebIssueAskOneChosenDark, WebIssueAskWaits, WebIssueAskWaitsDark, WebIssueAskBusy, WebIssueAskBusyDark, WebIssueAskRefused, WebIssueAskRefusedDark, WebIssueAskPhoneAll, WebIssueAskPhoneAllDark, WebIssueAskPhoneOne, WebIssueAskPhoneOneDark, WebIssueAskPhoneOneList, WebIssueAskPhoneOneListDark, WebIssueAskPhoneOneChosen, WebIssueAskPhoneOneChosenDark, WebIssueAskPhoneWaits, WebIssueAskPhoneWaitsDark, WebIssueAskPhoneBusy, WebIssueAskPhoneBusyDark, WebIssueAskPhoneRefused, WebIssueAskPhoneRefusedDark, WebIssueAskPhoneLargeText, WebIssueAskPhoneLargeTextDark]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W117 · An administrator asks for a check on the page of the issue, and reads the answers (Web)

Read `domain/README.md`, `domain/verification.md`, `design/direction.md` and `web/CLAUDE.md` first. This handoff is complete on its own. `web/src/features/verification/` has a dialog, a list and two hooks from before, and no page uses them. This story writes both components anew in the look of the portal and puts them on the page that W108 (#628) made. A check mostly starts by itself (B128, #673), so the page shows one that waits more often than it is used to ask.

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
Match the artboards in `design/canvases/v1-checks/`, each light and `…Dark`; `WebChecksCanvas.json` has their order. The build waits for `design_approved: true`. The cards above the checks belong to W108: match only the row "On site" and the card "Checks on site".
- **Artboards:** `WebIssueChecks*` is the page at 1440 in each state, `…Tablet` at 820, `WebIssueChecksPhone*` at 390. `WebIssueAsk*` and `WebIssueAskPhone*` are the dialog. `…LargeText` has letters at 200%. `WebIssueChecksPlaces` marks the places of W75, W94, W35 and W93: do not build them.
- **Card:** the last one of the page. The button "Ask for a check" is a second button at the right of its title, below `sm` under it and as wide as the card. The first card stays free for W75 and W94. Without any check the button stands in the empty state (icon `HowToReg`), as its one action; for the type `fix` its sentence ends in "if the repair is done". Without a check and without `nextRequest` the same state has no button, and the sentence "You can ask for a check while an issue is reported or fixed." The line that nobody can check, and the note in the dialog, have `InfoOutlined`.
- **A check:** the icon in the colour of the status and the answer in bold, then "Check of a new issue" or "Check of a repair"; the reason and the note; who answered and who was asked, each with its time; the photo at 120 by 90, which opens large in `Modal` with the title "Photo of the check". The name of its button adds the date. From 912 of room inside the card (57em) these are four columns, below it one block. Icons: `HourglassEmpty` and `Help` in `warning`, `CheckCircle` in `success`, `Cancel` in `error`, and `RemoveCircle` in `semantic.issueState.rejected` for one that ended; no text takes their colour.
- **Row "On site":** after the heat. It answers what is open today. While `nextRequest` is there, only answers of `nextRequest.type` count: the newest one with at most two lines of its note, the name and the date; without one "Waits for an answer" when a check of that type waits, else "Nobody has checked it yet", or "Nobody has checked the repair yet" for `fix`. For `fix`, an answer from before the last change to `fixed` does not count. So a fixed issue never shows the yes about the new issue (`WebIssueChecksRepairWaiting`), and an issue that is fixed for the second time never the answer about the first repair. Without `nextRequest` it shows the newest answer of any type, and its last line starts with the kind: "Check of a repair, Sipho Dlamini, Dec 25, 2026"; without an answer "Nobody has checked it yet". When the checks did not load there is no row.
- **Missing parts:** without a name the line is "Answered: <time>", and a person asked without a name is "one ground admin". A `photoId` that is not in the list reads "The photo is no longer there."
- **Dialog:** the number has a form for one: "1 ground admin will be asked." `Select` and `Input` with their names above them. The person is never chosen beforehand, also when there is only one. On a phone it lies at the bottom; when it does not fit, it takes the whole screen and only its middle scrolls. Words of buttons and dates may break.
- **Refusals:** `400` as on `WebIssueAskRefused`; when everybody is asked, without "or this person cannot be asked any more". `403` "You may not ask for a check on this issue." `409` "Nobody can check this issue any more." Else "The server did not answer. Try again."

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
3. `web/src/features/verification/components/VerificationHistory.tsx`: written anew, as the canvas shows. It takes the checks and the photos, and fetches nothing. Use `VERIFICATION_RESULT_LABELS` and `VERIFICATION_REASON_LABELS`: today it looks up the wire value and finds no text. `confirmed` means two things, so give `t` the type as `context`: "The problem is there", "The repair is done". Test and stories (new): each state above, a photo that is gone, a name that is absent.
4. `web/src/features/verification/components/RequestVerificationDialog.tsx`: written anew on the dialog of W104 (#624). It takes `nextRequest`, whether one waits, the problem, and the two callbacks. It keeps the `nextRequest` it opened with: the page asks again every 15 seconds, and typed words must not go. Test and stories (new): both kinds of asking, no choice yet, one waits, busy, each refusal, and what was typed stays.
5. `web/src/features/issues/IssueDetailPage.tsx`: the list, the button, and the row in `IssueFacts.tsx`. `web/src/features/verification/onSiteAnswer.ts` (new) holds the rule of the row, with `onSiteAnswer.test.ts`: each sentence above, a fixed issue whose only answer is about the new issue, and one that was reopened and fixed again. After a request `useFeedback` says "The check was asked for"; after a refusal the checks load again. When the checks do not load, the rest of the page works. Test: `IssueDetailPage.test.tsx` (new, unless another story made it): from the click to the new check, a refusal, no `nextRequest`, an empty `people`.
6. `web/src/locales/{en,af,zu}/translation.json`, `verification.*`: the page says "check on site" and "ground admin". Delete `modeNearestAuto` and `modeFirstCome` and every key that is not used any more. Take the English words from the artboards: `cannotFind` is "Could not find it", not "Issue location unclear". Not on an artboard: `notFixed` "The repair is not done", `notAnIssue` "This is not a problem".
7. When nothing imports `@mui/lab` any more, `pnpm remove @mui/lab`. `design/registry/web.md`: a row for each component. `scripts/console/smoke.yaml`: one journey, from asking to the check that waits. Take the baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--issue-detail` and the new stories may differ.

## Do not
- Do not read the sector settings or the list of ground admins here. A sector admin gets `403` from the first, and only the server knows who may check this issue.
- Do not say that the nearest person is asked (in v1 everybody is), and do not show a response rate.
- Do not work out from the state whether a check can be asked for. `nextRequest` says it.
- Do not change the state from the answer of a check. The server has done it, and closing an issue stays a decision.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build && pnpm test:visual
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
    - Log in as the sector admin, open the address above, and ask for a check. Press the button once more, read the dialog, and close it.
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
    - Open the issue of E1, press the button to ask, choose Sipho Dlamini and send it.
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
