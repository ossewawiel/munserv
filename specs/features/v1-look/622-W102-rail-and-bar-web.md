---
issue: 622
story: W102
title: "A green rail and a quiet bar lead through the portal"
platform: web
status: pending
depends_on: [621]
touches: [web/src/components, web/src/theme, web/e2e/visual, design/registry/web.md, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [WebRail, WebRailDark, WebRailPodChief, WebRailPodChiefDark, WebRailWards, WebRailWardsDark, WebRailSectors, WebRailSectorsDark, WebRailReports, WebRailReportsDark, WebBarPerson, WebBarPersonDark, WebBarLanguage, WebBarLanguageDark, WebBarMessages, WebBarMessagesDark, WebBarMessagesEmpty, WebBarMessagesEmptyDark, WebBarSupport, WebBarSupportDark, WebBarSupportEnding, WebBarSupportEndingDark, WebTablet, WebTabletDark, WebTabletMenu, WebTabletMenuDark, WebNarrow, WebNarrowDark, WebNarrowMenu, WebNarrowMenuDark, WebNarrowMenuList, WebNarrowMenuListDark, WebNarrowPerson, WebNarrowPersonDark, WebNarrowMessages, WebNarrowMessagesDark, WebNarrowSupport, WebNarrowSupportDark]
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W102 · A green rail and a quiet bar lead through the portal (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md`, with `domain/admin-role.md` first. This handoff is complete on its own.

The fifth part of the kit. The menu has up to eight entries with lists below three of them, and is 260 wide. Today only a pod chief may read the name of the pod.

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
Match the artboards below in `design/canvases/v1-look/`. Each has a light one and a dark one, with `Dark` at the end of its name. Their order is in `WebCanvas.json`, on the page W102. `signpost-web-today` and `signpost-web-issue` stay the reference for the look.

This story builds the rail, the bar and the head of a page. What lies below the head belongs to W103, W104 and the page stories: a difference there is no finding.

| Artboard | Shows |
|---|---|
| `WebRail` | The longest menu of a sector: a sector chief, on Members |
| `WebRailPodChief` | The longest menu of a pod chief, at 800 high |
| `WebRailWards`, `WebRailSectors`, `WebRailReports` | The three lists: open page in it, the keyboard on a row, opened from another page |
| `WebTablet`, `WebTabletMenu` | At 820: menu closed and open |
| `WebNarrow`, `WebNarrowMenu`, `WebNarrowMenuList` | At 390: menu closed, open, and open with a list |
| `WebBarPerson`, `WebBarLanguage`, `WebNarrowPerson` | The menu of the person, and the choice of language |
| `WebBarMessages`, `WebBarMessagesEmpty`, `WebNarrowMessages` | The list of messages |
| `WebBarSupport`, `WebBarSupportEnding`, `WebNarrowSupport` | Support access running, and its last five minutes |

What the direction leaves open, and what the artboards settle:
- **Rail:** a tile is 100 wide and at least 60 high, with the icon at 24 and the word at 14/600 in one or two lines. "Administrators" just fits: a longer word in Afrikaans or isiZulu breaks with `hyphens: auto`. Words and icons on the rail take the `primaryLight` of the light theme (`#D0E0DA`) in both themes. When the window is lower than the menu, the rail scrolls.
- **Lists:** an entry with a list has a small arrow. Its list opens beside the rail, 240 wide on the card colour, and pushes the page aside. One list is open at a time, and the list of the open page stays open, as today. The tile of the open page is the white one, also when the page is inside its list. The tile of a list that you opened from another page is `primaryContainer` with words in `text.onDark`, in both themes.
- **Small screens:** below `md` the same rail and list lie over the page. They close by the page beside them, by Escape and by a choice.
- **Bar:** 72 high. What opens from it is a card with radius 12, a line of `outlineVariant` and a shadow. The mark of the unread messages is `onSecondary` on `secondary`, at 14.
- **Support access:** `primary` on `primaryLight`. In the last five minutes, and after the end, the ground is `secondaryLight` with the words in the text colour. On a phone it has a line of 48 below the bar.
- **Head:** the way back stands above the title, on one card. Each link is 48 high. On a phone the last step is only for a screen reader, because the title says it. A page without a way back, such as the Dashboard, has only its title.

The design reviewer looks first at `templates-dashboardlayout`, then one page of each role, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/components/templates/Sidebar.tsx`: the rail, from the list of entries that is there. Keep the rules for roles, and how a list below an entry opens and stays open. `MiniDrawerStyled.tsx` and the switch between 260 and 72 go. Width from `layout.railWidth`. Test: every case in `Sidebar.test.tsx` stays and passes, except for how a list looks when it opens.
2. `web/src/components/templates/DashboardLayout.tsx`: the bar; the button for the menu only below `md`; padding 24. The mark from `/assets/app-mark.png` sits in the rail. A pod chief sees the name of the pod, everybody else the logo, as today. Test: `DashboardLayout.test.tsx`.
3. `web/src/components/organisms/ProfileMenu.tsx`, `NotificationDropdown.tsx`, `SupportGrantBanner.tsx` and `web/src/components/molecules/PodHeaderLockup.tsx`: the look of the artboards. Everything in them stays. Tests stay green.
4. `web/src/components/molecules/Breadcrumbs.tsx`: the head of a page, without a box: `h1` at 32 on a card, or as the artboard shows it, and the way back at 14. Test: `Breadcrumbs.test.tsx`. `PageHeader.tsx` is used by no page: delete it with its story.
5. `design/tokens/size.tokens.json`: when nothing uses `drawerWidth` and `drawerWidthMini` any more, take them out, build the tokens, and stage the generated files.
6. `web/e2e/visual/kit.spec.ts`: add `templates-dashboardlayout` and `molecules-breadcrumbs`. Update `design/registry/web.md`.
7. Baselines: make `typefaces.spec.ts` and `kit.spec.ts` pass first, because the script refuses a report with any other failure. Then take the pictures from CI, as `web/CLAUDE.md` says, all in one commit.

## Do not
- Do not take an entry away from a role, and do not rename one.
- Do not add a search field. No story asks for one, and nothing answers it.
- Do not ask for the name of the pod as another role. The server answers with 403 (#114).
- Do not move the messages out of the reach of the keyboard.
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
    - Log in as the pod chief.
    - Open each entry of the rail, and each list below an entry.
    - Do the same again with Tab and Enter only.
  expect: Every page of the menu opens, and the open page is a white tile.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The bar holds the pod and the person
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Look at the bar.
    - Open the messages, then the menu of the person.
    - Switch to dark there.
  expect: The name of the pod stands on the left, both menus open as solid cards, and the open page is light green in dark.
  covers: [AC1, AC3]
- id: E3
  title: The rail makes room on a phone
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Make the window as narrow as a phone.
    - Open the menu with its button, and choose Members.
  expect: The page has the whole width, the menu opens over it, and it closes after the choice.
  covers: [AC5]
```
