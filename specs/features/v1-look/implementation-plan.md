# v1-look: implementation plan

Plan steps: S61, S64, S65. Read `spec.md` in this folder for the decisions.

## Phases
| Phase | Stories | Who | Gate to the next phase |
|---|---|---|---|
| 0 | `docs/design-direction` and this plan | main session | on master |
| 1, S61 | W95 (#615), W96 (#616), W97 (#617). M28 (#480), M54 (#637), M55 (#638) | `web-implementer`, `mobile-implementer` | merged, with the planted faults shown red |
| 2, S64 without canvas | W98 (#618), W99 (#619), W100 (#620), W101 (#621). M56 (#639), M57 (#640), M58 (#641) | the same | merged |
| 2, canvas | W102, W103, W104 and M59 | `designer`, then `design-reviewer` | `APPROVE`, best during phase 1 |
| 3, S64 with canvas | W102 (#622), W103 (#623), W104 (#624). M59 (#642) | the implementers | merged |
| 3, canvas | W107, W110, W114, M61, M62, M63, M65, M67 | `designer`, then `design-reviewer` | `APPROVE`, best during phase 2 |
| 4, S65 | W105 to W116, M60 to M67 | the implementers | merged |

A tick of the factory never starts the designer. A session with `/factory run` does, or the main session. When nobody draws the first four canvases, the web chain stops after W101 and the phone chain after M58.

## Dependencies
| Story | Waits for | Reason |
|---|---|---|
| W95 (#615) | nothing | The first on the web |
| W96 (#616) | W95 (#615) | The typefaces: otherwise all new pictures change again |
| W97 (#617) | W96 (#616) | The frame for pictures of pages |
| W98 (#618) | W97 (#617) | Pictures of all pages, which show what a kit story changes |
| W99 (#619) | W98 (#618) | The new colours in the theme; the same pictures |
| W100 (#620) | W99 (#619) | The buttons; the same pictures |
| W101 (#621) | W100 (#620) | The icons; the same pictures |
| W102 (#622) | W101 (#621) | The same pictures |
| W103 (#623) | W102 (#622) | The page around a table; the same pictures |
| W104 (#624) | W103 (#623) | The states inside a table; the same pictures |
| W105 (#625) | W104 (#624) | The last kit story |
| W106 (#626) | W104 (#624) | The last kit story |
| W107 (#627) | W104 (#624) | The last kit story |
| W108 (#628) | W104 (#624) | The last kit story |
| W109 (#629) | W104 (#624) | The last kit story |
| W110 (#630) | W104 (#624) | The last kit story |
| W111 (#631) | W104 (#624) | The last kit story |
| W112 (#632) | W104 (#624) | The last kit story |
| W113 (#633) | W104 (#624) | The last kit story |
| W114 (#634) | W104 (#624) | The last kit story |
| W115 (#635) | W104 (#624) | The last kit story |
| W116 (#636) | W104 (#624) | The last kit story |
| M28 (#480) | nothing | The first on the phone |
| M54 (#637) | M28 (#480) | The typefaces |
| M55 (#638) | M54 (#637) | The frame for pictures of pages |
| M56 (#639) | M55 (#638), W95 (#615) | Pictures of all pages; the tokens |
| M57 (#640) | M56 (#639) | The colours; the same pictures |
| M58 (#641) | M57 (#640) | The states and buttons; the same pictures |
| M59 (#642) | M58 (#641) | The bar for a step; the same pictures |
| M60 (#643) | M59 (#642) | The last kit story |
| M61 (#644) | M59 (#642) | The last kit story |
| M62 (#645) | M59 (#642) | The last kit story |
| M63 (#646) | M59 (#642), #400 | The last kit story; the photo step with the camera only |
| M64 (#647) | M59 (#642) | The last kit story |
| M65 (#648) | M59 (#642) | The last kit story |
| M66 (#649) | M59 (#642) | The last kit story |
| M67 (#650) | M59 (#642) | The last kit story |

`touches` leaves out `web/src/locales` and `mobile/lib/l10n` for the page stories, although each adds texts. In the web file each page has its own part, so the changes merge by themselves. In `app_en.arb` a story puts its new texts beside the old ones of its page. The app has English only: M7 brings the other two files. When the generated `app_localizations*.dart` conflict, take master in and run `flutter gen-l10n`.

## How a kit story runs
1. The implementer makes the code and the tests, and gets `typefaces.spec.ts` and `kit.spec.ts` green on its machine. A red one makes the script for the pictures refuse the whole report.
2. It pushes. The visual gate is red, because the pictures differ. That is expected, and no defect.
3. It takes the pictures from that run with the script, looks at them, and pushes again. On the phone it makes them itself.
4. The design reviewer looks first at the pictures that the handoff names, then at one page of each kind.
5. `design-approved`, code review, merge. Only then does the next kit story start.

While a kit story is in review, no other story that changes the same platform's pictures should merge. W85 (#558) is ready today and adds one picture: let it merge before W95 (#615). W48 (#437), W74 (#541) and W90 (#563) add entries to the menu later: that changes the picture of every page for those roles, so let each run alone.

## Estimate
37 stories: 22 on the web and 15 on the phone. One tick takes up to two, and the chains let it take one of each platform. That gives 19 ticks if each story passes the first time. The kit stories change much, so plan with 24 to 26 ticks. At 1 to 3 dollars a story and 10 dollars a day, that is about 8 to 12 days. The designer and the reviewer of canvases come on top, for 12 stories.

## Overlap with other open work
| Ours | Theirs | How it is kept apart |
|---|---|---|
| W95, W98 | W36 (#473), W37 (#474), W38 (#475) | W38 writes `Input.tsx` anew: no story here touches it. The theme reaches its field. The two typefaces add 71 KB of font files; the budget of the login counts scripts and styles, so it does not move |
| W107 | W39 (#478) | W39 loads the part of the map on the screen, W107 draws the pins. Whoever is second keeps the other's part |
| W115 | W37 (#474) | The page that says "coming soon" moves to a folder of its own. The handoff names both places |
| M28 | M21 (#414), M22 (#415), M24 (#417), I17 (#476) | `touches`: they all change `pubspec.yaml` or `mobile/assets` |
| M58, M61 | M23 (#416), M24 (#417), M27 (#479) | They change what the lists and the map load, not how they look |
| M59, M64 | M20 (#413) | `touches` on the login pages |
| M63 | M10 (#400) | `depends_on` |
| W102 | W48 (#437), W74 (#541), W90 (#563) | They come after the kit |

## Handoffs of other features that this plan changed
`depends_on` got these lines: W34 (#401) + #625; W53 (#458) + #625; W62 (#506) + #625; W35 (#402) + #628; W75 (#542) + #628; W47 (#436) + #624; W49 (#438) + #636; W54 (#460) + #630; W63 (#507) + #630; W61 (#505) + #626, #632, #633; W72 (#539) + #624; W87 (#560) + #624; M25 (#418) + #644, #646; M39 (#463) + #649; M40 (#464) + #649; M49 (#512) + #649; M50 (#513) + #647.
On the branch `docs/m11-plan` two more are needed: `588-W92-ai-settings-web.md` adds #636, and `593-M53-photos-on-the-verify-page-mobile.md` adds #650. W93, W94 and M52 wait already, through W35, W75 and M25.
Handoffs that say "it waits for the owner's pick of a look" now wait for a canvas only: the pick is made.

## After the merge
- After M56 (#639), the main session updates the skill `mobile-design-system`: its rule for a card shows a border and `surface`. An implementer cannot edit `.claude/`.
- After M60 (#643), `QuickActionCard` has no user: open a tech-debt issue to delete it.
- After the last page story, a search for `border: 1`, `variant="caption"` and hex colours in `web/src/features`, and for `Colors.` in `mobile/lib/features`, finds only what W72 to W74 and W87 to W90 replace.
- #69 and #91 have `status:ready` and no handoff. Take that label off, so that no session plans them a second time.
