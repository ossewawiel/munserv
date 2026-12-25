---
issue: 416
story: M23
title: "My Reports opens from a copy on the phone"
platform: mobile
status: pending
depends_on: [413, 414]
touches: [mobile/lib/features/issues, mobile/lib/app.dart, mobile/test/features/issues]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M23 · My Reports opens from a copy on the phone (Mobile)

Read `domain/README.md`, `domain/issue.md` (the last sync) and `mobile/CLAUDE.md` first. This handoff is complete on its own.

`depends_on` M20 (#413): without it the app does not open without signal. M21 (#414) brings `MemberFiles`. This story keeps the time of the last sync and hands it to the page; M25 (#418) shows it, because a new line on a screen needs a design.

## Outcome
My Reports shows the member's issues at once, with or without signal.

## Acceptance criteria
- [ ] AC1 After the server sent the member's own issue list, the phone keeps it with the time of that moment.
- [ ] AC2 With a copy, My Reports shows it at once and replaces it when the server answers. Without signal the copy stays, and no error page shows.
- [ ] AC3 Without a copy and without signal, My Reports shows today's error page with Retry.
- [ ] AC4 The provider gives the page the list and the time of the last sync. A failed load does not change that time.
- [ ] AC5 Logging out deletes the copy. Another member on the same phone never sees it.

## Contract
`GET /issues/mine?page=1&limit=20` (`listMyIssues`) is unchanged. New Dart type for the page and for M25 (#418): `OwnIssueList(PaginatedIssueSummaries issues, DateTime lastSyncAt)`.

## Steps
Write the tests of steps 2 and 3 first.
1. `mobile/lib/features/issues/domain/own_issue_list.dart` (new, Freezed, with `fromJson`), exported from `domain.dart`.
2. `mobile/lib/features/issues/data/own_issue_list_store.dart` (new): over `MemberFiles.folder(memberId, 'issues')`, file `own_list.json`: `read(memberId)`, `write(memberId, OwnIssueList)`, `delete(memberId)`. A broken or older file reads as null. Test: `mobile/test/features/issues/data/own_issue_list_store_test.dart`, with real files in a temporary folder.
3. `mobile/lib/features/issues/providers/issue_providers.dart`: replace the function `myIssues` with the notifier `MyIssues` (`Future<OwnIssueList> build()`).
   - It watches only the member id: `authProvider.select((s) => s.memberId)`.
   - `build`: with a copy, return it and start `refresh()` without waiting. Without a copy, wait for the server.
   - `refresh()`: success writes the copy with `DateTime.now().toUtc()` and sets the state. A failure keeps a list that is already there, and is an `AsyncError` only without one.
   - The `page` parameter goes: no caller uses it.
   - Test in `issue_providers_test.dart`: with a copy and a dead server the state is the copy, with its old time; with a copy and a slow server the copy comes first, then the new list; without a copy the error comes; a second member gets no list of the first.
4. `mobile/lib/features/issues/presentation/pages/my_reports_page.dart`: read `data.issues.items`. Pull to refresh awaits `ref.read(myIssuesProvider.notifier).refresh()`. Nothing else on the page changes. Test: `mobile/test/features/issues/presentation/pages/my_reports_page_test.dart` (new): the cards show from a copy with a dead server.
5. `mobile/lib/app.dart`: when `authProvider` goes from authenticated to unauthenticated, delete the copy of the member who was logged in.

## Do not
- Do not keep other members' issues, the sector list or issue details on the phone. The exit names the member's own list.
- Do not show the last sync time, or a text such as "offline". M25 (#418) does that after the design pick.
- Do not store map tiles. Maps stay blank without signal (`v1.md`, Offline).
- Do not cache in the Dio client. The page needs the time of the copy.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: My Reports opens in airplane mode
  as: member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - Log in as John and open My Reports from Home.
    - Close the app fully and turn on airplane mode.
    - Open the app, then open My Reports.
  expect: The same issues show as before, and no error page.
  covers: [AC1, AC2]
- id: E2
  title: Another member does not see the first member's list
  as: other_member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - Turn off airplane mode and log out as John.
    - Log in as Thandi, but do not open My Reports.
    - Turn on airplane mode, then open My Reports.
  expect: The page shows an error with a Retry button, and none of John's issues.
  covers: [AC3, AC5]
```
