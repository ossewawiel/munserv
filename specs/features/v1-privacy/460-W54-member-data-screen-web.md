---
issue: 460
story: W54
title: "Administrators export or erase a member on the members page"
platform: web
status: pending
depends_on: [453, 455, 457, 630]
touches: [web/src/features/members, web/src/features/privacy, web/src/locales, design/registry/web.md, scripts/console/smoke.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W54 · Administrators export or erase a member on the members page (Web)

Read `domain/README.md`, `domain/personal-data.md` and `domain/member.md` first. This handoff is complete on its own.

It uses `useExportMember`, `useEraseMember`, `toMemberDataProblem` and `saveFile` of W52 (#457).

## Outcome
An administrator can answer a member who asks for their data, or asks to be erased, without a developer.

## Acceptance criteria
- [ ] AC1 For an `active` or `suspended` member, a ground admin included, the page offers export and erase. For a waiting registration it offers neither.
- [ ] AC2 Export downloads the ZIP file. While it runs, the action shows it and cannot be started twice.
- [ ] AC3 Erase opens a dialog that says what goes and what stays, and that it cannot be undone. The button works only when the typed name is the member's name.
- [ ] AC4 After an erasure the member is gone from the list, and a message says that it is done without repeating the name.
- [ ] AC5 When the server refuses, the page says why in plain words, and the dialog stays open.
- [ ] AC6 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-privacy/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the two actions for an active and for a suspended member; the erase dialog with an empty, a wrong and the right name, while it works, and with each refusal of the server; an export while it works and when it fails. A ground admin already has actions of their own in that column: the artboard decides where the new ones go.

## Contract
Through W52 (#457). The server compares the name without regard to capitals and extra spaces; the dialog does the same. A `403` can mean another area; the page then says that this member is not in the administrator's area.

## Steps
1. `web/src/features/members/components/EraseMemberDialog.tsx` (new), on `ConfirmDialog` with `variant="warning"`. It lists in short what `domain/personal-data.md` says: personal data goes, issues and photos stay without a name, no way back. `ConfirmDialog` gets a `confirmDisabled` prop when it has none. Test: `EraseMemberDialog.test.tsx`: empty, wrong, right, other capitals, and the button while it works.
2. `web/src/features/members/components/MemberActionsCell.tsx`: the two actions, by status, next to the ones that are there. Test: `MemberActionsCell.test.tsx`, one case for each status and for a ground admin.
3. `web/src/features/members/MembersPage.tsx`: the state of the dialog, the download with `saveFile`, and the problems as translated texts. Follow how the page handles the approval dialog. Test: `MembersPage.test.tsx`: a download saves the file under the server's name; an erased member leaves the list; each refusal shows its text and keeps the dialog.
4. `web/src/locales/{en,af,zu}/translation.json` under `members.export.*` and `members.erase.*`, stories for the dialog and the cell, and `design/registry/web.md`. `scripts/console/smoke.yaml`: a journey that exports a member. Take the baselines from CI.

## Do not
- Do not use the word "delete" for an erasure in one place and "reject" in another: `domain/personal-data.md` has the words.
- Do not offer the actions to a super user on a support grant. The server refuses them; hide them when `useAuth` says that a grant is active.
- Do not show the member's data on the page. The file is for the member.
- Do not add a bulk action.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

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
  title: An administrator downloads a member's data
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Log in as the sector admin and find John Doe in the list.
    - Export his data and open the file that comes down.
    - Set the filter to pending, and look at the actions of a waiting registration.
  expect: The file holds John's data and photos, and a waiting registration has no export and no erase.
  covers: [AC1, AC2]
- id: E2
  title: Erasing needs the member's name
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Find Thandi Nkosi and choose erase.
    - Read the dialog, and type a wrong name.
    - Type Thandi Nkosi and confirm.
  expect: The dialog says what stays, only the right name works, and Thandi is gone from the list.
  covers: [AC3, AC4]
- id: E3
  title: A refusal is explained
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open the erase dialog for Thandi Nkosi and type her name, but do not confirm.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''deleted'', deleted_at = now() where email = ''thandi.nkosi@example.com''"`'
    - Confirm the dialog.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''active'', deleted_at = null where email = ''thandi.nkosi@example.com''"`'
  expect: The dialog stays open and says in plain words that this member was already erased.
  covers: [AC5]
```
