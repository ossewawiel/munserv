---
issue: 624
story: W104
title: "Dialogs ask one question, and a page always says how it stands"
platform: web
status: pending
depends_on: [623]
touches: [web/src/components, web/src/theme, web/e2e/visual, design/registry/web.md, web/src/locales]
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

# W104 · Dialogs ask one question, and a page always says how it stands (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The last part of the kit. After it no shared part has the old look, and the stories of the pages can start. They can run side by side.

## Outcome
Dialogs, messages, and empty, loading and failed parts look the same everywhere.

## Acceptance criteria
- [ ] AC1 A dialog is one card with one question or task as its title, no coloured head, and the main button last. On a phone it has the whole width.
- [ ] AC2 A deletion says what is lost, and its button names it with a verb.
- [ ] AC3 An empty part has an icon on its square, one sentence and the one action that helps. A part that loads has grey rows in its own shape. A part that fails says what went wrong, with a button to try again.
- [ ] AC4 The message after an action lies on a solid ground, is read out by a screen reader and has an icon and words.
- [ ] AC5 Motion takes 150 to 200 milliseconds, and there is none when the device asks for less.
- [ ] AC6 `design/registry/web.md` is up to date, the gate checks these parts, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-look/`. "Dialog", "Empty", "Loading" and "Motion" in `design/direction.md` give the rules. No reference screen shows them. Needed, in light and dark: a dialog that asks, one that deletes, one with a long form, and each on a phone; an empty card, a loading card and a failed card; the message after an action, for success and for an error.

The design reviewer looks first at `molecules-confirmdialog`, `atoms-modal`, the three states, `organisms-feedbacksnackbar`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/theme/createPodTheme.ts`: `MuiDialog` radius 12 on the card colour; `MuiDialogTitle` as `h6` in `text.primary`, `MuiDialogActions` with the main button last and padding 24. So the dialogs that pages build themselves follow. Transitions: 150 to 200, and 0 with `prefers-reduced-motion`.
2. `web/src/components/molecules/ConfirmDialog.tsx`: no coloured head; its buttons are the atom `Button`; busy keeps the words. The prop `variant` stays for the icon of a warning. `web/src/components/atoms/Modal.tsx`: the same shape; the name of its close button comes from `t('common.close')`. Tests: `ConfirmDialog.test.tsx`.
3. `web/src/components/molecules/EmptyState.tsx`, `ErrorState.tsx`, `LoadingSkeleton.tsx`: as the artboards. The icon stands on a square of 44. Loading stands still with less motion.
4. `web/src/components/organisms/FeedbackSnackbar.tsx`: a solid ground with icon and words, at the same place, for the same time. `SessionExpiredHandler.tsx`, or what W38 (#475) made of it, looks the same. Test: `FeedbackSnackbar.test.tsx`.
5. `web/src/components/molecules/LocationPickerDialog.tsx`: the dialog around the map.
6. Look through `web/src/features` for dialogs with their own `DialogTitle` colour, and take that colour out. Nothing else changes there.
7. `web/e2e/visual/kit.spec.ts`: add `molecules-confirmdialog`, `atoms-modal`, `molecules-emptystate`, `molecules-errorstate`, `molecules-loadingskeleton`, `organisms-feedbacksnackbar`. Update `design/registry/web.md`, also the part "Feedback".
8. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Do not close a dialog sooner or later than today.
- Do not change what a dialog asks for. The page stories look at the words.
- Do not add a spinner for a whole page.
- Do not move the message to another corner.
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
  title: A deletion says what is lost
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/admin-management
  steps:
    - Log in as the sector chief.
    - Press the delete button of an administrator.
    - Cancel.
  expect: One card asks, in a dark title on a plain ground, says what is lost, and the last button names the deletion.
  covers: [AC1, AC2]
- id: E2
  title: Waiting, nothing and failure each have a face
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/molecules-emptystate--default
  steps:
    - Look at the stories of EmptyState, LoadingSkeleton and ErrorState.
  expect: Each has its own clear picture, with words, and an action where one helps.
  covers: [AC3]
- id: E3
  title: The message after a save
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - Log in as the pod chief.
    - Change the name of the pod and save.
    - Change it back and save.
  expect: A solid message with an icon says that it is saved, and goes away by itself.
  covers: [AC4, AC5]
```
