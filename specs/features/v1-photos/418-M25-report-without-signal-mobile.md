---
issue: 418
story: M25
title: "A report without signal waits on the phone and shows in My Reports"
platform: mobile
status: pending
depends_on: [400, 415, 416, 644, 646]
touches: [mobile/lib/features/issues, mobile/lib/features/report_queue, mobile/lib/shared/widgets, mobile/lib/l10n, mobile/test, mobile/widgetbook, design/registry/mobile.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M25 · A report without signal waits on the phone and shows in My Reports (Mobile)

Read `domain/README.md`, `domain/queued-report.md`, `domain/issue.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

Waits for an approved canvas, drawn by `design/direction.md`. The queue (M22 (#415)) and the copy of the list (M23 (#416)) already work without a page. #400 changes the photo step of the same page.

## Outcome
A member reports in a place without signal, walks on, and sees in My Reports what is still waiting and how old the list is.

## Acceptance criteria
- [ ] AC1 Submit saves the report on the phone and closes the form at once, with or without signal. The message says that the report is saved, and that the app sends it when there is signal.
- [ ] AC2 My Reports shows every waiting report above the issues, with its type, the time it was made and how many photos are still to send.
- [ ] AC3 When the server has confirmed a report, it leaves the waiting part and shows once in the list as an issue, without a pull to refresh.
- [ ] AC4 My Reports shows the time of the last sync above the list, with and without signal.
- [ ] AC5 When the report cannot be saved on the phone, the form stays open with everything in it, and says so.
- [ ] AC6 Report on My Reports, on the issue list and on the map opens the report form.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-photos/`. The designer fills in the file names. States the canvas needs, at 390x844:
- the report form after Submit, with the saved message;
- My Reports with two waiting reports (one is sending) above issues, and the last sync line;
- My Reports with a waiting report and no issues yet;
- My Reports without signal, with an old last sync;
- the report form when saving on the phone failed.

## Contract
No API change. From M22 (#415): `ReportQueue.add(request, photoPaths)` gives `Result<QueuedReport>`, and `reportQueueProvider` gives `List<QueuedReport>`. From M23 (#416): `myIssuesProvider` gives `OwnIssueList(issues, lastSyncAt)`.

## Steps
1. `mobile/lib/features/issues/presentation/pages/report_issue_page.dart`, `_submit`: build the request as today, then `await ref.read(reportQueueProvider.notifier).add(...)`. Success: show the message and go to Home. Failure: keep the form. No wait for the server. Test: extend `report_issue_page_test.dart` (#400).
2. `mobile/lib/features/report_queue/presentation/widgets/queued_report_card.dart` (new): one waiting report, as the canvas shows it. Reuse `IssueTypeIcon` and the card rules of `design/registry/mobile.md`. Test, goldens in light and dark, a Widgetbook use case and a registry row. M26 (#419) adds the refused look.
3. A last sync line, as the canvas shows it: a small widget in `mobile/lib/features/issues/presentation/widgets/last_sync_line.dart`. Local time, through `intl`. Test with a fixed clock.
4. `mobile/lib/features/issues/presentation/pages/my_reports_page.dart`: the waiting reports, the last sync line and the list. `EmptyState.noReports` shows only with no issue and no waiting report. Test: `my_reports_page_test.dart`, one test for each of AC2 to AC4.
5. These Report buttons push `/issues/report`, which today matches `/issues/:id` and opens the page of an issue called "report". Change `my_reports_page.dart`, `issue_list_page.dart` and `issue_map_page.dart` to `/report`. Test: each button opens `ReportIssuePage`.
6. Remove what nothing calls any more: `ReportIssueNotifier` and its states, `IssueRepository.reportIssue`, `IssueApi.reportIssue`, `ReportIssueResponse`, and their tests.
7. New texts go in `mobile/lib/l10n/app_en.arb`, each with a description. Use the words of `domain/queued-report.md`.

## Do not
- Do not ask the member to try again. The app does that.
- Do not show a technical reason, such as "timeout", for a waiting report.
- Do not store or draw a map without signal. The map stays blank.
- Do not show a refused report here as waiting. M26 (#419) shows it.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A report with three photos waits in airplane mode
  as: member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - Log in as John, open My Reports, then turn on airplane mode.
    - Tap Report, take three photos, pick a type and submit.
    - Open My Reports.
  expect: A message says the report is saved, and My Reports shows it as waiting with three photos and the last sync time.
  covers: [AC1, AC2, AC4, AC6]
- id: E2
  title: The report sends itself when the signal comes back
  as: member
  services: [db, backend, web, mobile]
  url: MyReportsPage
  steps:
    - Stay on My Reports after E1 and turn off airplane mode.
    - Wait up to one minute.
    - In the portal, log in as the sector admin and open the new issue.
  expect: The waiting report turns into one issue in the list, and the portal shows it once with three photos.
  covers: [AC3]
- id: E3
  title: The pages match the canvas
  as: member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - Open the canvas link of this story beside the phone.
    - Compare My Reports with a waiting report, and the message after Submit.
    - Open Widgetbook, then the failed save state of the report form.
  expect: Text, order, colours and spacing match the canvas, and the failed save keeps the form filled in.
  covers: [AC2, AC4, AC5]
```
