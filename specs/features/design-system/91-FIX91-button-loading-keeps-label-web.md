---
issue: 91
story: FIX91
title: "Button atom keeps its label while loading and shows the spinner as its start icon"
platform: web
status: pending
depends_on: []
touches:
  - web/src/components/atoms
  - web/e2e/visual
ui: true
user_facing: true
eyeball_exempt: []
design_canvas: "https://claude.ai/code/artifact/1f658255-0e88-48ac-ab86-1be239115d50"
design_artboards:
  - design/canvases/pod-chief-mvp/pod-settings/IdentitySaving.dc.html
  - design/canvases/pod-chief-mvp/pod-settings/LogoUploading.dc.html
design_approved: false
created_by: feature-planner
created_at: "2026-12-07"
files_changed: []
tests_added: []
---

# FIX91 · Button atom keeps its label while loading (Web)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so. Title `fix(web): Button keeps its label while loading (#91)`; the PR body says `Plan step: none` and `Closes #91`.

## Outcome
A loading `Button` keeps its own translated label and shows a 16px spinner in the start-icon slot. It no longer replaces the label with the hardcoded English `Loading...`.

## Acceptance criteria
The issue has no checklist; these are the clauses of its "Fix" sentence, one per criterion.
- [ ] AC1: Keep `children` while loading.
- [ ] AC2: Render the spinner as `startIcon`.
- [ ] AC3: Drop the literal string.
- [ ] AC4: Update the Button stories and baselines.

## Visual (ui stories only)
- `IdentitySaving.dc.html`: the loading button anatomy. The label stays, a 16px `CircularProgress` (`color="inherit"`) sits in the start-icon slot, and the button is disabled.
- `LogoUploading.dc.html`: a button that has its own `startIcon` shows the spinner in that slot while in flight, in place of its icon.
- `design/canvases/quick-login/QuickLoginSigningIn.dc.html` draws `Loading...` on the login button. Its annotation says this records the old behaviour. After this story the button reads the caller's label (`Signing in...`). That change is intended. Do not edit the canvas.

## Contract
None. Props stay `variant?: ButtonVariant`, `isLoading?: boolean`, plus MUI `ButtonProps` without `variant` / `color`.

## Steps
1. `web/src/components/atoms/Button.tsx`: destructure `startIcon` from the props. Pass `startIcon={isLoading ? <CircularProgress size={16} color="inherit" /> : startIcon}` **after** `{...props}`, so a caller's icon cannot hide the spinner. Render `{children}` always and delete the `'Loading...'` literal. Keep `disabled={disabled || isLoading}` and the `FC<ButtonProps>` typing. Test: `web/src/components/atoms/Button.test.tsx` (new), all with `render` and `screen`:
   - `should keep its label when loading`: `getByRole('button', { name: 'Save issue' })` exists and is disabled. `queryByText('Loading...')` is null.
   - `should show a spinner as the start icon when loading`: `within(button).getByRole('progressbar')` exists.
   - `should show the spinner instead of the caller's start icon when loading`: pass `startIcon={<SaveIcon data-testid="save-icon" />}` with `isLoading`. `queryByTestId('save-icon')` is null and the progressbar exists.
   - `should show the caller's start icon and no spinner when not loading`: same icon, `isLoading` false. The icon exists and `queryByRole('progressbar')` is null.
2. `web/src/components/atoms/Button.stories.tsx`: keep `Loading`. Add `LoadingWithIcon: { args: { variant: 'primary', isLoading: true, startIcon: <SaveIcon /> } }` after `Loading`. Test: `cd web && pnpm test:run` passes, and the story renders in `pnpm storybook`.
3. Callers need no code change. These pass `isLoading` to the atom and now show their own label while loading: `LoginForm.tsx` (`auth.loggingIn`), `RegisterForm.tsx`, `StateChangeModal.tsx`, `CompleteProfilePage.tsx`, `ChangePasswordForm.tsx`. Run their existing tests. If one asserted `Loading...` on the atom, change it to assert the caller's label. Test: `cd web && pnpm test:run` passes.
4. Visual baselines under `web/e2e/visual/__screenshots__/stories.spec/`. Push, and let CI's `visual-web` job fail. Then take that run's renders with `python3 scripts/visual-baselines-from-ci.py --run <id> --apply`. Expect new `atoms-button--loading-with-icon--{light,dark}.png`. Expect changed `atoms-button--loading--*`, `molecules-loginform--loading--*` and `molecules-registerform--loading--*`. Re-record every `atoms-button--*` baseline that CI renders differently, and commit every PNG the script wrote. Test: `visual-web` passes on the next push. `Baseline guard` then holds the PR for the `design-approved` label, which the design reviewer handles.

## Do not
- Do not swap `'Loading...'` for `t('common.loading')`. The atom shows the caller's label; it takes no i18n dependency.
- Do not change `ConfirmDialog.tsx` or the dialogs that render `t('common.loading', 'Loading...')` on a raw MUI `Button`. They are translated and out of scope.
- Do not change `PodIdentitySection` or `PodLogoUpload` to use `isLoading`. They already draw the artboard with `disabled` plus `startIcon`.
- Do not add an `endIcon` spinner, `aria-busy`, or a new prop such as `loadingLabel`.
- Do not run `pnpm test:visual:update` or commit locally rendered PNGs. A local render uses other fonts.
- Do not touch `design/canvases/`, `.claude/`, mobile or backend.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
The visual check runs in CI (`visual-web`). Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A loading button keeps its label and shows a spinner
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/atoms-button--loading
  steps:
    - Open the Button Loading story.
    - Look at the button.
  expect: The greyed-out button reads "Save issue" with a small spinning circle on its left, and no "Loading..." text.
  covers: [AC1, AC2, AC3, AC4]
- id: E2
  title: The spinner takes the place of the button's own icon
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/atoms-button--loading-with-icon
  steps:
    - Open the Button Loading With Icon story.
    - Look at the left side of the button.
  expect: A spinning circle sits where the save icon would be, and the label still reads "Save issue".
  covers: [AC2, AC4]
- id: E3
  title: The login form shows its own words while signing in
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-loginform--loading
  steps:
    - Open the Login Form Loading story.
    - Read the text on the sign-in button.
  expect: The button reads "Signing in..." next to a spinner, not "Loading...".
  covers: [AC1, AC3]
- id: E4
  title: The registration form keeps its button label while sending
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-registerform--loading
  steps:
    - Open the Register Form Loading story.
    - Scroll to the button at the bottom.
  expect: The button reads "Submit Registration" next to a spinner, not "Loading...".
  covers: [AC1, AC3]
```
