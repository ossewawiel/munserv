---
issue: 631
story: W111
title: "The ground admins page shows how each one does"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/ground-admins]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W111 · The ground admins page shows how each one does (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The page also lends its dialogs to the members page, so the picture of an open dialog there may change too. No later story of v1 builds this page anew.

## Outcome
The ground admins page follows the look.

## Acceptance criteria
- [ ] AC1 Each row has the name in bold, the status as mark, and the share of requests that were answered as a bar with its number.
- [ ] AC2 The dialogs to invite, approve, put on hold and end a role ask one question each. What ends a role says what is lost.
- [ ] AC3 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC4 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: the table of W103 (#623), the dialogs of W104 (#624), icon and word for a status.

The design reviewer looks first at `pages-routes--ground-admins`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/ground-admins/GroundAdminsPage.tsx`: the status as icon and word: active CheckCircle, on hold PauseCircle, inactive RemoveCircle; the bar like `HeatIndicator`, with a name for a screen reader; the `mobile` fields; "try again" calls `refetch` in place of loading the whole page anew.
2. `web/src/features/ground-admins/components/InviteDialog.tsx`, `ApproveDialog.tsx`, `RevokeDialog.tsx` and `RevokeInviteDialog.tsx`: a question as title, no `Paper` or `Chip` with its own colour, the main button last with a verb. `RevokeDialog` has two steps: each step has one question. Tests: `InviteDialog.test.tsx`, `RevokeInviteDialog.test.tsx`; new `RevokeDialog.test.tsx` and `ApproveDialog.test.tsx`: each button calls what it called before.
3. `web/src/locales/{en,af,zu}/translation.json`, `groundAdmin.*`: the questions, and what is lost.
4. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--ground-admins` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not change when a ground admin counts as reliable.
- Do not touch `web/src/features/members`.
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
  title: How each ground admin does
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/ground-admins
  steps:
    - Log in as the sector admin and open Ground Admins.
    - Make the window as narrow as a phone.
  expect: Each one shows a name, a status with icon and word, and a bar with a number, also on the narrow window.
  covers: [AC1, AC3]
- id: E2
  title: Ending a role says what is lost
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/ground-admins
  steps:
    - Open the actions of a ground admin and choose to end the role.
    - Cancel.
  expect: One question shows, with a sentence on what is lost and a button named with a verb.
  covers: [AC2]
```
