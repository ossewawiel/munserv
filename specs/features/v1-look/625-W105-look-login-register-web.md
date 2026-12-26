---
issue: 625
story: W105
title: "Login and register are one clear card each"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/auth, web/src/components/molecules/LoginForm.tsx, web/src/components/molecules/RegisterForm.tsx]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W105 · Login and register are one clear card each (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The frame around these pages is done by W98 (#618), the fields and buttons by W99 (#619). After this story, W34 (#401), W53 (#458) and W62 (#506) add their parts to these pages.

## Outcome
The two public pages follow the look down to the last line.

## Acceptance criteria
- [ ] AC1 The login page has one title, two fields and one main button of full width. Everything else on it is quieter.
- [ ] AC2 The register page groups its fields under three card titles, in one column on a phone and two on a wide screen, with one main button at the end.
- [ ] AC3 The message after signing up says in one sentence what happens next.
- [ ] AC4 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC5 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: one title, one main button, fields with a clear border.

The design reviewer looks first at `pages-routes--login`, `pages-routes--register`, `molecules-loginform`, `molecules-registerform`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/components/molecules/LoginForm.tsx` and `RegisterForm.tsx` are used by these two pages only, so this story may change them, and no other shared part. `LoginForm`: the button has the whole width, and the quick login for demo builds stays below it.
2. `RegisterForm.tsx`: the three groups with `h6` titles, a gap of 24 between groups; "Get Location from Map" is a second button, not a main one. The labels are in sentence case.
3. `web/src/features/auth/LoginPage.tsx`: the link to register is a quiet button. `web/src/features/auth/RegisterPage.tsx`: the message after signing up is a card with an icon on its square, the sentence, and the button back to login.
4. `web/src/locales/{en,af,zu}/translation.json`, `auth.*`: titles and labels in sentence case, such as "Welcome back" in place of "Hi, Welcome Back". The meaning stays.
5. Tests: `LoginPage.test.tsx`, `RegisterPage.test.tsx`, `LoginForm.test.tsx`, `RegisterForm.test.tsx`: only a changed word may change a test.
6. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--login`, `pages-routes--register` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not add a link to a forgotten password or to a privacy notice. W62 (#506) and W53 (#458) bring them.
- Do not make the login download larger. `pnpm budgets` must not get worse, when it exists.
- Do not add or take away an action, a column or a field.
- Do not change any other file under `web/src/components`, and none under `web/src/theme`. A shared part that does not fit is a finding for the summary: other pages are being built at the same time.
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
  title: The login page has one main button
  as: none
  services: [web]
  url: http://localhost:3000/login
  steps:
    - Open the page.
    - Make the window as narrow as a phone.
  expect: One card with a title, two fields and one wide red button shows, also on the narrow window.
  covers: [AC1, AC4]
- id: E2
  title: Signing up works as before
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/register
  steps:
    - Fill in all fields with made-up details.
    - Pick the place on the map.
    - Send it.
  expect: The three groups are easy to tell apart, and one sentence says what happens next.
  covers: [AC2, AC3, AC4]
```
