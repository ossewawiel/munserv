---
issue: 634
story: W114
title: "Messages say what they want from you"
platform: web
status: pending
depends_on: [624, 265, 267, 381]
touches: [web/src/features/messages, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [WebMessagesWaiting, WebMessagesWaitingDark, WebMessagesAnswered, WebMessagesAnsweredDark, WebMessagesWelcome, WebMessagesWelcomeDark, WebMessagesNoneChosen, WebMessagesNoneChosenDark, WebMessagesEmpty, WebMessagesEmptyDark, WebMessagesLoading, WebMessagesLoadingDark, WebMessagesError, WebMessagesErrorDark, WebMessagesPhone, WebMessagesPhoneDark, WebMessagesPhoneWaiting, WebMessagesPhoneWaitingDark, WebMessagesPhoneAnswered, WebMessagesPhoneAnsweredDark, WebMessagesReason, WebMessagesReasonDark, WebMessagesPhoneReason, WebMessagesPhoneReasonDark, WebMessagesPhoneEmpty, WebMessagesPhoneEmptyDark]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W114 · Messages say what they want from you (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The page is a list beside an open message. Its actions differ by the type of message, and they all stay.

## Outcome
The messages page follows the look.

## Acceptance criteria
- [ ] AC1 The list shows for each message an icon, who or what it is about in bold, one second line and the date. An unread one is told apart by more than colour.
- [ ] AC2 The open message has its subject as title, then the text, and at the end its actions, with one main button.
- [ ] AC3 A message that was answered says in words which answer was given and when.
- [ ] AC4 On a narrow screen the list and the open message are two pages, with a clear way back.
- [ ] AC5 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise. Four things change: ids go, a role is named in words, a filter without a hit says "No messages with this status", and a failure says so in place of "No messages" or "Select a message to view".
- [ ] AC6 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`. Each has a light one and a dark one, with `Dark` at the end of its name. Their order is in `WebPagesCanvas.json`, on the page W114.

| Artboard | Shows |
|---|---|
| `WebMessagesWaiting`, `WebMessagesPhone`, `WebMessagesPhoneWaiting` | The list and a message that waits: side by side at 1440, two pages at 390 |
| `WebMessagesReason`, `WebMessagesPhoneReason` | The reason, after "Reject" |
| `WebMessagesAnswered`, `WebMessagesPhoneAnswered` | The answer and its date, in the place of the actions |
| `WebMessagesWelcome` | A message with tasks, information and one action |
| `WebMessagesNoneChosen` | Nothing chosen, with the keyboard on a message |
| `WebMessagesEmpty`, `WebMessagesPhoneEmpty` | No messages |
| `WebMessagesLoading`, `WebMessagesError` | Loading, and a list that did not load |

What the direction leaves open, and what the artboards settle:
- **Two cards:** from `md` the list takes a third, at least 320, and the message the rest, 24 apart. Both fill the height that is left, at least 468, and each scrolls inside. A lower window scrolls the page. Below `md` they are two pages, and each card is as high as its content.
- **Row:** the icon of the type on a square of 44, the title in 16/700, one line of the text, then the date. An unread message has a dot in `secondary` and the word "Unread" of today, for everyone to see. The open message has the ground `primaryLight`, a line of 4 in `primary` at its left, and `aria-current`.
- **Icons:** application `AssignmentInd`, step down `DirectionsWalk`, invitation accepted `HowToReg`, declined `PersonOff`, welcome `WavingHand`, registration `PersonAdd`, monthly report `Assessment`, every other type `Mail`.
- **Message:** the icon and the subject at 20, then date and status in one line of 14, the text, the tasks, and "Additional Information" without a box of its own.
- **Information:** an id tells a person nothing. The line of `relatedEntityType` and `relatedEntityId` goes for every message, and so does a value in `metadata` that is only a UUID. `role` reads "Role: Sector Admin", from `roles.*`. When nothing is left, the heading goes too.
- **Actions:** below a line at the end of the card, right, the main one last: Reject, Approve. A single action is the main button. "View Ground Admin" has an arrow after its words, because it leads to another page. On a phone each takes the whole width, the main one lowest. Reject, Decline and "Cannot Verify" ask for the reason in the dialog of W104, with the words of today.
- **Answered:** the mark and the word of the answer, then "You answered on" with the date and time of `actionedAt`. Accepted, approved and confirmed have `CheckCircle` in the success colour. Rejected, declined and "Cannot Verify" have `Cancel` in `onSurfaceVariant`. Dismissed has `Archive` in `onSurfaceVariant`, and says "Dismissed on". The server stores the action, such as `approve`: map each one to its word in `messages.actionResults`, and add "Cannot Verify".
- **Phone:** "Back" is the first button on the card of the message.
- **Empty and failed:** one card over the whole width. An empty list keeps its filter, and with a filter set it says "No messages with this status". A failed list shows `ErrorState` with "Try again". One message that fails to load shows the same in its own card, beside the list.
- **What is sent:** #267 makes "Reject" send `reject` and "Cannot Verify" send `cannot_verify`. It merges first. Step 2 keeps what the page then sends.

The design reviewer looks first at `pages-routes--messages`, `pages-routes--message-detail`, `features-messages-*`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/messages/components/MessageList.tsx`: a list with rows of at least 56; every title is bold, and unread has the dot and the word "Unread"; own sizes of letters go. Test: `MessageList.test.tsx`.
2. `web/src/features/messages/components/MessageDetail.tsx`: 367 lines with eight plain MUI buttons. Move the actions to `MessageActions.tsx`, drawn from one table of actions by type, with the atom `Button`; exactly one is the main button. The information as the artboards. Test: in `MessageDetail.test.tsx` the same action goes out for the same button. Two groups of cases change. Information: "should render related entity chip if present" now expects no id, and the two about tasks of a welcome expect "Role:" with "Pod Admin". Add one with a UUID in `metadata`. Answers: the two about an answered and a dismissed message expect the word with its date. Add one for each mark.
3. `web/src/features/messages/MessagesPage.tsx`: the filter once in place of twice; loading in grey rows; a failed list and a failed message as `ErrorState`; the sentence for a filter without a hit; the height without `calc(100vh - 200px)`. Test: `MessagesPage.test.tsx`.
4. `web/src/locales/{en,af,zu}/translation.json`, `messages.*`: what the artboards add, and `roles.*` with its six names in Afrikaans and isiZulu, where they are missing today. The default words in the code, such as `t('messages.title', 'Messages')`, go.
5. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--messages`, `pages-routes--message-detail` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not mark a message as read at another moment than today.
- Do not add or take away an action, a column or a field, apart from the ids of AC5.
- Do not change a file under `web/src/components` or `web/src/theme`. A shared part that does not fit is a finding for the summary: other pages are being built at the same time.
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
  title: A message that waits for an answer
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Log in as the sector admin and open Messages.
    - Open an unread message with a button for an answer.
  expect: The list tells read from unread without colour, and the open message has one main button at its end.
  covers: [AC1, AC2, AC5]
- id: E2
  title: A message on a phone
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/messages
  steps:
    - Make the window as narrow as a phone.
    - Open a message that was answered, and go back.
  expect: The message fills the page, says which answer was given, and one button leads back.
  covers: [AC3, AC4]
```
