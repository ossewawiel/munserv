---
issue: 805
story: FIX805
title: "The text on the coloured dashboard cards can be read"
platform: web
status: completed
depends_on: []
touches: [web/src/components/molecules, web/e2e/visual/__screenshots__]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_at: "2027-01-02"
files_changed:
  - web/src/components/molecules/StatCard.tsx
  - web/src/components/molecules/StatCard.test.tsx
  - web/src/components/molecules/StatCard.stories.tsx
  - web/e2e/visual/__screenshots__/stories.spec/molecules-statcard--colored-with-dark-text--light.png
  - web/e2e/visual/__screenshots__/stories.spec/molecules-statcard--colored-with-dark-text--dark.png
  - web/e2e/visual/__screenshots__/stories.spec/molecules-statcard--colored--light.png
  - web/e2e/visual/__screenshots__/stories.spec/molecules-statcard--colored--dark.png
tests_added:
  - web/src/components/molecules/StatCard.test.tsx
---

# FIX805 · The text on the coloured dashboard cards can be read (Web)

Read `domain/README.md` for every term used below. This handoff is complete on its own. `ui` is false: no part is new, and the card gets the colours that its code already names.

## Outcome
An administrator can read the title and the figure of every card on top of the dashboard.

## Acceptance criteria
- [ ] AC1 On a coloured card the figure, the title and the subtitle have one colour in both themes: white on `primary`, `secondary`, `error` and `info`, and the dark `#1A1C1B` on `success` and `warning`. Each pair has a contrast of 4.5 or more, except white on `info` in the dark theme (4.2), which no page uses. (The owner chose this on 2027-01-02: white at 70 % was hard to read on the orange and the bright green card.)
- [ ] AC2 A card without a coloured ground looks as it does today: the figure, the title and the subtitle in `text.primary`. (Corrected 2027-01-02: this line named `text.secondary`, which the card asks for but never showed.)
- [ ] AC3 A test reads the colours of both kinds of card, and the stored pictures show one coloured card with white text and one with dark text.

## Contract
None.

## Steps
Cause: `StatCard` gives `Typography` the values `common.white` and `rgba(255, 255, 255, 0.7)` in the prop `color`. On the running portal they have no effect, and the text inherits `rgb(26, 28, 27)`. The same kind of value inside `sx` does work, as the other uses of `common.white` in `web/src` show.
1. `web/src/components/molecules/StatCard.test.tsx` (new): render a coloured card and a plain one, each with a title, a value and a subtitle, inside the app's theme. Read the colour of each text with `getComputedStyle`. See the coloured case fail first.
2. `web/src/components/molecules/StatCard.tsx`: move `color` of the three `Typography` elements (title, value, subtitle) into their `sx`, with the colour of AC1 for the variant. The trend takes the same colour. Add the story `ColoredWithDarkText` for the picture test.
3. Push. The picture test fails on `molecules-statcard--colored--light.png` and `--dark.png`, because they hold the dark text. Copy the new ones from that run with `python3 scripts/visual-baselines-from-ci.py --run <run-id> --apply`. Never make them on this machine. When any other picture changes, AC2 is broken: stop and say which.

## Do not
- Do not change a ground colour, a size or the theme. The look Signpost replaces this card later (#618 and after).
- Do not edit the dialogs that use `common.white`. They pass it in `sx`, where it works.
- Do not add a label to the PR. `Baseline guard` holds it until the owner has seen the pictures.

## Done when
```bash
cd web && pnpm lint && pnpm typecheck && pnpm test --run
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The coloured cards can be read
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod chief.
    - Look at the four cards on top of the dashboard.
    - Switch to the dark theme and look again.
  expect: The text is white on the dark green and the brown-red card, dark on the orange and the bright green card, and easy to read in both themes.
  covers: [AC1]
- id: E2
  title: The plain cards are the same
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod chief.
    - Look at the second row of cards on the dashboard, the ones without a coloured ground.
    - Switch to the dark theme and look again.
  expect: These cards have dark text on a light card, and light text on a dark card in the dark theme.
  covers: [AC2]
```
