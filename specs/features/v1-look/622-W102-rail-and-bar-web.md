---
issue: 622
story: W102
title: "A green rail and a quiet bar lead through the portal"
platform: web
status: pending
depends_on: [621]
touches: [web/src/components, web/src/lib, web/src/theme, web/e2e/visual, design/registry/web.md, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [WebRail, WebRailDark, WebRailPodChief, WebRailPodChiefDark, WebRailWards, WebRailWardsDark, WebRailSectors, WebRailSectorsDark, WebRailReports, WebRailReportsDark, WebRailReportsOver, WebRailReportsOverDark, WebBarPerson, WebBarPersonDark, WebBarLanguage, WebBarLanguageDark, WebBarMessages, WebBarMessagesDark, WebBarMessagesEmpty, WebBarMessagesEmptyDark, WebBarSupport, WebBarSupportDark, WebBarSupportEnding, WebBarSupportEndingDark, WebTablet, WebTabletDark, WebTabletMenu, WebTabletMenuDark, WebNarrow, WebNarrowDark, WebNarrowMenu, WebNarrowMenuDark, WebNarrowMenuList, WebNarrowMenuListDark, WebNarrowPerson, WebNarrowPersonDark, WebNarrowMessages, WebNarrowMessagesDark, WebNarrowSupport, WebNarrowSupportDark, WebNarrowPodName, WebNarrowPodNameDark]
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W102 · A green rail and a quiet bar lead through the portal (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md`, with `domain/admin-role.md` first. This handoff is complete on its own. The fifth part of the kit. The menu has up to eight entries with lists below three of them, and is 260 wide. Today only a pod chief may read the name of the pod.

## Outcome
A person moves through the portal by the rail.

## Acceptance criteria
- [ ] AC1 The rail on the left is 104 wide and dark green, with the mark on top, an icon above each word and Settings at the bottom. The open page is a white tile, light green in dark.
- [ ] AC2 Every role finds every entry that it has today, also the wards, the sectors and the reports below them, with the mouse, by touch and with the keyboard.
- [ ] AC3 The bar above the page holds the name of the pod where the portal knows it, the messages, the support access when it runs, and the person. What opens from it has the look of the cards.
- [ ] AC4 Each page opens with its title at 32, and with the way back to the pages above it.
- [ ] AC5 On a tablet and a phone the rail makes room for the page and opens with one button.
- [ ] AC6 `design/registry/web.md` is up to date, the gate checks these parts, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`. Each has a light one and a dark one, with `Dark` at the end of its name. Their order is in `WebCanvas.json`, on the page W102. `signpost-web-today` and `signpost-web-issue` stay the reference for the look. This story builds the rail, the bar and the head of a page. What lies below the head belongs to W103, W104 and the page stories: a difference there is no finding.

| Artboard | Shows |
|---|---|
| `WebRail`, `WebRailPodChief` | The longest menu of a sector, and of a pod chief at 800 high, with the keyboard on an entry |
| `WebRailWards`, `WebRailSectors`, `WebRailReports` | The three lists: open page in it, the keyboard on a row, opened from another page |
| `WebRailReportsOver` | At 1024: the list lies over the page, with its close button |
| `WebTablet`, `WebTabletMenu`, `WebNarrow`, `WebNarrowMenu`, `WebNarrowMenuList` | At 820 and at 390: menu closed, open, and open with a list |
| `WebBarPerson`, `WebBarLanguage`, `WebNarrowPerson` | The menu of the person, and the choice of language |
| `WebBarMessages`, `WebBarMessagesEmpty`, `WebNarrowMessages` | The list of messages, and "You have read all your messages" |
| `WebBarSupport`, `WebBarSupportEnding`, `WebNarrowSupport` | Support access running, and its last five minutes |
| `WebNarrowPodName` | At 390: a long name of a pod, cut after two lines, beside the logo of that pod |

What the direction leaves open, and what the artboards settle:
- **Rail:** a tile is 94 wide and at least 60 high, so the focus ring of 5 fits on each side of it. The icon is 24, and the word 14/600 with a letter spacing of `-0.02em`, in one or two lines. So "Administrators" fits whole. A longer word gets a soft hyphen (`\u00AD`) in its translation, with `overflow-wrap: anywhere` as the safety net. Words and icons on the rail take the `primaryLight` of the light theme (`#D0E0DA`) in both themes. When the window is lower than the menu, the rail scrolls, and its scroll bar takes no width (`scrollbar-width: none`).
- **Lists:** an entry with a list has a small arrow. Its list opens beside the rail, 240 wide on the card colour. From `lg` (1200) it pushes the page aside, and the list of the open page stays open, as today. One list is open at a time: a new list takes the place of the list of the open page, whose tile stays white, and closing the new list brings the first one back. The tile of a list that you opened from another page is `primaryContainer` with words in `text.onDark`, in both themes.
- **Below `lg`:** a list lies over the page, so the page keeps its width, and no list opens by itself. It takes 240, or the width that the rail leaves when that is less. Its head has a close button of 48. It closes by that button, by the page beside it, by Escape and by a choice, and the focus goes back to its entry. The card of a table chooses its form by its own width (W103), so a docked list can turn a table into a list.
- **Below `md`:** one button opens the rail over the page too. Escape closes the list first, then the rail.
- **Bar:** 72 high. The name of the pod takes two lines at most and is then cut, with the full name as a hint. The logo of a pod keeps its size of 32. What opens from it is a card with radius 12, a line of `outlineVariant` and a shadow, never wider than the window less 16 on each side. The mark of the unread messages is `onSecondary` on `secondary`, at 14.
- **Support access:** `primary` on `primaryLight`. In the last five minutes, and after the end, the ground is `secondaryLight` with the words in the text colour. On a phone it has a line of at least 48 below the bar.
- **Head:** the way back stands above the title, on one card. Each link is 48 high. On a phone the last step is only for a screen reader, because the title says it. A page without a way back, such as the Dashboard, has only its title.
- The design reviewer looks first at `templates-dashboardlayout`, then one page of each role, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/components/templates/Sidebar.tsx`: the rail, from the list of entries that is there. Keep the rules for roles, and how a list below an entry opens and stays open. `useMediaQuery` with `down('lg')` chooses if a list docks or lies over the page. `MiniDrawerStyled.tsx` and the switch between 260 and 72 go. Width from `layout.railWidth`. Test: every case in `Sidebar.test.tsx` stays and passes, except for how a list looks when it opens.
2. `web/src/components/templates/DashboardLayout.tsx`: the bar; the button for the menu only below `md`; padding 24. The mark from `/assets/app-mark.png` sits in the rail. A pod chief sees the name of the pod, everybody else the logo, as today. Test: `DashboardLayout.test.tsx`.
3. `web/src/components/organisms/ProfileMenu.tsx`, `NotificationDropdown.tsx`, `SupportGrantBanner.tsx` and `web/src/components/molecules/PodHeaderLockup.tsx`: the look of the artboards. Everything in them stays. `PodHeaderLockup` cuts a long name after two lines. Tests stay green.
4. `web/src/lib/i18n.ts`: set `lang` on `document.documentElement` to the language in use, at the start and at each change. Today it is always `en`. Test: `web/src/lib/i18n.test.ts`.
5. `web/src/components/molecules/Breadcrumbs.tsx`: the head of a page, without a box: `h1` at 32 on a card, or as the artboard shows it, and the way back at 14. Test: `Breadcrumbs.test.tsx`. `PageHeader.tsx` is used by no page: delete it with its story.
6. `design/tokens/size.tokens.json`: when nothing uses `drawerWidth` and `drawerWidthMini` any more, take them out, build the tokens, and stage the generated files.
7. `web/e2e/visual/kit.spec.ts`: add `templates-dashboardlayout` and `molecules-breadcrumbs`. Update `design/registry/web.md`.
8. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Do not take an entry away from a role, and do not rename one. Do not add a search field: nothing answers it.
- Do not ask for the name of the pod as another role. The server answers with 403 (#114). Do not move the messages out of the reach of the keyboard.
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
  title: The pod chief finds every page
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod chief. Open each entry of the rail, and each list below an entry.
    - Do the same again with Tab and Enter only.
  expect: Every page of the menu opens, and the open page is a white tile.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The bar holds the pod and the person
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Look at the bar. Open the messages, then the menu of the person.
    - Switch to dark there.
  expect: The name of the pod stands on the left, both menus open as solid cards, and the open page is light green in dark.
  covers: [AC1, AC3]
- id: E3
  title: The rail makes room on a phone
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Make the window as narrow as a phone. Open the menu with its button, and choose Members.
  expect: The page has the whole width, the menu opens over it, and it closes after the choice.
  covers: [AC5]
```
