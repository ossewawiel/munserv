---
issue: 648
story: M65
title: "A message on the phone says what it wants"
platform: mobile
status: pending
depends_on: [642]
touches: [mobile/lib/features/messages/presentation]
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

# M65 · A message on the phone says what it wants (Mobile)

Read `mobile/CLAUDE.md`, `design/direction.md` and `design/registry/mobile.md` first. This handoff is complete on its own.

Twelve types of messages have their own literal colour today. After this story, none has: an icon and words tell them apart.

## Outcome
The messages in the app follow the look.

## Acceptance criteria
- [ ] AC1 Each row has an icon on a square, the subject in bold, one second line and the date. An unread one is told apart by more than colour.
- [ ] AC2 The open message has its subject as title, then the text, and its actions at the bottom with one main button.
- [ ] AC3 A message that was answered says in words which answer was given.
- [ ] AC4 The filter says in words what is set.
- [ ] AC5 Everything a member can do and read here today is still there.
- [ ] AC6 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-look/`. No reference screen shows messages. The rows follow `signpost-phone-home`. Needed, in light and dark: the list with read and unread, the filter, an empty list, a message that waits for an answer, and one that was answered.

The design reviewer looks first at `pages/messages`, `pages/message_detail`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/messages/presentation/widgets/message_visuals.dart` (new): one `switch` with the icon and the name for each `MessageType`, without colours, in place of the two in `message_list_tile.dart` and `message_detail_page.dart`. Names from `app_en.arb`. Test: every type has both.
2. `message_list_tile.dart`: the row of AC1, with the word for unread in its `Semantics`. `messages_page.dart`: one card with rows; the filter as the artboard.
3. `message_detail_page.dart`, 277 lines: the text on a card; the actions in a bar at the bottom. `message_action_buttons.dart`: exactly one main button. Test: `message_action_buttons_test.dart` (new): each button sends what it sent before.
4. `mobile/lib/l10n/app_en.arb`: every English text of these files.
5. Make the pictures of these pages anew with `flutter test test/goldens/pages --update-goldens`, and look at each one. Only `messages_*` and `message_detail_*` may differ. When another picture differs, a shared widget changed: take that out.

## Do not
- Do not mark a message as read at another moment than today.
- Do not add a type of message.
- Do not add or take away an action or a fact.
- Do not change a file under `mobile/lib/shared` or `mobile/lib/shell`. A shared widget that does not fit is a finding for the summary: other pages are being built at the same time.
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
  title: The list of messages
  as: member
  services: [db, backend, mobile]
  url: MessagesPage
  steps:
    - Log in and open Messages.
    - Filter by unread, and take the filter away.
  expect: Read and unread are easy to tell apart without colour, and the page says which filter is set.
  covers: [AC1, AC4, AC5]
- id: E2
  title: Answering a message
  as: ground_admin
  services: [db, backend, mobile]
  url: MessageDetailPage
  steps:
    - Log in as the ground admin and open a message that asks for a check.
    - Look at its buttons, and go back.
  expect: The text is on a card, and one wide main button is at the bottom.
  covers: [AC2, AC3]
```
