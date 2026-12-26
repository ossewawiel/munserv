---
issue: 458
story: W53
title: "People read and accept the privacy notice when they register"
platform: web
status: pending
depends_on: [449, 457, 625]
touches: [web/src/features/privacy, web/src/features/auth, web/src/components/molecules, web/src/App.tsx, web/src/locales, web/e2e, design/registry/web.md, scripts/console/smoke.yaml]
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

# W53 · People read and accept the privacy notice when they register (Web)

Read `domain/README.md`, `domain/privacy-notice.md` and `domain/consent.md` first. This handoff is complete on its own.

It uses `usePrivacyNotice`, `RegisterProblem` and the two fields of W52 (#457), and the routes of B50 (#448) and B51 (#449).

## Outcome
Nobody registers through the portal without having the notice in front of them, and the server gets the version that they saw.

## Acceptance criteria
- [ ] AC1 `/privacy` shows the notice without a login, in the language of the portal, and the reader can switch between English, Afrikaans and isiZulu there.
- [ ] AC2 The login page and the registration form link to the notice. Opening it from the form keeps what the person typed.
- [ ] AC3 The form cannot be sent before the person accepts the notice, and says so at the field. The box is empty at the start.
- [ ] AC4 The request carries the version and the language of the text that was on the screen.
- [ ] AC5 When the server says that the notice changed, the form loads the new one, empties the box, says why, and keeps the other fields. When the notice cannot be loaded, the form cannot be sent and offers to try again.
- [ ] AC6 The texts around the notice exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-privacy/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the notice page in each language, loading and error; the form with the notice not yet accepted, accepted, missing on submit, and with a notice that changed while the form was open; the form when the notice cannot be loaded. The artboard decides whether the notice opens inside the form, in a dialog or as a page.

## Contract
Through W52 (#457): `usePrivacyNotice(language)` gives `{version, language, title, sections: [{heading, text}]}`; an empty line in `text` separates paragraphs. `useRegisterMember` takes `noticeVersion` and `noticeLanguage`, and gives a `RegisterProblem`.

## Steps
1. `web/src/features/privacy/components/PrivacyNoticeText.tsx` (new): title, sections and paragraphs as plain text with real headings, the language of the text in `lang`, and the choice of language. Loading and error with `LoadingSkeleton` and `ErrorState`. Test: `PrivacyNoticeText.test.tsx`: paragraphs, `lang`, a switch of language, HTML in the text shows as text.
2. `web/src/features/privacy/PrivacyPage.tsx` (new) in `AuthLayout`, and the public route `/privacy` in `web/src/App.tsx`. Test: `PrivacyPage.test.tsx`, without a login.
3. `web/src/components/molecules/RegisterForm.tsx`: the notice and a required box, with `react-hook-form`. The form gets the notice as a prop and gives back its version and language with the data. Test: `RegisterForm.test.tsx` for AC3 and AC4.
4. `web/src/features/auth/RegisterPage.tsx`: reads the notice, passes it on, and handles `notice_outdated` as AC5 says. Test: `RegisterPage.test.tsx`: a changed notice empties the box and keeps the name; a notice that fails to load.
5. `web/src/features/auth/LoginPage.tsx`: the link. Test: `LoginPage.test.tsx`.
6. `web/src/locales/{en,af,zu}/translation.json` under `privacy.*`, stories for the text, the page and the form, and rows in `design/registry/web.md`. `scripts/console/smoke.yaml`: a journey that opens `/privacy`. `web/e2e/registration.spec.ts`: accept the notice, and answer the notice route in its mocks. Take the baselines from CI.

## Do not
- Do not tick the box for the person, and do not take "sent the form" as acceptance.
- Do not write what the notice says into `translation.json`, also not a summary.
- Do not promise in any text where data is stored.
- Do not render the text as HTML or Markdown.
- Do not add a consent for administrators. The question who needs one is open (`spec.md`).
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
  title: The notice can be read in three languages without a login
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/privacy
  steps:
    - Open the address above without logging in.
    - Switch to Afrikaans, then to isiZulu.
  expect: The notice shows in each language and says that it is a placeholder.
  covers: [AC1]
- id: E2
  title: The form asks for the notice and keeps your answers
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/register
  steps:
    - Fill in the whole form with a new email, but do not accept the notice.
    - Send the form.
    - Open the notice from the form, and come back.
    - Accept the notice and send the form.
  expect: The first try is refused at the notice, your answers are still there, and the second try succeeds.
  covers: [AC2, AC3]
- id: E3
  title: The server has the version and the language that you saw
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/register
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select notice_version, notice_language, accepted_at from consents order by accepted_at desc limit 1"`'
  expect: The row has the version placeholder-1, the language you read, and the time of E2.
  covers: [AC4]
- id: E4
  title: Without a notice nobody can register
  as: none
  services: [web]
  url: http://localhost:3000/register
  steps:
    - Open the address above, then stop the backend.
    - Load the page again.
  expect: The form cannot be sent, says that the notice did not load, and offers to try again.
  covers: [AC5]
```
