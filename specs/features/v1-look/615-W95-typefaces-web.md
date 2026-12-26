---
issue: 615
story: W95
title: "The portal and its picture tests use the two typefaces of the look"
platform: web
status: pending
depends_on: [558]
touches: [web/package.json, web/pnpm-lock.yaml, web/src/theme, web/src/components, web/e2e/visual, web/playwright.visual.config.ts, design/tokens, mobile/lib/shared/theme/generated, specs/Web_Theming_Guide.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4, AC5, AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W95 · The portal and its picture tests use the two typefaces of the look (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

Today the theme names Source Sans 3 and loads it nowhere, so people and the visual gate see a plain sans (#92). This story brings the real typefaces. It closes #92: write `Closes #92` in the PR. It is the first of the look: all pictures change here once, before any part changes.

## Outcome
The portal, Storybook and the visual gate show the same letters on every machine.

## Acceptance criteria
- [ ] AC1 Every text in the portal shows in Atkinson Hyperlegible Next, and every title in Overpass 800. Both come from the portal's own server, and no request goes to another host for a font.
- [ ] AC2 Page titles are 32, card titles 20, text 16, and the second line 14. No theme variant is smaller than 14.
- [ ] AC3 The visual gate draws Storybook in these typefaces. A test fails when a typeface does not load, or when the theme names another one.
- [ ] AC4 The pull request shows that test red with a wrong font name planted, and green without it.
- [ ] AC5 The tokens hold the sizes and the one colour that the look needs on both platforms, and the generated files of web and mobile match them.
- [ ] AC6 The visual gate ends within its 15 minutes, also when every picture changes, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. The type table in `design/direction.md` settles everything this story draws. Only letters and their sizes change here. Colours, cards and buttons come later.

The design reviewer looks first at `design-typography`, then the page of Pod Settings and the reports page, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `design/tokens/size.tokens.json`: group `target` with `min` 48, `step` 60, `row` 56, `report` 124; `layout.railWidth` 104. `design/tokens/color.tokens.json`: under `semantic`, a group `issueStateDark` with `in_progress` `#D07BE0`, because the token `#9C27B0` reaches only 2.7 to 1 on a dark card. Run `pnpm --dir design install` and `pnpm --dir design build`. Stage both generated files, also the one under `mobile/`: the check compares with what is staged.
2. `web/package.json`: `pnpm add @fontsource-variable/overpass@6 @fontsource-variable/atkinson-hyperlegible-next@6`. Both are under the SIL Open Font License.
3. `web/src/theme/fonts.ts` (new): imports `wght.css` of both packages. `web/src/theme/ThemeContext.tsx` imports it, so that the portal and Storybook both load it. Names in the CSS: `Overpass Variable` and `Atkinson Hyperlegible Next Variable`.
4. `web/src/theme/types.ts` and `defaultTheme.ts`: `fonts.heading` beside `fonts.primary`. `VITE_POD_FONT_FAMILY` keeps setting `primary`.
5. `web/src/theme/createPodTheme.ts`, `typography`: `h1` to `h5` 32 and `h6` 20, in the heading font, weight 800, line height 1.1; `subtitle1` 16/700; `body1` 16/400; `button` 16/600; `body2`, `subtitle2`, `caption` and `overline` 14, `overline` in sentence case; text line height 1.4; letter spacing 0. Add a variant `figure`: 60, heading font, 800, line height 0.95, with its types in `types.ts`. Test: `createPodTheme.test.ts`: each size, and nothing under 14.
6. Raise every `fontSize` under 14 (`0.7rem`, `0.75rem`, 12, 13) in `web/src/components/` and `web/src/features` to 14: `HeatIndicator`, `DataTableCard`, `NotificationDropdown`, `Sidebar`, `LocationMapPreview`.
7. `web/src/theme/typography.stories.tsx` (new), title `Design/Typography`: one line per variant.
8. `web/playwright.visual.config.ts`: 4 workers in CI. One worker takes 6 minutes for a green run. When every picture differs, each is tried twice, and the job would pass its 15 minutes.
9. `web/e2e/visual/typefaces.spec.ts` (new), on that story: both families have a face with status `loaded` in `document.fonts`; the first name in the computed `font-family` of a title and of a text is the right one; a text is equally wide with the fallback `serif` and with `monospace`, which is only true when the typeface itself is used; no request leaves `localhost`. Do not trust `document.fonts.check()`: Chromium says true for a font that does not exist.
10. Plant the fault: write `Overpas Variable` in `defaultTheme.ts`, run `pnpm build-storybook` and `pnpm exec playwright test -c playwright.visual.config.ts typefaces`, keep the red lines for the summary, and take the fault out.
11. Take all pictures from CI, as `web/CLAUDE.md` says. Then run `pnpm test:visual` on your machine. When it is green, a local render equals CI: change the sentence about it in `web/CLAUDE.md`, and later stories save a round.
12. `specs/Web_Theming_Guide.md`, section 3: the new typefaces.

## Do not
- Do not load a font from Google or any other host.
- Do not change a colour, a space, a button or a card. The next stories do that.
- Do not touch `Input.tsx`. W38 (#475) writes it anew.
- Do not edit a generated file by hand.
- Do not raise the allowed difference of the gate.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
pnpm test:visual
cd .. && python3 scripts/validate-domain-language.py
pnpm --dir design check
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The portal shows the new letters
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin and open Issues.
    - Compare the letters of the title and of a row with the picture of Signpost.
  expect: The title is in heavy road sign letters, and the rows are in rounder, open letters.
  covers: [AC1, AC2]
- id: E2
  title: The typography page shows every size
  as: none
  services: [storybook]
  url: http://localhost:6006/?path=/story/design-typography--scale
  steps:
    - Open the page.
    - Read the lines from top to bottom.
  expect: Titles are heavy and large, and no line is hard to read because it is small.
  covers: [AC1, AC2]
```
