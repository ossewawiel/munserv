---
issue: 719
story: FIX719
title: "The app shows every date and time on the phone's own clock"
platform: mobile
status: completed
depends_on: []
touches: [mobile/lib/shared/utils, mobile/lib/features/issues/presentation, mobile/lib/features/messages/presentation, mobile/test, mobile/CLAUDE.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-28"
files_changed:
  - mobile/lib/shared/utils/formatters.dart
  - mobile/lib/features/issues/presentation/pages/issue_detail_page.dart
  - mobile/lib/features/issues/presentation/widgets/issue_timeline.dart
  - mobile/lib/features/issues/presentation/widgets/issue_card.dart
  - mobile/lib/features/messages/presentation/widgets/message_list_tile.dart
  - mobile/lib/features/messages/presentation/pages/message_detail_page.dart
  - mobile/test/goldens/fixtures.dart
  - mobile/CLAUDE.md
tests_added:
  - mobile/test/support/server_time.dart
  - mobile/test/shared/utils/formatters_test.dart
  - mobile/test/features/issues/presentation/widgets/issue_timeline_test.dart
  - mobile/test/features/issues/presentation/widgets/issue_card_test.dart
  - mobile/test/features/issues/presentation/pages/issue_detail_page_test.dart
  - mobile/test/features/messages/presentation/widgets/message_list_tile_test.dart
  - mobile/test/features/messages/presentation/pages/message_detail_page_test.dart
---

# #719 · The app shows every date and time on the phone's own clock (Mobile)

Read `domain/README.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own. The evidence is in `719-times-in-phone-zone-investigation.md`. The server sends UTC, which is right. Five widgets print its hour and day as they come. `ui` is false because every format stays. This fix merges before M54 (#637), M24 (#417) and FIX664M, which edit the same files.

## Outcome
A member in South Africa reads the time that their own clock showed.

## Acceptance criteria
- [ ] AC1 The history on the page of an issue shows date and time in the phone's time zone, with the history of the server and without one.
- [ ] AC2 An open message shows its date and time in the phone's time zone.
- [ ] AC3 The date on an issue card and on a message row, which shows from the seventh day on, is the day in the phone's time zone.
- [ ] AC4 The ages, such as "30m ago" and "Yesterday", stay as they are.
- [ ] AC5 One shared file turns a time into text. The tests fail on the old code on a machine in UTC. No golden picture changes.

## Contract
None. Every time in the API is an instant in UTC with a `Z`, such as `2026-12-01T22:30:00Z`. The generated `fromJson` gives a UTC `DateTime`.

## Steps
Write steps 1 and 2 first, and see each case fail except the one for the age.
1. `mobile/test/support/server_time.dart` (new). CI runs in UTC, where a real `toLocal()` changes nothing, so this class brings its own phone:
   ```dart
   /// A time from the server, as a phone two hours ahead of UTC sees it.
   class ServerTime extends Fake implements DateTime {
     ServerTime(String iso) : _utc = DateTime.parse(iso);
     final DateTime _utc;
     @override
     DateTime toLocal() {
       final phone = _utc.add(const Duration(hours: 2));
       return DateTime(phone.year, phone.month, phone.day, phone.hour, phone.minute);
     }
     // isUtc is true; year, month, day, hour, minute and microsecondsSinceEpoch come from _utc
   }
   ```
2. With `ServerTime('2026-12-01T22:30:00Z')`, one case each, under `mobile/test/features/`:
   - `issues/presentation/widgets/issue_timeline_test.dart`: `2/12/2026 00:30`.
   - `issues/presentation/pages/issue_detail_page_test.dart` (new), with an `IssueDetail` without history through an override of `issueDetailProvider`: `2/12/2026 00:30`. Use `pump()` twice.
   - `issues/presentation/widgets/issue_card_test.dart`: `2/12/2026`. A second case with a `ServerTime` of 30 minutes ago: `30m ago`. It passes today, and has to stay green.
   - `messages/presentation/widgets/message_list_tile_test.dart` (new): `2/12/2026`.
   - `messages/presentation/pages/message_detail_page_test.dart` (new), with overrides of `messageDetailProvider` and `messagesRepositoryProvider` (the page marks the message as read): `2/12/2026 at 00:30`.
3. `mobile/lib/shared/utils/formatters.dart` (new, named like the one of the portal): `formatDate` gives `2/12/2026`, `formatTime` gives `00:30`, and `formatDateTime` gives both with a space between. The first two call `time.toLocal()` once and read only from the result. Test: `mobile/test/shared/utils/formatters_test.dart` (new), one case each.
4. Use them, and delete the private `_formatDateTime` of each file:
   - `mobile/lib/features/issues/presentation/pages/issue_detail_page.dart` and `widgets/issue_timeline.dart`: `formatDateTime`.
   - `mobile/lib/features/issues/presentation/widgets/issue_card.dart` and `mobile/lib/features/messages/presentation/widgets/message_list_tile.dart`: `formatDate` in the last line of the age. The lines above it stay.
   - `mobile/lib/features/messages/presentation/pages/message_detail_page.dart`: the date, " at ", the time.
5. `mobile/test/goldens/fixtures.dart`, the comment of `referenceDate`: it is local time on purpose, because a UTC date would draw another picture in another time zone. Change no value.
6. `mobile/CLAUDE.md`, rule 5: a date or time on a screen goes through `shared/utils/formatters.dart`.

## Do not
- Do not call `toLocal()` in a model, a converter or a repository. Models keep UTC: a local `DateTime` loses its zone in `toJson`, and M23 (#416) writes such JSON to the phone.
- Do not change a format or the words of an age. The look does that: M58 (#641) and M65 (#648).
- Do not touch `ground_admin_status_card.dart`. It has the fault too, but no page shows it, and M66 (#649) deletes it.
- Do not add a package, set a time zone in `.github/workflows/ci.yml`, or touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
cd .. && git diff --exit-code origin/master -- mobile/test/goldens/goldens
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
Set the time zone of the phone to Johannesburg first. Run `python3 scripts/dev-seed.py` once: it leaves a message for Sipho.
```yaml
- id: E1
  title: A new report shows the time on the phone's clock
  as: member
  services: [db, backend, mobile]
  url: IssueDetailPage
  steps:
    - Log in as John Doe, report an issue, and look at the phone's clock when you send it.
    - Open My Reports, and look at the age of the new issue.
    - Open the issue and scroll to Status History.
  expect: The list says "Just now" or a few minutes, and the history shows the time that the clock showed.
  covers: [AC1, AC4]
- id: E2
  title: A report from half past midnight shows its own day
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update issues set created_at = ''2026-12-01T22:30:00Z'' where id = ''550e8400-e29b-41d4-a716-446655440102''; update issue_state_history set changed_at = ''2026-12-01T22:30:00Z'' where issue_id = ''550e8400-e29b-41d4-a716-446655440102'' and state = ''reported''"`'
    - Open Issues, pull down to load again, and find the street light that is in progress.
    - Open it and scroll to Status History.
  expect: The card says 2/12/2026, and the history says that it was reported on 2/12/2026 at 00:30.
  covers: [AC1, AC3]
- id: E3
  title: A message from half past midnight shows its own day
  as: ground_admin
  services: [db, backend, mobile]
  url: MessageDetailPage
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update messages set created_at = ''2026-12-01T22:30:00Z'' where recipient_type = ''member''"`'
    - Log in as Sipho Dlamini and open Messages.
    - Open a message.
  expect: The row says 2/12/2026, and the open message says 2/12/2026 at 00:30.
  covers: [AC2, AC3]
```
