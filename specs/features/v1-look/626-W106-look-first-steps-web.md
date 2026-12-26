---
issue: 626
story: W106
title: "The first steps of a new administrator are one question at a time"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/onboarding, web/src/features/bootstrap]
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

# W106 · The first steps of a new administrator are one question at a time (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

Two folders in one story, because each holds one short form in the same frame. After this story, W61 (#505) changes what the page of the first pod chief says about the password.

## Outcome
A new administrator meets the look from the first click.

## Acceptance criteria
- [ ] AC1 Each of the three pages opens with its task as the title and has one main button.
- [ ] AC2 Each rule for a password has an icon and words, and shows without colour whether it is met.
- [ ] AC3 The page that makes the first pod chief says after success what to do next, in one card.
- [ ] AC4 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC5 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: one title, one main button, icon and word for a state.

The design reviewer looks first at the three pages in `pages-routes`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/onboarding/ChangePasswordPage.tsx` and `components/ChangePasswordForm.tsx`: the task as title; the button has the whole width.
2. `web/src/features/onboarding/components/PasswordRequirements.tsx`: icon at 20 and words at 14 in `text.primary`; a met rule has the filled check, an open one an empty circle, and a screen reader hears "met" or "not met". Test: `PasswordRequirements.test.tsx`.
3. `web/src/features/onboarding/CompleteProfilePage.tsx`: the main button last, the second one beside it.
4. `web/src/features/bootstrap/CreatePodChiefPage.tsx`: its own title with a colour, its spinner and its plain MUI buttons give way to the frame and to the atom `Button`. After success: one card with the sentence and the button to login. Test: `CreatePodChiefPage.test.tsx`.
5. `web/src/locales/{en,af,zu}/translation.json`, `onboarding.*` and `bootstrap.*`: sentence case, and the two new words of step 2.
6. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--bootstrap-create-pod-chief`, `pages-routes--onboarding-change-password`, `pages-routes--onboarding-complete-profile` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not change a rule for passwords.
- Do not take the temporary password off the page. W61 (#505) does that.
- Do not add or take away an action, a column or a field.
- Do not change a file under `web/src/components` or `web/src/theme`. A shared part that does not fit is a finding for the summary: other pages are being built at the same time.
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
  title: Setting a password
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/pages-routes--onboarding-change-password
  steps:
    - Open the page.
    - Type a new password, letter by letter.
  expect: Each rule changes its icon when it is met, and there is one wide main button.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The page for the first pod chief
  as: super_user
  services: [db, backend, web]
  url: http://localhost:3000/bootstrap/create-pod-chief
  steps:
    - Log in as the super user.
    - Open the address of this check.
  expect: One card with a clear title and one main button shows. When the pod has a chief already, it says so.
  covers: [AC1, AC3, AC4]
```
