---
issue: 630
story: W110
title: "The members page shows who waits first"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/members]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W110 · The members page shows who waits first (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The page has more actions than any other list. After this story, W54 (#460) and W63 (#507) add export, erasure, suspending and reinstating to it, so leave room for a longer row of actions.

## Outcome
The members page follows the look, with room for the actions that come.

## Acceptance criteria
- [ ] AC1 Each row has the name in bold with the email as second line, the status as mark, whether the member is a ground admin, the number of reports, and the actions.
- [ ] AC2 The actions of a row keep their order, each has a name that a screen reader says, and the one that approves is easy to tell from the one that refuses without colour.
- [ ] AC3 On a narrow screen each member is a row of a list, and every action can be reached.
- [ ] AC4 The dialogs to approve, refuse, invite and manage ask one question each. A refusal and a removal say what is lost.
- [ ] AC5 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC6 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-look/`. The table follows the artboards of W103 (#623). Needed, in light and dark: the table with one member of each kind; the actions of a row, today's and the four that W54 (#460) and W63 (#507) add; the same on a phone; the dialog to approve and the one to refuse. Two points from the review of the kit (PR #655): "No Members" above "No pending registrations to review" is untrue for a sector that has members, and on a phone the closed choice "Show" hides how many members wait.

The design reviewer looks first at `pages-routes--members`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/members/components/MemberNameCell.tsx` and `MembersTable.tsx`: name and second line, the marks, the `mobile` fields. Own sizes of letters go. Test: `MembersTable.test.tsx`.
2. `web/src/features/members/components/MemberActionsCell.tsx`: as the artboard, with `ActionIconButton` at 48. Test: `MemberActionsCell.test.tsx` stays green: same actions for the same member.
3. `web/src/features/members/components/MemberApprovalDialog.tsx`: the question as title. Test: `MemberApprovalDialog.test.tsx`.
4. `web/src/features/members/MembersPage.tsx`: tabs, search and filters come from the card. The dialogs of ground admins live in `web/src/features/ground-admins` and belong to W111 (#631).
5. `web/src/locales/{en,af,zu}/translation.json`, `members.*`: the questions, and what a refusal means.
6. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--members` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not build export, erasure or suspending. W54 (#460) and W63 (#507) do that.
- Do not add or take away an action, a column or a field.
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
  title: Who waits
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Log in as the sector admin and open Members.
    - Press the button to approve on a member who waits.
    - Cancel.
  expect: Each member shows name, email, status and actions, and the dialog asks one question.
  covers: [AC1, AC2, AC4, AC5]
- id: E2
  title: The members on a phone
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Make the window as narrow as a phone.
    - Find the actions of a ground admin.
  expect: Each member is a row of a list, and all actions can be reached.
  covers: [AC3]
```
