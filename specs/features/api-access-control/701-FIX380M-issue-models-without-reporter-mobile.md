---
issue: 701
story: FIX380M
title: "The app opens an issue whose response holds no reporter id"
platform: mobile
status: completed
depends_on: []
touches: [mobile/lib/shared/models, mobile/lib/features/issues/domain]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - mobile/lib/features/issues/domain/state_history.dart
  - mobile/lib/features/issues/domain/state_history.freezed.dart
  - mobile/lib/features/issues/domain/state_history.g.dart
  - mobile/lib/shared/models/issue.dart
  - mobile/lib/shared/models/issue.freezed.dart
  - mobile/lib/shared/models/issue.g.dart
  - mobile/test/features/issues/data/issue_api_test.dart
  - mobile/test/features/issues/data/issue_repository_test.dart
  - mobile/test/features/issues/domain/paginated_issues_test.dart
  - mobile/test/features/issues/domain/state_history_test.dart
  - mobile/test/features/issues/providers/issue_providers_test.dart
  - mobile/test/goldens/fixtures.dart
tests_added:
  - "mobile/test/features/issues/domain/state_history_test.dart: IssueDetail parses a response without reporterId"
  - "mobile/test/features/issues/data/issue_api_test.dart: getIssueFull parses a response without reporterId"
---

# #701 · The app opens an issue whose response holds no reporter id (Mobile)

Read `domain/README.md` and `domain/issue.md` first. This handoff is complete on its own. The evidence is in `379-sector-scope-reporter-and-inbox-investigation.md`; read it only if a step surprises you.

This is the phone half of #380, with its own issue so the factory can pick it up. It must merge **before** the backend half, FIX380B, stops sending `reporterId` to members. Write `Closes #701` and `Refs #380` in the PR body.

## Outcome
The issue detail and verify screens work whether or not the backend sends `reporterId`; today a response without it fails to parse and the member sees an error.

## Acceptance criteria
- [ ] AC1 `IssueDetail.fromJson` and `Issue.fromJson` parse a response without `reporterId`, and a response that still has it.
- [ ] AC2 No model, provider or widget in `mobile/lib` holds the reporter's id.
- [ ] AC3 No golden image changes.

## Contract
`GET /issues/{id}` returns `IssueDetailResponse`. After FIX380B, `reporterId` is absent for a member. The backend leaves out null fields, so the key is missing, not null. All other fields stay.

The app never reads the field. "My reports" comes from `GET /issues/mine`, and `reportIssue` reads only `id`, `type`, `state`, `heat` and `createdAt` from the create response. So the field goes away; it does not become nullable.

## Steps
Write step 1 first and see both new tests fail with a type error on `reporterId`.
1. `mobile/test/features/issues/domain/state_history_test.dart`, group `IssueDetail`: add `` `parses a response without reporterId` ``. `mobile/test/features/issues/data/issue_api_test.dart`, group `getIssueFull`: add `` `parses a response without reporterId` `` through `getIssueFull`. Leave `reporterId` in the other JSON fixtures of these two files: they prove that an older backend still works.
2. `mobile/lib/features/issues/domain/state_history.dart`, `IssueDetail`: delete `required String reporterId`.
3. `mobile/lib/shared/models/issue.dart`, `Issue`: delete `required String reporterId`.
4. Run `dart run build_runner build --delete-conflicting-outputs` and commit the four regenerated `*.freezed.dart` and `*.g.dart` files.
5. Delete the `reporterId:` constructor argument in `mobile/test/goldens/fixtures.dart`, `mobile/test/features/issues/data/issue_repository_test.dart`, `mobile/test/features/issues/domain/paginated_issues_test.dart` and `mobile/test/features/issues/providers/issue_providers_test.dart`.

## Do not
- Do not make the field nullable "in case". Nothing reads it, and `domain/issue.md` hides it from members.
- Do not add a "this is your report" marker. No screen has one today, and a new one needs a canvas.
- Do not change the backend, `openapi.json` or the mock API. FIX380B changes the contract.
- Do not refresh the goldens. A changed golden means something else changed.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
test -z "$(grep -rl reporterId lib)"
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
