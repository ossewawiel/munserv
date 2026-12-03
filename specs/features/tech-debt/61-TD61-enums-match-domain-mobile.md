---
issue: 61
story: TD61
title: "App reads every issue state and member status, and stops offering road damage"
platform: mobile
status: completed
depends_on: [61-TD61-drop-legacy-enum-values-backend, 61-TD61-issue-states-member-deleted-web]
touches: [mobile/lib/shared/models, mobile/lib/shared/theme, mobile/lib/features/issues, mobile/test, mobile/widgetbook, infrastructure/mock-api, domain]
ui: false
user_facing: true
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-01"
files_changed: [mobile/lib/shared/models/issue_state.dart, mobile/lib/shared/models/issue_type.dart, mobile/lib/shared/models/member.dart, mobile/lib/shared/theme/colors.dart, mobile/lib/shared/theme/issue_type_icons.dart, mobile/lib/features/issues/data/issue_api.dart, mobile/lib/features/issues/presentation/widgets/issue_state_badge.dart, mobile/widgetbook/use_cases, infrastructure/mock-api/server.js, domain/language.yaml, domain/member.md, domain/issue-state.md]
tests_added: [mobile/test/shared/models/issue_state_test.dart, mobile/test/shared/models/member_test.dart, mobile/test/features/issues/domain/state_history_test.dart, mobile/test/features/issues/presentation/widgets/issue_state_badge_test.dart]
---

# TD61 · App reads every issue state and member status, and stops offering road damage (Mobile)

Read `domain/README.md`, `domain/issue-state.md`, `domain/issue-type.md` and `domain/member.md` first. This handoff is complete on its own. Start only after both other #61 handoffs are merged. Title `fix(mobile): issue states, types and member statuses match the domain (#61)`; the PR body says `Plan step: none` and `Closes #61`.

## Outcome
A member can open an issue that was reopened or closed (today its history fails to decode), filters by those states, and no longer sees a Road Damage type the server refuses.

## Acceptance criteria
- [ ] AC1: Web and mobile enums match `domain/language.yaml`; `scripts/validate-domain-language.py` passes with platform checks enabled
- [ ] AC2: Decide (ADR or note in domain file) whether `graffiti` and `road_damage` are real issue types; add to all platforms or remove from DB/mobile

Source of truth: the backend Kotlin enums, mirrored in `domain/language.yaml`; mobile conforms. Decided by the owner: `road_damage` is not an issue type (the backend story recorded it in `domain/issue-type.md`). Why `depends_on`: this story removes `drift_issue: 61`, which turns every remaining mismatch into a validator error, so the database (backend story) and web must already conform; it also uses the `closed` colour token the web story adds.

## Visual (ui stories only)
None. Existing badge, filter sheet and type picker gain or lose values; no layout changes.

## Contract
No change. The backend sends issue `state` as one of `reported, confirmed, in_progress, fixed, rejected, reopened, closed` (also in `stateHistory[].state`), accepts `CreateIssueRequest.type` only as `pothole, water_leak, street_light, traffic_light, sewage_leak, illegal_dumping, other`, and member `status` as `pending_approval, active, suspended, deleted`.

## Steps
1. `mobile/lib/shared/models/issue_state.dart`: add `reopened` and `closed` (enum order as Kotlin: reported, confirmed, inProgress, fixed, rejected, reopened, closed) to every switch: `fromString`, `toApiString`, `displayName` (`Reopened`, `Closed`), `allowedTransitions` as Kotlin (`fixed => {reopened, closed}`, `reopened => {confirmed}`, `closed => {}`). Test: `mobile/test/shared/models/issue_state_test.dart` (new) `fromString parses reopened and closed`, `allowedTransitions match the backend`.
2. `mobile/lib/shared/models/issue_type.dart`: delete `roadDamage` from the enum and all three switches; `'road_damage'` now falls to `other`. In `mobile/lib/features/issues/data/issue_api.dart` delete both `road_damage` arms. Test: `mobile/test/features/issues/data/issue_api_test.dart` keeps passing.
3. `mobile/lib/shared/models/member.dart`: annotate `MemberStatus` with `@JsonEnum(fieldRename: FieldRename.snake)`; values `pendingApproval, active, suspended, deleted`; `displayName` `Pending Approval` / `Active` / `Suspended` / `Deleted`; delete the "MVP" doc line. Test: `mobile/test/shared/models/member_test.dart` (new) `fromJson reads pending_approval`, `fromJson reads deleted`.
4. `mobile/lib/shared/theme/colors.dart`: `IssueStateColors.closed = TokensSemanticIssueState.closed` and a `'closed'` arm in `fromState`. In `mobile/lib/features/issues/presentation/widgets/issue_state_badge.dart` add the `reopened` and `closed` arms to `_getColor`. Test: `issue_state_badge_test.dart` already loops `IssueState.values`; add `shows Closed for closed`.
5. `mobile/lib/shared/theme/issue_type_icons.dart`: delete the `roadDamage` entry. Test: `mobile/test/shared/theme/issue_type_icons_test.dart`: delete `roadDamage has correct configuration`.
6. `mobile/widgetbook/use_cases/issue_type_icon.dart`: delete the `Road damage` use-case. `mobile/widgetbook/use_cases/design_tokens.dart`: add `'closed': TokensSemanticIssueState.closed` to the Issue state row.
7. `mobile/test/features/issues/domain/state_history_test.dart`: add `IssueDetail fromJson reads reopened and closed history entries` (fails before step 1).
8. Regenerate: `dart run build_runner build --delete-conflicting-outputs` (rewrites `member.g.dart`, `issue.g.dart`, `state_history.g.dart`, `issue_filter.g.dart`, `report_issue_request.g.dart`, `widgetbook/main.directories.g.dart`).
9. Goldens: `rm mobile/test/goldens/goldens/issue_type_icon_roadDamage_dark.png mobile/test/goldens/goldens/issue_type_icon_roadDamage_light.png`, then `git add` them. No other golden may change. The PR then needs the `design-approved` label from the owner.
10. `infrastructure/mock-api/server.js` line 180: change the comment's `'pending'` to `'pending_approval'`.
11. `domain/language.yaml`: delete the three `drift_issue: 61` lines (member, issue-state, issue-type). Delete the "Known drift" lines in `domain/member.md` and `domain/issue-state.md`. Test: Done when.

## Do not
- Do not keep `roadDamage` behind a deprecation or map it to `pothole`; delete it.
- Do not write a generator for these enums (plan step S24 does that later); these are hand fixes.
- Do not add a literal colour for `closed`; use the token.
- Do not touch backend, web, `domain/issue-type.md` or `.claude/`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/validate-domain-language.py | grep -q '0 errors, 0 warnings'
test -z "$(grep -rn 'roadDamage\|road_damage' mobile/lib mobile/test mobile/widgetbook)"
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test && flutter build apk --debug
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Reporting no longer offers Road Damage
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Log in as the member.
    - Start a new report.
    - Look at the list of issue types.
  expect: The types are Pothole, Water Leak, Sewage Leak, Traffic Light, Street Light, Illegal Dumping and Other, with no Road Damage.
  covers: [AC2]
- id: E2
  title: A reopened issue opens with its history
  as: member
  services: [db, backend, mobile]
  url: IssueDetailPage
  steps:
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"UPDATE issues SET state = 'reopened' WHERE id = '550e8400-e29b-41d4-a716-446655440101'; INSERT INTO issue_state_history (id, issue_id, state) VALUES ('550e8400-e29b-41d4-a716-446655440199', '550e8400-e29b-41d4-a716-446655440101', 'reopened')\"`"
    - Log in as the member and open My Reports.
    - Open the issue marked Reopened.
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"DELETE FROM issue_state_history WHERE id = '550e8400-e29b-41d4-a716-446655440199'; UPDATE issues SET state = 'confirmed' WHERE id = '550e8400-e29b-41d4-a716-446655440101'\"`"
  expect: The issue opens without an error and shows a Reopened badge and a Reopened entry in its history.
  covers: [AC1]
- id: E3
  title: The state filter offers Reopened and Closed
  as: member
  services: [db, backend, mobile]
  url: IssueListPage
  steps:
    - Log in as the member and open the issue list.
    - Open the state filter.
  expect: The choices include Reopened and Closed.
  covers: [AC1]
- id: E4
  title: All platforms agree with the domain language
  as: none
  services: [db]
  url: ReportIssuePage
  steps:
    - "`python3 scripts/validate-domain-language.py`"
  expect: The last line reports 0 errors and 0 warnings.
  covers: [AC1, AC2]
```
