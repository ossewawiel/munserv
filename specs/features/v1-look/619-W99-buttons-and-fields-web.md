---
issue: 619
story: W99
title: "Buttons and fields are large, clear and easy to hit"
platform: web
status: pending
depends_on: [618]
touches: [web/src/components, web/src/theme, web/e2e/visual, design/registry/web.md, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W99 · Buttons and fields are large, clear and easy to hit (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The second part of the kit. It works through the theme, so that the buttons and fields that pages take straight from MUI follow too. It closes #90 and #91: write `Closes #90, closes #91` in the PR.

## Outcome
Everything a person presses or fills in has the new look, on every page.

## Acceptance criteria
- [ ] AC1 The main button is `secondaryContainer` with `onSecondaryContainer` text. Every other button is `primaryLight` with `primary` text. This also holds for a plain MUI button in a page.
- [ ] AC2 Every button, icon button, field, choice, checkbox and switch is at least 48 high, with radius 8, and a field has a border of `outline`.
- [ ] AC3 A control that has the focus of the keyboard shows a ring of 3 in `secondaryContainer`, 2 away from it.
- [ ] AC4 A button that is busy keeps its own words and shows a small spinner before them, in every language.
- [ ] AC5 An error message has red ink on a light red ground, in light and in dark, and a contrast of 4.5 to 1 or more.
- [ ] AC6 The gate checks contrast, ring and size of these parts, `design/registry/web.md` is up to date, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. "Buttons and targets" and "Focus" in `design/direction.md` give every value, and both web reference screens show the two kinds of button.

The design reviewer looks first at `atoms-*`, `molecules-loginform`, `molecules-registerform`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/theme/createPodTheme.ts`, `MuiButton`: height at least `target.min`, radius 8, weight 600. `contained` with `primary`, `secondary` or `error`: `secondaryContainer` with `onSecondaryContainer`. `outlined` and `text`: `primaryLight` with `primary`, no border. Hover is one step darker. A button that is off, of either kind, is `text.secondary` on `action.selected`, which are `onSurfaceVariant` and `surfaceContainerHighest`. That is 7.2 to 1 in light and 6.1 in dark. Test: `createPodTheme.test.ts`, both colours in both themes. `MuiIconButton`, `MuiCheckbox`, `MuiRadio`, `MuiSwitch`, `MuiToggleButton`, `MuiMenuItem`: 48 high.
2. Same file, `MuiOutlinedInput` and `MuiSelect`: at least 48 high, border `outline`, 2 in `primary` with focus. Keep the rules for autofill, with the card colour of W98 (#618).
3. Same file, `MuiCssBaseline`: one rule for `:focus-visible`, outline 3 `secondaryContainer`, offset 2. Take out rings that parts draw themselves, and `MuiButtonBase` gets no ripple for focus.
4. Same file, palette: `error.light` is no longer `errorContainer` (#90). `MuiAlert` standard: `errorContainer` with `onErrorContainer`; warning, info and success with a light ground, `text.primary` and an icon in the meaning's colour. Test: `createPodTheme.test.ts`.
5. `web/src/components/atoms/Button.tsx`: `isLoading` keeps `children`, with the spinner as `startIcon` and `aria-busy` (#91). `danger` looks like the main button: the direction has two kinds, and the words say what is lost. Test: `Button.test.tsx` (new).
6. `web/src/components/atoms/ActionButton.tsx`, `ActionIconButton.tsx`, `ThemeToggle.tsx`, `Select.tsx`: from the theme, without own colours; an icon button is 48 by 48.
7. `web/e2e/visual/kit.spec.ts`: two more checks for each story in the list. Size: the box of every visible `button`, `a[href]`, `input` and `[role=button]`, or the label around it, is at least 48 high. A link inside a sentence is free. Ring: press Tab through the story, and read outline, offset and colour of the focused element. Add `atoms-button`, `atoms-actionbutton`, `atoms-actioniconbutton`, `atoms-input`, `atoms-select`, `atoms-themetoggle` and `molecules-loginform`.
8. `design/registry/web.md`: the rows of these parts, and the sentence about `Reset`, which is no longer outlined.
9. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Do not touch `Input.tsx`. W38 (#475) writes it anew, and the theme reaches it.
- Do not rename a button or change its words.
- Do not write a colour into a page to make a button right.
- Do not make two main buttons where a page has one. A page with two gets fixed by its own story.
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
  title: The buttons have two looks
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/atoms-button--primary
  steps:
    - Open the page.
    - Click through all stories of Button in the list on the left.
    - Press Tab until a button has the ring.
  expect: The main button is brick red, the others light green, all are large, and a clear ring shows the focus.
  covers: [AC1, AC2, AC3, AC4]
- id: E2
  title: A wrong password is easy to read
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/login
  steps:
    - Type any address and a wrong password.
    - Click Sign In, and watch the button.
  expect: The button keeps its words while it works, and then a red message shows on a light red ground.
  covers: [AC2, AC4, AC5]
```
