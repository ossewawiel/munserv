---
issue: 648
story: M65
title: "A message on the phone says what it wants"
platform: mobile
status: pending
depends_on: [642, FIX664M]
touches: [mobile/lib/features/messages/presentation]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [PhoneMessageListLight, PhoneMessageListDark, PhoneMessageFilterSheetLight, PhoneMessageFilterSheetDark, PhoneMessageListUnreadLight, PhoneMessageListUnreadDark, PhoneMessageListEmptyLight, PhoneMessageListEmptyDark, PhoneMessageWaitingLight, PhoneMessageWaitingDark, PhoneMessageCheckLight, PhoneMessageCheckDark, PhoneMessageClosedLight, PhoneMessageClosedDark, PhoneMessageAnsweredLight, PhoneMessageAnsweredDark, PhoneMessageLargeText]
design_approved: true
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
- [ ] AC3 A message that was answered says in words which answer was given. A check that was closed without this reader says that no answer is needed.
- [ ] AC4 The filter says in words what is set.
- [ ] AC5 Everything a member can do and read here today is still there.
- [ ] AC6 The folder holds no colour, border or size of letters of its own, its texts come from `app_en.arb`, only pictures of these pages change, and format, analysis, tests, goldens and the debug build pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`, light and dark. Their order is in `PhonePagesCanvas.json`, in the group M65. The rows follow `signpost-phone-home`.

| Artboard, `Light` and `Dark` | Shows |
|---|---|
| `PhoneMessageList` | Read and unread messages |
| `PhoneMessageFilterSheet`, `PhoneMessageListUnread` | The filter open, and a filter that is set |
| `PhoneMessageListEmpty` | No messages |
| `PhoneMessageWaiting`, `PhoneMessageCheck` | An invitation that waits for an answer, and a request for a check |
| `PhoneMessageClosed` | A request for a check that somebody else answered, or that expired |
| `PhoneMessageAnswered` | The invitation after the answer |
| `PhoneMessageLargeText` (light only) | Letters at 200% |

What the direction leaves open, and what the artboards settle:
- **Row:** the subject in bold, one line of the text that is cut at the end, and the date below it ("2 hours ago"). An unread one has the word "Unread" before the date, in `onSecondary` on `secondary`. The date stands below and not at the end, so that a long subject keeps the width.
- **Icons:** invitation `person_add`, application `assignment_ind`, new issue `fact_check`, fix `task_alt`, approved `how_to_reg`, declined `person_off`, revoked `person_remove`, invitation declined `cancel`, step down `logout`, registration `badge`, report `assessment`, welcome `waving_hand`. None of them is the icon of a state or a type of issue.
- **Filter:** the action in the head opens a sheet with "All messages", "Unread" and "Answered", in the look of M57, over the tabs. When one is set, a button above the rows says it: "Only unread" or "Only answered". One tap on it brings all messages back. With all of them there is no such button. It scrolls away with the rows.
- **Nothing there:** "No messages" as drawn. With a filter set, the sentence is "No message fits this filter."
- **Open message:** the subject from the server is the title. Then one card with the icon, the kind ("Invitation"), date and time, and the text. When the message is about an issue, a second card leads to it.
- **Actions:** a `StepActionBar`: the main button lowest, the second above it. The head and the bar stay, the cards scroll. When there is no button to show, there is no bar: a monthly report comes with the action `view`, for which the app has none.
- **Sending and failure:** as in M67 (#650). The main button keeps its colours and says "Sending your answer" beside the ring, and the second one is off. A failure stands in `FormErrorBanner` above the cards: "Your answer was not sent", and why.
- **Answered:** the bar is gone, and a card below the text says "Your answer" and "Accepted". For a check it says the outcome: "Confirmed", "Not found", "Not fixed" or "Cannot verify".
- **Closed:** a message that is `dismissed` has no bar. A card below the text says "This check is closed, so you do not need to answer." The server does not say why it closed, and it also closes a check that expired, so the page does not say that somebody else answered. The issue stays in reach.
- **Words of the server:** subjects and texts show as the server sends them, with its capitals. A word that is wider than its row breaks.

The design reviewer looks first at `pages/messages`, `pages/message_detail`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `mobile/lib/features/messages/presentation/widgets/message_visuals.dart` (new): one `switch` with the icon and the name for each `MessageType`, without colours, as listed above, in place of the two in `message_list_tile.dart` and `message_detail_page.dart`. Names from `app_en.arb`. Test: every type has both.
2. `message_list_tile.dart`: the row of AC1, with the word for unread in its `Semantics`. `messages_page.dart`: one card with rows; the filter as the artboard.
3. `message_detail_page.dart`, 277 lines: the text on a card; the actions in a `StepActionBar`. The server sends the answer as `accept`, `decline`, `approve`, `reject`, `dismiss` or `acknowledge`, and for a check as `confirmed`, `not_found`, `not_fixed` or `cannot_verify` (#664). The page knows `accepted` and the like, and the four outcomes, whose words are the `displayName` of `VerificationResult`: give each of the others a word, and test all of them. Test `dismissed` in `message_detail_page_test.dart` (from #664): the sentence, and no bar. `message_action_buttons.dart`: exactly one main button. Test: `message_action_buttons_test.dart` (new): each button sends what it sent before, there is no bar for `view`, and a failure shows the banner and keeps the buttons. A check has one button, "Verify now", which opens its page and sends nothing.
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
