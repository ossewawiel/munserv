---
issue: 668
story: FIX668
title: "A new filter on the phone starts on page 1"
platform: mobile
status: pending
depends_on: []
touches: [mobile/lib/features/issues/providers, mobile/lib/features/messages/providers, mobile/test/features/issues/providers, mobile/test/features/messages/providers]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# #668 · A new filter on the phone starts on page 1 (Mobile)

Read `domain/README.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own. The evidence is in `668-filter-starts-on-page-1-investigation.md`.

The setters of both filters keep the page. `resetPage` was made for this, and nothing calls it. The setter itself must do it, so that no page can forget it. M61 (#644) draws the issue list anew and waits for this fix.

## Outcome
A member who sets a filter on page 2 sees the first issues that fit.

## Acceptance criteria
- [ ] AC1 When a member sets, changes or takes away the state, the type or the order of the issue list, the app asks for page 1. The other choices stay.
- [ ] AC2 When the member's sector changes, the issue list starts on page 1.
- [ ] AC3 When the status or the type of the message filter changes, the app asks for page 1.
- [ ] AC4 The buttons for the next and the previous page keep the filter and the order.

## Contract
None. `GET /issues` and `GET /messages` stay as they are.

## Steps
Write step 1 first and see it fail: the page is 2.
1. `mobile/test/features/issues/providers/issue_providers_test.dart`, a new group `IssueFilterState`. Use a `ProviderContainer` with the mocked `issueRepositoryProvider`, and with `authProvider` overridden by a small notifier that is `authenticated` in sector `s1`; the real one reads the storage of the phone.
   - `asks for page 1 when the state, the type or the order changes on page 2`: one test for each, and one that sets a state and takes it away with `null`. Read `issuesProvider`, call `nextPage`, then the setter, and check the last `IssueFilter` that the repository got: its page, and the choices that were set before.
   - `starts on page 1 when the sector changes`: the notifier moves to sector `s2`.
   - `keeps the filter when the page changes`: with `nextPage` and `previousPage`.
2. `mobile/lib/features/issues/providers/issue_providers.dart`, `IssueFilterState`: `page: 1` in the `copyWith` of `setStateFilter`, `setTypeFilter` and `setSortBy`, and in the one of the listener for the sector. Delete `resetPage`.
3. `mobile/test/features/messages/providers/messages_providers_test.dart` (new): the same for `setStatusFilter` and `setTypeFilter`, set and taken away, with the mocked `messagesRepositoryProvider`.
4. `mobile/lib/features/messages/providers/messages_providers.dart`, `MessagesFilterState`: `page: 1` in both setters. Delete `resetPage`.

## Do not
- Do not reset the page in a widget. M61 (#644) and M65 (#648) replace those widgets.
- Do not change `clearFilters`. It starts on page 1 already, and M61 changes what it does with the order.
- Do not change `IssueFilter.toQueryParameters`. #485 mends the values that it sends.
- Do not add buttons for pages to the messages.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
The first step of E1 adds 25 copies of a reported pothole, so that the list has two pages.

```yaml
- id: E1
  title: A filter set on page 2 shows what fits
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "insert into issues select (jsonb_populate_record(i, jsonb_build_object(''id'', gen_random_uuid()))).* from issues i, generate_series(1, 25) where i.id = ''550e8400-e29b-41d4-a716-446655440100''"`'
    - Log in as John Doe, open Issues, scroll down and go to page 2.
    - Set the state to Confirmed.
  expect: The list shows the confirmed water leak, and not the page that says there are no issues.
  covers: [AC1]
- id: E2
  title: A new order starts at the top, and the pages keep the filter
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Take the filter away, go to page 2 and sort by date.
    - Set the state to Reported, and go to page 2 and back.
  expect: After each new choice the footer says page 1, and on page 2 every issue is still a reported one.
  covers: [AC1, AC4]
```
