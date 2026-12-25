---
issue: 485
story: TD485
title: "The issue filter of the app sends wire values"
platform: mobile
status: pending
depends_on: [61]
touches: [mobile/lib/features/issues/domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
files_changed: []
tests_added: []
---

# TD485 · The issue filter of the app sends wire values (Mobile)

Read `domain/README.md` and `domain/issue-type.md` first. This handoff is complete on its own. Title `fix(mobile): the issue filter sends wire values (#485)`; the PR body says `Plan step: none` and `Closes #485`.

`IssueFilter.toQueryParameters()` sends `state!.name` and `type!.name`, the Dart names. The server knows `water_leak` and refuses `waterLeak`. An existing test expects the wrong value. #61 (PR #363) changes both enums, so this comes after it.

## Outcome
A member who filters the issue list on any state or type gets the matching issues.

## Acceptance criteria
- [ ] AC1 Every state and every type is sent as its `snake_case` wire value.
- [ ] AC2 The sort order is still sent as `heat` or `createdAt`, which are the values the server takes.

## Contract
None. `GET /issues` in `specs/contracts/openapi.json` stays as it is.

## Steps
Write step 1 first and see it fail.
1. `mobile/test/features/issues/domain/issue_filter_test.dart`: the test `toQueryParameters includes optional fields when set` expects `water_leak`. Add `toQueryParameters sends the wire value of every state and type`: loop over `IssueState.values` and `IssueType.values`, and check that what is sent equals `toApiString()`, holds only small letters and underscores, and reads back through `fromString` to the same value.
2. `mobile/lib/features/issues/domain/issue_filter.dart`: `state!.toApiString()` and `type!.toApiString()`.
3. Search `mobile/lib` for other places that send `.name` of an enum to the server, and fix them in the same way, each with a test. Name them in the summary.

## Do not
- Do not rename an enum value, and do not change `fromJson` or a generated file.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A filter on water leaks shows water leaks
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Log in as John Doe and open the issue list.
    - Filter on the type water leak, then on the state in progress.
  expect: Each time the list shows only the matching issues, or says that there are none. No error shows.
  covers: [AC1]
- id: E2
  title: The list still sorts
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Take the filters away.
    - Sort on date, then on priority.
  expect: The newest issue stands first, and then the hottest.
  covers: [AC2]
```
