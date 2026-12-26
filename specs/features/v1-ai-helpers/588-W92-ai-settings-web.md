---
issue: 588
story: W92
title: "The pod chief looks after the AI key in Pod Settings"
platform: web
status: pending
depends_on: [587, 636]
touches: [web/src/features/pod-settings, web/src/locales, design/registry/web.md, scripts/console/smoke.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W92 · The pod chief looks after the AI key in Pod Settings (Web)

Read `domain/README.md`, `domain/ai-helper.md` and `web/CLAUDE.md`, and `domain/privacy-notice.md` first. This handoff is complete on its own.

Pod Settings has sections for the identity, the boundaries and the support access. This adds one for the AI helpers. The hooks come from W91 (#587).

## Outcome
A pod chief who has never seen an API key gets the helpers going, and always knows what they cost.

## Acceptance criteria
- [ ] AC1 Without a key the section says in plain words what the helpers do, that they send photos to an AI service, and what the pod chief needs. A key can be saved.
- [ ] AC2 With a key it shows the last four characters, the day it was saved, the limit, and what today has cost. The key can be tested, replaced and removed. Removing asks first and says what stops.
- [ ] AC3 The answer of a test reads as a sentence that says what to do next, for each of the results.
- [ ] AC4 When the helpers are off although there is a key, the section says why and what to do: the notice, the limit, a refused or an unreadable key. When the server has no secret, it says who must act, and the key field is closed.
- [ ] AC5 The key field hides what is typed, is empty after saving, and the browser does not offer to remember it. A limit outside $0.10 to $100.00 is refused before it is sent.
- [ ] AC6 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-ai-helpers/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed in the section on Pod Settings: no key; no key and no server secret; a working key with the helpers on; a key with the helpers off because of the privacy notice; limit reached; key refused; key unreadable; each answer of the test; the question before removing; loading and error.

## Contract
Through W91 (#587). The page is for the pod chief only, as today.

## Steps
1. `web/src/features/pod-settings/ai/AiHelpersSection.tsx` (new): reads the account and chooses the state. Loading and an error with Retry are states too. Test: one for each state of the key and each reason.
2. `web/src/features/pod-settings/ai/AiKeyForm.tsx` (new): `type="password"`, `autoComplete="off"`, a name that password managers do not know, empty after success and after a refusal. Test: with typing and with paste.
3. `web/src/features/pod-settings/ai/DailyLimitForm.tsx` and `RemoveAiKeyDialog.tsx` (new), with tests: 0.09, 0.10, 100, 100.01, a comma, an empty field.
4. `web/src/features/pod-settings/PodSettingsPage.tsx`: the section above the support access. Test: `PodSettingsPage.test.tsx`.
5. Costs are written with `Intl.NumberFormat` in the user's language: under one cent as "less than $0.01".
6. `web/src/locales/{en,af,zu}/translation.json` under `podSettings.ai.*`, `design/registry/web.md`, stories for each state, a journey in `scripts/console/smoke.yaml`. Take the baselines from CI.

## Do not
- Do not add a switch for the helpers. Without a key they are off.
- Do not show a button that reveals the key. The server does not have it to give.
- Do not promise that the AI is right, and do not call it an assistant. Use the words of `domain/ai-helper.md`.
- Do not write the name of the AI model on this page. It can change without the pod chief.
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
  title: A key is saved, tested and shown with four characters
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - "`python3 scripts/fake-ai.py --background`"
    - Log in as the pod chief and open the address above.
    - Paste sk-ant-test-0000000000000000wXyZ as the key and save it.
    - Press the button that tests the key.
  expect: The page shows only wXyZ, the field is empty, and a sentence says that the key works.
  covers: [AC1, AC2, AC3, AC5]
- id: E2
  title: A refused key says what to do
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - "`python3 scripts/fake-ai.py --background --refuse-key`"
    - Test the key again.
    - Remove the key and read the question before you confirm.
  expect: The page says that the service refused the key and asks for a new one, and after removing it shows the start again.
  covers: [AC2, AC3, AC4]
- id: E3
  title: The limit has bounds
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - Set the daily limit to 0.05 and save.
    - Set it to 2.50, save, and load the page again.
  expect: The first is refused with the allowed range, and the second stays after loading.
  covers: [AC2, AC5]
```
