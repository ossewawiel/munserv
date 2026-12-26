---
issue: 618
story: W98
title: "Pages lie on the street map, and content on solid cards"
platform: web
status: pending
depends_on: [617]
touches: [web/src/components, web/src/theme, web/e2e/visual, design/registry/web.md, web/src/locales, web/package.json, web/pnpm-lock.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC4, AC5]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W98 · Pages lie on the street map, and content on solid cards (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The first part of the kit. It changes the ground and the cards everywhere at once, through the theme and the shared parts, so that no page mixes two kinds. Some pages keep a thin line around a box until their own story: that is fine.

## Outcome
Every page has the ground and the cards of the look.

## Acceptance criteria
- [ ] AC1 The map lies behind every page, in light and in dark, under a veil of `tertiaryLight` at 72% in light and `background` at 85% in dark.
- [ ] AC2 A card has the colour, the radius of 12, the padding of 24 and the faint shadow of the direction, and no border. No text sits on the map.
- [ ] AC3 The frame around login, register and the first steps is one card on the map, with the title at 32 in the text colour. Its line under the logo is translated into English, Afrikaans and isiZulu.
- [ ] AC4 The gate checks the contrast of text on the parts that have the new look. It turns red with a planted light grey text.
- [ ] AC5 `design/registry/web.md` says when to use a card, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. "Ground and cards" in `design/direction.md` gives every value, and all four reference screens show them.

The design reviewer looks first at `pages-routes`, `atoms-maincard`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/theme/mapBackground.ts`: the share of the veil becomes a second parameter in place of the fixed 85%. Test: `mapBackground.test.ts`, 72 and 85.
2. `web/src/components/templates/DashboardLayout.tsx`: the map also in dark, with `background` at 85%. `web/src/components/templates/AuthLayout.tsx`: the same two values; a `MainCard` in place of the `Paper`; the title as `h1` in `text.primary`; `t('auth.portalName')` in place of "Municipal Service Admin Portal", in `web/src/locales/{en,af,zu}/translation.json`. Tests: `DashboardLayout.test.tsx`, `AuthLayout.test.tsx`.
3. `web/src/theme/createPodTheme.ts`: `background.paper` is `surfaceContainerLowest` in light and `surfaceContainerLow` in dark. `MuiCard`: no border, radius 12, shadow `0 1px 3px` of black at 13%, also in dark. `MuiCardContent` and `MuiCardHeader`: padding 24. `MuiPaper` without a gradient. Add `outline`, `secondaryContainer`, `onSecondaryContainer`, `tertiaryContainer` and `surfaceContainerLow` to the palette, with their types in `types.ts`: the next stories need them. Test: `createPodTheme.test.ts`.
4. `web/src/components/atoms/MainCard.tsx`: take out its own border, colour and padding, and the shadow on hover. The title is `h6`. Look for `cardHoverShadow` afterwards, and delete it when nobody uses it.
5. Move the text that sits on the map onto a card. Look at the pictures of `Pages/Routes` for it, such as the "coming soon" page in `App.tsx` or `web/src/features/placeholder/`.
6. `web/package.json`: dev dependency `@axe-core/playwright` 4. `web/e2e/visual/kit.spec.ts` (new): a list `KIT_STORIES` of prefixes of story ids, and for each story in light and dark the axe rule `color-contrast`. Start with `atoms-maincard`, `design-typography` and `pages-routes--login`. Each later kit story adds its own. Plant a light grey text once, and keep the red lines for the summary.
7. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Do not change the map picture, a theme colour or the logo. They are fixed.
- Do not touch a button, a field, the menu or a table. Their stories follow.
- Do not put a card in a card.
- Do not edit the boxes inside `web/src/features`. Each page has its own story.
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
  title: The login page is one card on the map
  as: none
  services: [web]
  url: http://localhost:3000/login
  steps:
    - Open the page.
    - Switch the device to dark, and look again.
  expect: One solid card lies on the street map in both themes, and the map is easy to see around it.
  covers: [AC1, AC2, AC3]
- id: E2
  title: The map lies behind the work, in dark too
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin and open Issues.
    - Switch to dark in the menu of your profile.
  expect: In dark the streets show faintly behind the page, and every text sits on a solid card.
  covers: [AC1, AC2]
```
