---
issue: 642
story: M59
title: "One green head, four tabs, and a frame for every task with steps"
platform: mobile
status: pending
depends_on: [641]
touches: [mobile/lib/shared, mobile/test/goldens, mobile/widgetbook, design/registry/mobile.md, mobile/lib/shell, mobile/lib/l10n]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [PhoneHomeLight, PhoneHomeDark, PhoneIssuesLight, PhoneIssuesDark, PhoneMessagesLight, PhoneMessagesDark, PhoneMyReportsLight, PhoneMyReportsDark, PhoneLoginLight, PhoneLoginDark, PhoneLoginKeyboardLight, PhoneLoginKeyboardDark, PhoneStepLight, PhoneStepDark, PhoneStepKeyboardLight, PhoneStepKeyboardDark, PhoneHeadsLight, PhoneHeadsDark, PhoneTabsLight, PhoneTabsDark, PhoneLargeTextHome, PhoneLargeTextLongName, PhoneLargeTextStep]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# M59 · One green head, four tabs, and a frame for every task with steps (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

The last part of the kit on the phone. Today a terracotta bar with the logo stands above a second bar on every page. After this story no shared part has the old look, and the stories of the pages can start. They can run side by side.

## Outcome
A member moves through the app by one head and four tabs.

## Acceptance criteria
- [ ] AC1 Home has a dark green head with the sector and a greeting with the first name. Every other tab and page has a head with its own title, and pages below a tab have a way back.
- [ ] AC2 The four tabs stay Home, Issues, Messages and Profile, each with an icon over a word at 13. The open tab is easy to tell without colour, and the number of unread messages shows.
- [ ] AC3 A task with steps has no tabs: it has an arrow back, a bar that shows the step, and the words "2 of 4".
- [ ] AC4 The logo has its place on the login pages. No page has two heads above each other.
- [ ] AC5 `design/registry/mobile.md` and Widgetbook show all of it, the texts stand in `app_en.arb`, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match the artboards `Phone*` in `design/canvases/v1-look/`, light and dark. Their order is in `PhoneCanvas.json`. `signpost-phone-home` and `signpost-phone-report` stay the reference for the look.

This story builds the head, the tabs, the frame of a step and the bar at the bottom. What lies between them on an artboard is a stand-in from the parts of M56 to M58, and belongs to M60 to M66: a difference there is no finding.

| Artboard, `Light` and `Dark` | Shows |
|---|---|
| `PhoneHome` | The head of home: sector, greeting, the map |
| `PhoneIssues`, `PhoneMessages` | The head of a tab with an action, and the number on Messages |
| `PhoneMyReports` | The head of a page with a way back |
| `PhoneLogin`, `PhoneLoginKeyboard` | The head with the logo, and how far it scrolls away with the keyboard open |
| `PhoneStep`, `PhoneStepKeyboard` | The frame of a step, without and with the keyboard |
| `PhoneHeads` | Home without a name, a tab without an action, one issue with the icon of its type and while it loads, a way back with an action, the photos, a long title |
| `PhoneTabs` | Each tab open, no number and two digits, without colour, with the largest letters |
| `PhoneLargeTextHome`, `PhoneLargeTextLongName`, `PhoneLargeTextStep` (light only) | Letters at 200%, also with a long first name |

What the direction leaves open, and what the artboards settle:
- **Head:** 8 above, 16 below, 16 at the sides, under the status bar. The title wraps and is never cut. The arrow and an action stay in line with its first line. An action is a target of 48 with radius 8, its ground `primaryLight` and its icon `primary` in both themes, and its name is the tooltip.
- **A long word:** a title breaks between words. When its longest word is wider than the room, the whole title gets smaller until that word fits, and never smaller than 30. Only a word that is too wide even at 30 breaks, with a hyphen where the phone can. A title is never cut. At 200% "Christopher" needs 334 of the 302 there, so "Hello Christopher" stands at 54 in place of 60.
- **Colours of the head:** the title in `text.onDark` in both themes, because `onPrimary` is dark green in dark. The second line is `primaryLight` in light and `onSurface` in dark.
- **One issue:** the icon of the type on its square of 44 in `tertiaryContainer` with radius 8, between the arrow and the title and in line with its first line. The type is the title and the state stands under it. All three are in the head today and nowhere else on the page. While it loads there is no square. The head is dark in both themes, so `in_progress` takes its dark colour there.
- **Photos:** the title is "Photo 1 of 3". "1 of 3" alone reads like a step.
- **Login pages:** the logo at 48, the tagline at 14, then the title of the page. So no text lies on the map. This head scrolls away with the content, as the question of a step does, and the strip under the status bar keeps its colour. The main button stays above the keyboard.
- **Open tab:** a pill in `primaryLight` with a border of 2 in `primary`, like a chosen tile, the filled icon, and the word at 600. The others are at 400. The number is `onSecondary` on `secondary` at 14. Nothing shows at zero.
- **Large letters:** the words and the number of the tabs grow to 130% at most. `NavigationBar` limits only its words, so the number needs its own limit. All else follows the phone.
- **Step:** the arrow goes one step back, and on the first step it leaves the task, as the cross does today. The back gesture of the phone does the same as the arrow. The row with the bar and the main button stay in place. The question scrolls away with the content, so that a keyboard and large letters fit together.
- **Words:** sentence case, so "My reports", "Map view", "Issue details". The questions of the four steps are samples: M63 (#646) writes them.

The design reviewer looks first at `app_head`, `step_scaffold`, all of `pages/`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/shared/widgets/app_head.dart` (new) in place of `branding_header.dart` and `munserv_app_bar.dart`: three shapes: `home` with place and greeting, `page` with title, way back and actions, `brand` with the logo. The ground is the one of M56 (#639), the text `onPrimary` in light. It sets the colour of the status bar. Test: `mobile/test/shared/widgets/app_head_test.dart` (new): "Hello Christopher" at 200% letters on a width of 390 keeps the name whole on one line, and a word that is too wide at 30 breaks and stays inside the head.
2. `mobile/lib/shared/widgets/branded_scaffold.dart`: takes a `title` and `actions` for the head in place of an `AppBar`, and `showMapBackground` as today. `mobile/lib/shell/app_shell.dart`: no head of its own any more; the four tabs with the new look; the badge with the number stays. Test: `mobile/test/shell/app_shell_test.dart`.
3. Every page gets the new head: change its `AppBar` to the parameters of the scaffold, and nothing else in it. The pages are found with a search for `AppBar(` in `mobile/lib/features`. Home reads the sector and the first name from `authProvider`; without a name it says only the greeting.
4. `mobile/lib/shared/widgets/step_indicator.dart`: becomes the frame `StepScaffold`: arrow back, bar, "2 of 4", the question as title at 30, the content, and the `StepActionBar` of M57 (#640). `ReportIssuePage` uses it for its frame only: its four steps stay as they are until M63 (#646). An open keyboard must not hide the button. Test: the back gesture on step 2 leads to step 1, and on step 1 out of the report.
5. `mobile/lib/features/auth/presentation/widgets/auth_page_layout.dart`: the head `brand`, inside the part that scrolls.
6. `mobile/lib/l10n/app_en.arb`: greeting, "of", the names that the heads need. Registry, use cases, `mobile/test/goldens/kit_guidelines_test.dart`.
7. Make the pictures anew with `flutter test test/goldens --update-goldens`, and look at each one before you commit it.

## Do not
- Do not change the tabs, their order or where they lead.
- Do not write a wrong greeting for the time of day. One greeting is enough.
- Do not take an action out of a head. The map, the filter and the photos stay in reach.
- Do not change the inside of a page. Its own story does that.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Every page has one head
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - Log in and look at home.
    - Open each tab, then an issue, then its photos, and go back each time.
  expect: Home greets by name with the sector above it, every page has one green head with its title, and the way back works.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The frame of a task with steps
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Start a report and go to the second step.
    - Go back with the arrow.
  expect: There are no tabs, a bar and the words 2 of 4 show the step, and the arrow leads back one step.
  covers: [AC3]
```
