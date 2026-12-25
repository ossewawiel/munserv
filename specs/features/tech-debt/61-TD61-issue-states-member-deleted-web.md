---
issue: 61
story: TD61
title: "Portal shows reopened and closed issues and deleted members"
platform: web
status: completed
depends_on: []
touches: [design/tokens, web/src/theme, web/src/features/issues, web/src/features/auth, web/src/features/dashboard, web/src/components/molecules, web/src/locales, web/e2e/visual, mobile/lib/shared/theme/generated]
ui: false
user_facing: true
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-01"
files_changed:
  - design/tokens/color.tokens.json
  - web/src/theme/generated/tokens.ts
  - mobile/lib/shared/theme/generated/tokens.dart
  - web/src/theme/types.ts
  - web/src/theme/index.ts
  - web/src/features/issues/types.ts
  - web/src/features/auth/types.ts
  - web/src/locales/en/translation.json
  - web/src/locales/af/translation.json
  - web/src/locales/zu/translation.json
  - web/src/components/molecules/IssueStateBadge.tsx
  - web/src/components/molecules/IssueStateBadge.stories.tsx
  - web/src/components/molecules/MemberStatusBadge.tsx
  - web/src/components/molecules/MemberStatusBadge.stories.tsx
  - web/src/features/dashboard/types.ts
  - web/src/features/dashboard/components/IssuesByStateChart.tsx
  - web/src/features/issues/components/IssueFilters.tsx
  - web/src/features/issues/components/StateChangeModal.tsx
tests_added:
  - web/src/components/molecules/IssueStateBadge.test.tsx
  - web/src/components/molecules/MemberStatusBadge.test.tsx
  - web/src/features/dashboard/components/IssuesByStateChart.test.tsx
  - web/src/features/issues/components/IssueFilters.test.tsx
  - web/src/features/issues/components/StateChangeModal.test.tsx
---

# TD61 · Portal shows reopened and closed issues and deleted members (Web)

Read `domain/README.md`, `domain/issue-state.md` and `domain/member.md` first. This handoff is complete on its own. Title `fix(web): issue states and member statuses match the domain (#61)`; the PR body says `Plan step: none` and `Refs #61`.

## Outcome
Administrators see `reopened` and `closed` issues and `deleted` members with a proper label, badge, filter option and dashboard row instead of a raw key or a missing count.

## Acceptance criteria
- [ ] AC1: Web and mobile enums match `domain/language.yaml`; `scripts/validate-domain-language.py` passes with platform checks enabled

Source of truth: the backend Kotlin enums, mirrored in `domain/language.yaml`; web conforms. This story delivers the web half of AC1; the mobile handoff removes `drift_issue: 61` and closes the issue. No `depends_on`: the backend already emits `reopened`, `closed` and `deleted`, and the validator still warns (not errors) while `drift_issue` is set.

## Visual (ui stories only)
None. Existing badge, chart and filter components gain values; no layout changes.

## Contract
No change. Values the backend already sends: issue `state` in `IssueSummaryResponse` / `IssueDetailResponse` (any of `reported, confirmed, in_progress, fixed, rejected, reopened, closed`); `byState` in the sector dashboard is a `{ string: integer }` map holding only states with issues; `listMembers` `status` enum `[ "pending_approval", "active", "suspended", "deleted" ]`. `UpdateIssueStateRequest.state` accepts `reported|confirmed|in_progress|fixed|rejected|reopened`, not `closed`.

## Steps
1. `design/tokens/color.tokens.json`: add `semantic.issueState.closed` (`$type` color, `$value` `#607D8B`, blue grey) after `reopened`, then `pnpm --dir design build`; this rewrites `web/src/theme/generated/tokens.ts` and `mobile/lib/shared/theme/generated/tokens.dart` (commit both; mobile uses the token in its #61 story). Test: `pnpm --dir design check`.
2. `web/src/theme/types.ts`: delete the duplicate `IssueState` union; drop `IssueState` from the type re-export in `web/src/theme/index.ts`. `features/issues/types.ts` is the only definition (the validator reads the first `export type IssueState` it finds).
3. `web/src/features/issues/types.ts`: `IssueState` becomes `'reported' | 'confirmed' | 'in_progress' | 'fixed' | 'rejected' | 'reopened' | 'closed'`, kept as a literal union (the validator cannot read an `as const` array form). Delete `ISSUE_STATE_LABELS` and `ISSUE_TYPE_LABELS`: nothing imports them, labels come from i18n.
4. `web/src/features/auth/types.ts`: `MemberStatus` adds `'deleted'`; delete `MEMBER_STATUS_LABELS` (unused) and the "MVP" line of its JSDoc.
5. `web/src/locales/{en,af,zu}/translation.json`: add `issues.states.reopened` / `closed` and `members.statuses.deleted`: en `Reopened` / `Closed` / `Deleted`; af `Heropen` / `Gesluit` / `Geskrap`; zu `Kuvulwe Kabusha` / `Kuvaliwe` / `Kususiwe`.
6. `web/src/components/molecules/IssueStateBadge.tsx`: `reopened: 'warning'`, `closed: 'default'`. Add `Reopened` and `Closed` stories to `IssueStateBadge.stories.tsx`. Test: `IssueStateBadge.test.tsx` (new) `should show Reopened when state is reopened`, `should show Closed when state is closed`.
7. `web/src/components/molecules/MemberStatusBadge.tsx`: `deleted: 'default'`; add a `Deleted` story. Test: `MemberStatusBadge.test.tsx` (new) `should show Deleted when status is deleted`.
8. `web/src/features/dashboard/types.ts` and `components/IssuesByStateChart.tsx`: `byState` becomes `Partial<Record<IssueState, number>>` (the backend omits empty states); `STATES_ORDER` lists all seven in the Kotlin order (`reported, confirmed, in_progress, fixed, rejected, reopened, closed`). Test: `IssuesByStateChart.test.tsx` (new) `should list reopened and closed counts`.
9. `web/src/features/issues/components/IssueFilters.tsx`: `STATES` lists all seven. Test: `IssueFilters.test.tsx` (new) `should offer reopened and closed when the state filter opens` (open it with `userEvent`).
10. `web/src/features/issues/components/StateChangeModal.tsx`: add `'reopened'` to `STATES`, not `'closed'` (the PATCH refuses it). Test: `StateChangeModal.test.tsx` (new) `should offer reopened but not closed`.
11. Visual baselines: the tokens story changes and three badge stories are new. Commit the PNGs under `web/e2e/visual/__screenshots__/` from CI's `visual-web-report` artifact (web card, Tests); the PR then needs the `design-approved` label from the owner.

## Do not
- Do not add `closed` to the state-change modal or a "Deleted" tab to the Members page.
- Do not change `IssueType`; web already matches the backend.
- Do not touch the backend, mobile code other than the generated tokens file, `domain/language.yaml` or `.claude/`.
- Do not write literal colours in components; `closed` gets its colour only through the token.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/validate-domain-language.py
test -z "$(python3 scripts/validate-domain-language.py | grep 'WARN .*: web ')"
pnpm --dir design check
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Dashboard counts reopened and closed issues
  as: sector_admin
  auto: true
  services: [db, backend, web]
  url: http://localhost:3000/
  page: {expect_text: [Reopened, Closed]}
  steps:
    - Log in as the sector admin.
    - Look at the Issues by State card.
  expect: The card has a Reopened row and a Closed row next to the other five states.
  covers: [AC1]
- id: E2
  title: A reopened issue shows its badge and the filter offers the new states
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"UPDATE issues SET state = 'reopened' WHERE id = '550e8400-e29b-41d4-a716-446655440101'\"`"
    - Log in as the sector admin and open Issues.
    - Open the state filter.
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"UPDATE issues SET state = 'confirmed' WHERE id = '550e8400-e29b-41d4-a716-446655440101'\"`"
  expect: One issue shows a Reopened badge, and the filter lists Reopened and Closed.
  covers: [AC1]
- id: E3
  title: A deleted member shows as Deleted
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"UPDATE members SET status = 'deleted' WHERE id = '550e8400-e29b-41d4-a716-446655440010'\"`"
    - Log in as the sector admin and open Members.
    - Choose All Members.
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"UPDATE members SET status = 'active' WHERE id = '550e8400-e29b-41d4-a716-446655440010'\"`"
  expect: John Doe's status badge reads Deleted, not a raw text key.
  covers: [AC1]
```
