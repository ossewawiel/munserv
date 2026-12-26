# The Signpost look on web and phone (v1-look)

Plan steps: S61 (the image checks see), S64 (the kit), S65 (every page moves over). GitHub: [v1-look](https://github.com/ossewawiel/munserv/milestone/14). The rule for the look is `design/direction.md`, picked by the project owner on 26 December 2026.

## Goal
The portal and the app look like one product that a person can read in sunlight and with older eyes. Nothing that a person can do today goes away, and no page is ever half old and half new.

## Actors
- **Member, ground admin**: use the app outside, with one thumb.
- **Administrators of a sector, a ward and the pod**: use the portal, also on a tablet.
- **Design reviewer**: compares pictures with the direction, and must be able to trust them.

## What the code does today (read on `dbe93e9`, 2026-12-26)
| What | Where | Settled by |
|---|---|---|
| The portal names Source Sans 3 and loads it nowhere, so people and the visual gate see a plain sans (#92) | `web/src/theme/defaultTheme.ts` | W95 (#615) |
| The app downloads its font from Google, and the goldens draw boxes for letters | `mobile/lib/shared/theme/typography.dart`, `golden_test_helper.dart` | M28 (#480) |
| Of 24 routes only Pod Settings and the reports have a picture. The app has no picture of a page | `web/e2e/visual`, `mobile/test/goldens` | W96 (#616), W97 (#617), M54 (#637), M55 (#638) |
| The app's dark colours differ from the tokens in 13 roles (#69) | `mobile/lib/shared/theme/colors.dart` | M56 (#639) |
| Borders, sizes of 12 and colours stand in single pages | 27 files under `web/src/features`, most pages of the app | the page stories |
| No shared part has the new look | `web/src/components`, `mobile/lib/shared` | the kit stories |

## Decisions
| Question | Choice | Why |
|---|---|---|
| Move page by page, or part by part | Part by part: a kit story changes one kind of part everywhere at once, through the theme and the shared component. The pages come last | A page never holds an old and a new button side by side, and no switch between two looks is needed |
| New components beside the old ones | No. The names and props stay, and the inside changes | Pages do not have to change with the kit, and nothing is left to delete |
| Where the pictures of pages come from | One Storybook story per route, drawn through `App.tsx`; one golden per page of the app. A test names a page without one | The guards, the layout and lazy loading are in the picture |
| Icons | The icons of MUI and of Material in Flutter, which are there. The same icon for the same state and type on both platforms | The reference uses the same drawings. An icon font would be one more download |
| Icons of `rejected` and `closed` | Block, and Lock | The reference shows neither. They stay apart from the check of `fixed` |
| `in_progress` in dark | `#D07BE0`, from the reference, as a token of its own | The token `#9C27B0` reaches 2.7 to 1 on a dark card, under the 3 to 1 that an icon needs |
| A button that deletes | The look of the main button. The words say what is lost | The direction knows two kinds of button |
| Heat | A bar in one colour with its number | The reference shows it so, and no text stands in a state colour |
| Phone tabs | Today's four: Home, Issues, Messages, Profile | The reference shows others. Changing them would take Profile out of reach, and no story asks for it |
| Sizes of letters | In the theme of each platform, not in the tokens | They differ between web and phone |

## How old and new live together
- **After S61:** the old look in the new letters, everywhere.
- **During the kit:** each merge changes one kind of part on all pages: first ground and cards, then buttons and fields, then marks, then figures, then the menu, then tables, then dialogs. Each state in between is a whole product.
- **After the kit:** a page whose own story has not run may still show a thin line around a box, and an old order of its parts. It has the new ground, cards, buttons, marks and dialogs.
- Web and phone move apart from each other. The icons of a state can differ between them for some days.

## The pictures
Each kit story changes hundreds of pictures. These rules keep two stories from fighting over one picture:
1. **One kit story at a time on each platform.** `depends_on` makes S61 and the kit one chain on the web and one on the phone. A web story and a phone story share no picture and can run side by side.
2. **A page story changes no shared file**, so only the pictures of its own page move. That is a criterion of each.
3. **Web pictures come from CI**, with `scripts/visual-baselines-from-ci.py`. W95 (#615) checks whether a local render is equal once the typefaces ship with the portal. If so, each later story saves one round.
4. **`Baseline guard`** holds each of these PRs. All stories are `ui: true`, so the factory sets `design-approved` after the `APPROVE` of the design reviewer. Each handoff names the pictures to look at first.
5. When two branches still changed the same picture, the second one takes master in and renders anew. Nobody merges a picture by hand.

## Side by side
| When | Web | Phone |
|---|---|---|
| Chain | W95, W96, W97, W98, W99, W100, W101, W102, W103, W104, one after another | M28, M54, M55, M56, M57, M58, M59, one after another. M56 also waits for W95 (#615) |
| After the chain | W105 to W116, all side by side, except W107 with W108, which share a folder | M60 to M67, all side by side. M63 also waits for M10 (#400) |

## Pages that another story of v1 builds or extends
| Page | Look by | Then | Order |
|---|---|---|---|
| First page `/` | the kit only | W72 (#539), W73 (#540) build it anew | W72 waits for W104 (#624) |
| Dashboards of a ward and a sector | the kit only | W74 (#541) | after W73 |
| Reports | the kit only | W87 to W90 (#560 to #563) | W87 waits for W104 (#624) |
| Wards and sectors, boundaries, banners of the set-up | the kit only | W47 to W50 (#436 to #439), W72 | W47 waits for W104 (#624), W49 for W116 (#636) |
| Login, register | W105 (#625) | W34 (#401), W53 (#458), W62 (#506) add to them | they wait for W105 |
| One issue | W108 (#628) | W35 (#402), W75 (#542), W93 (#589), W94 (#590), W117 (#676) add to it | they wait for W108 |
| Members | W110 (#630) | W54 (#460), W63 (#507) add actions | they wait for W110 |
| Page of the first pod chief; administrators of a sector and of the pod | W106 (#626), W112 (#632), W113 (#633) | W61 (#505) takes the password off | it waits for all three |
| Pod Settings | W116 (#636) | W49 (#438), W92 (#588) add cards | they wait for W116 |
| My Reports, report form | M61 (#644), M63 (#646) | M25 (#418), M26 (#419), M52 (#592) add to them | M25 waits for both |
| Profile | M66 (#649) | M39 (#463), M40 (#464), M49 (#512) add rows | they wait for M66 |
| Logins of the app | M64 (#647) | M50 (#513) adds a link and a page | it waits for M64 |
| Check on site | M67 (#650) | M53 (#593) adds photos | it waits for M67 |

`depends_on` of these handoffs says the same.
The folder `verification` of the portal has two components and no page, so it has no story here. W117 (#676, `specs/features/v1-checks/`) writes them anew and puts them on the page of one issue.

## Canvas or none
The stories below have `design_approved: true` from the start, because the direction and its reference screens settle what they draw. That is the owner's pick, not a new approval. The design reviewer still judges the pictures of each PR against `design/direction.md`. All other stories wait for a canvas in `design/canvases/v1-look/`.

| No canvas | Why |
|---|---|
| W95, W96, W97, M28, M54, M55 | They draw nothing new: letters by the type table, and pictures of pages as they are |
| W98, W99, W100, M56, M57, M58 | "Ground and cards", "Buttons and targets", "Showing issues" and "Where the screens are silent" give each value |
| W101, W108, M60 | They are parts of the reference screens, or a whole one |
| W105, W106, W109, W111, W112, W113, W115, W116, M64, M66 | Only parts of the kit, in the order of today |

| Waits for a canvas | What the direction leaves open |
|---|---|
| W102 | Lists below an entry of the rail, small screens, menus of the bar. Drawn and approved |
| W103 | Filters, tabs, pages and a table on a phone. Drawn and approved |
| W104 | Long forms in a dialog, messages after an action, loading. Drawn and approved |
| W107, M61 | Filters, a map with pins |
| W110 | A long row of actions, today's and four that come |
| W114, M65 | A list beside an open message, twelve types |
| M59 | Heads other than the one of home. Drawn and approved: `Phone*` |
| M62 | The page of an issue on a phone, large photo and map |
| M63 | Three of the four steps |
| M67 | The check on site |

## Older issues
| Issue | What happens |
|---|---|
| #92 The gate draws the fallback font | W95 (#615) closes it, with the two new typefaces in place of Source Sans 3 |
| #69 Two dark schemes | M56 (#639) closes it: the tokens win, because the pick was drawn with them |
| #90 Brown error messages, #91 "Loading..." in English | W99 (#619) closes both |
| #141 Outlined badge, whole pages | W100 (#620) and W97 (#617) each close a half |

## Not built, because it would be new scope
1. The search field in the bar. No page searches everything, and no route answers it.
2. The name of the pod in the bar for others than the pod chief. The server refuses it to them (#114).
3. The names "Today" and "People" in the menu, and the first page as a list of what waits. W72 (#539) and W73 (#540) decide what stands on it.
4. Other tabs on the phone, with My Reports and Map in place of Issues and Profile.
5. How far away an issue is, on the phone's home.
6. A map tied to the list of issues, and photos of before and after: not picked.
7. The bar that compares two numbers. The first story that needs it builds it: W72 (#539) or W87 (#560).

## Stories
None traces to an exit of `specs/requirements/v1.md`: they carry out the owner's pick. So there is no proof handoff. M7 has its own exit for axe on every route. The checks here cover contrast, focus and size of the kit, and make that exit cheaper.

| Story | Issue | Platform | Step | Canvas |
|---|---|---|---|---|
| W95 The portal and its picture tests use the two typefaces of the look | #615 | web | S61 | none |
| W96 The visual gate sees the first eleven pages, whole and in both themes | #616 | web | S61 | none |
| W97 The visual gate sees every page of the portal | #617 | web | S61 | none |
| W98 Pages lie on the street map, and content on solid cards | #618 | web | S64 | none |
| W99 Buttons and fields are large, clear and easy to hit | #619 | web | S64 | none |
| W100 States, types and heat are marks you can read without colour | #620 | web | S64 | none |
| W101 The way of an issue is a road, and figures are large | #621 | web | S64 | none |
| W102 A green rail and a quiet bar lead through the portal | #622 | web | S64 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-w102) |
| W103 Tables are calm on a wide screen and lists on a narrow one | #623 | web | S64 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-w103) |
| W104 Dialogs ask one question, and a page always says how it stands | #624 | web | S64 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-w104) |
| W105 Login and register are one clear card each | #625 | web | S65 | none |
| W106 The first steps of a new administrator are one question at a time | #626 | web | S65 | none |
| W107 The list and the map of issues read at a glance | #627 | web | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-w107) |
| W108 The page of one issue is the page of the direction | #628 | web | S65 | none |
| W109 The heat report leads with the hottest issue | #629 | web | S65 | none |
| W110 The members page shows who waits first | #630 | web | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-w110) |
| W111 The ground admins page shows how each one does | #631 | web | S65 | none |
| W112 The page of the administrators of a sector is one calm list | #632 | web | S65 | none |
| W113 The page of the pod's administrators is one calm list | #633 | web | S65 | none |
| W114 Messages say what they want from you | #634 | web | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-w114) |
| W115 The settings of a sector say what each one does | #635 | web | S65 | none |
| W116 Pod Settings are three clear cards | #636 | web | S65 | none |
| M28 The app brings the two typefaces of the look | #480 | mobile | S61 | none |
| M54 The goldens see the first nine pages, whole and in both themes | #637 | mobile | S61 | none |
| M55 The goldens see every page of the app | #638 | mobile | S61 | none |
| M56 The app has the colours, the ground and the cards of the look | #639 | mobile | S64 | none |
| M57 Buttons, fields and dialogs are large and clear on the phone | #640 | mobile | S64 | none |
| M58 An issue on the phone is a clear row, and its way is a road | #641 | mobile | S64 | none |
| M59 One green head, four tabs, and a frame for every task with steps | #642 | mobile | S64 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-m59) |
| M60 Home opens on the one thing a member comes for | #643 | mobile | S65 | none |
| M61 The lists and the map of issues read at a glance | #644 | mobile | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-m61) |
| M62 The page of one issue shows its way first | #645 | mobile | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-m62) |
| M63 A report asks one question at a time | #646 | mobile | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-m63) |
| M64 Getting into the app takes one field at a time | #647 | mobile | S65 | none |
| M65 A message on the phone says what it wants | #648 | mobile | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-m65) |
| M66 Profile and becoming a ground admin are calm cards | #649 | mobile | S65 | none |
| M67 A check on site is one question with two answers | #650 | mobile | S65 | [approved](https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi#page-m67) |

## Contract and domain
No route, type or term changes. The words for states, types and heat come from `domain/`.
