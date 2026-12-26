---
issue: 419
story: M26
title: "A member sees why a report was refused and corrects it"
platform: mobile
status: pending
depends_on: [257, 418]
touches: [mobile/lib/features/issues, mobile/lib/features/report_queue, mobile/lib/routing, mobile/lib/l10n, mobile/test, mobile/widgetbook]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M26 · A member sees why a report was refused and corrects it (Mobile)

Read `domain/README.md`, `domain/queued-report.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

Waits for an approved canvas, drawn by `design/direction.md`. The queue already marks a report `refused` with the server's code and message (M22 (#415)); no page shows it yet.

## Outcome
A refused report tells the member what is wrong, and one correction sends it again.

## Acceptance criteria
- [ ] AC1 My Reports shows a refused report above the waiting ones, with the server's reason in words.
- [ ] AC2 The member can open a refused report, change its type, location, photos and description, and send it again. It is then waiting, and goes with the member's sector of that moment.
- [ ] AC3 When the server already made the issue and refused one photo, the page names that photo. The member can only replace or remove it, and the rest cannot be changed.
- [ ] AC4 The member can delete a refused report after a question that asks to confirm.
- [ ] AC5 Leaving the page without sending keeps the report refused and unchanged.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-photos/`. The designer fills in the file names. States the canvas needs, at 390x844:
- My Reports with one refused and one waiting report;
- the correction page with the reason, for a refused report;
- the correction page for one refused photo, with the rest locked;
- the question before a delete.

## Contract
No API change. Reasons that the member can meet today, from the body `{"error": {"code": "...", "message": "..."}}`:

| Answer | Code | Message |
|---|---|---|
| `403` on the report | `FORBIDDEN` | `You can only report issues in your own sector` (#257) |
| `400` on the report | `VALIDATION_ERROR` | `Invalid issue type`, for example |
| `400` on a photo | `VALIDATION_ERROR` | `File is not a JPEG, PNG or WebP photo` |
| `409` on either | `CONFLICT` | `This report id is already in use` |

## Steps
1. `mobile/lib/features/report_queue/domain/queued_report.dart`: `corrected({type, location, sectorId, description})` sets `waiting` and clears the refusal. The ids stay, except after `CONFLICT`: then the report and its photos get new ids. Test each case.
2. `mobile/lib/features/report_queue/data/report_queue_store.dart`: `replacePhotos(QueuedReport, List<String> keepIds, List<String> newPaths)` copies new photos with new ids and the time of now as `submittedAt`, saves, then deletes the old files. Confirmed photos always stay. Test with real files, and with a stop between the copy and the save.
3. `mobile/lib/features/report_queue/providers/report_queue_providers.dart`: `correct(...)`, which saves and calls `sendNow()`.
4. `mobile/lib/features/report_queue/presentation/widgets/queued_report_card.dart`: the refused look with the reason. Goldens in light and dark, and a Widgetbook use case.
5. `mobile/lib/features/issues/presentation/pages/report_issue_page.dart`: accept an optional queued report. The form starts filled, shows the reason with `FormErrorBanner`, and sends through `correct`. On opening, call `AuthNotifier.verifySession()` (M20 (#413)), and take the sector from `authProvider` when the member sends: a member who moved gets the new sector. With `issueConfirmed`, show only the photo step.
6. `mobile/lib/routing/app_router.dart`: the route `/my-issues/queued/:id`, for a refused report of the logged-in member. An unknown id goes back to My Reports.
7. Texts in `app_en.arb`. The reason is the server's own message; the app adds the words around it.
8. Tests: `report_issue_page_test.dart` and `my_reports_page_test.dart`, one test for each criterion.

## Do not
- Do not build a second report form. The same page serves both.
- Do not translate or shorten the server's message. Server texts get their languages in milestone M7.
- Do not send a refused report again without a change by the member.
- Do not delete a refused report by age.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A refused report shows its reason and goes after a correction
  as: member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - Log in as John, turn on airplane mode, then submit a report with one photo.
    - "`docker exec munserv-db psql -U munserv munserv_dev -c \"UPDATE members SET sector_id = '550e8400-e29b-41d4-a716-446655440002' WHERE email = 'john.doe@example.com'\"`"
    - Turn off airplane mode and wait for My Reports to change.
    - Open the refused report, then send it again without another change.
  expect: The report first says you can only report issues in your own sector, and then it becomes an issue in the list.
  covers: [AC1, AC2]
- id: E2
  title: A refused report can be deleted
  as: member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - "`docker exec munserv-db psql -U munserv munserv_dev -c \"UPDATE members SET sector_id = '550e8400-e29b-41d4-a716-446655440001' WHERE email = 'john.doe@example.com'\"`"
    - Submit another report in airplane mode, then turn airplane mode off.
    - Open the refused report, tap Delete, then confirm.
  expect: The app asks once before it deletes, and the report is gone from My Reports.
  covers: [AC4]
```
