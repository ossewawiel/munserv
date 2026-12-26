---
issue: 632
story: W112
title: "The page of the administrators of a sector is one calm list"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/admin-management]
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

# W112 · The page of the administrators of a sector is one calm list (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

After this story, W61 (#505) takes the temporary password off the dialog that adds an administrator.

## Outcome
The page of the sector's administrators follows the look.

## Acceptance criteria
- [ ] AC1 Each row has the name in bold with the email as second line, the role, and the actions to edit and delete.
- [ ] AC2 The dialog to add an administrator is one card with its task as title. A deletion says what is lost.
- [ ] AC3 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC4 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: the table of W103 (#623) and the dialogs of W104 (#624).

The design reviewer looks first at `pages-routes--admin-management`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/admin-management/AdminManagementPage.tsx`: the role as plain text, not as a coloured chip; the `mobile` fields; the button to add is the only main button; "try again" calls `refetch` in place of loading the whole page anew.
2. `web/src/features/admin-management/components/CreateAdminDialog.tsx`: its two dialogs with a coloured title and plain MUI buttons use the shape of W104 (#624) and the atom `Button`. Test: `CreateAdminDialog.test.tsx` (new): add an administrator, a refusal by the server, close.
3. `web/src/features/admin-management/components/EditAdminDialog.tsx` and `DeleteAdminDialog.tsx`: task or question as title; what is lost in one sentence.
4. `web/src/locales/{en,af,zu}/translation.json`, `adminManagement.*`: sentence case, the question, what is lost.
5. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--admin-management` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not take the temporary password off the dialog. W61 (#505) does that.
- Do not share a dialog with `web/src/features/pod-chief` now. Both pages are being built at the same time.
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
  title: The list of administrators
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/admin-management
  steps:
    - Log in as the sector chief and open Admin Management.
    - Make the window as narrow as a phone.
  expect: Each administrator shows name, email, role and two actions, also on the narrow window.
  covers: [AC1, AC3]
- id: E2
  title: Adding and deleting
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/admin-management
  steps:
    - Press the button to add, look, and cancel.
    - Press delete on a row, look, and cancel.
  expect: Each dialog has a dark title on a plain card, and the deletion says what is lost.
  covers: [AC2, AC3]
```
