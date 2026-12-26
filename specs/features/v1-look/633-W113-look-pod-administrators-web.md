---
issue: 633
story: W113
title: "The page of the pod's administrators is one calm list"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/pod-chief/PodAdministratorsPage.tsx, web/src/features/pod-chief/components]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-today-light.webp, design/directions/signpost-web-today-dark.webp, design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W113 · The page of the pod's administrators is one calm list (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The folder `pod-chief` also holds the dashboards of a ward and a sector, the figures of the pod chief and the banners for the set-up. W72 (#539), W74 (#541) and W48 (#437) build those anew, so this story leaves them alone. After it, W61 (#505) takes the temporary password off the dialog.

## Outcome
The page of the pod's administrators follows the look.

## Acceptance criteria
- [ ] AC1 Each row has the name in bold with the email as second line, the role, the area, and the actions to edit and delete.
- [ ] AC2 The filters say in words which ones are set.
- [ ] AC3 The dialog to add an administrator asks for the area only when the role needs one, as today, and shows a mistake under its field. A deletion says what is lost.
- [ ] AC4 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC5 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: the table and the panel of filters of W103 (#623), and the dialogs of W104 (#624).

The design reviewer looks first at `pages-routes--pod-administrators`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/pod-chief/PodAdministratorsPage.tsx`: the role as plain text; the `mobile` fields; one main button; "try again" calls `refetch`. Test: `PodAdministratorsPage.test.tsx`.
2. `web/src/features/pod-chief/components/PodAdministratorFilters.tsx`: in the panel of W103 (#623). Test: `PodAdministratorFilters.test.tsx`.
3. `web/src/features/pod-chief/components/CreatePodAdminDialog.tsx`: 385 lines with two dialogs. Move the part after success to `PodAdminCreated.tsx`, and use the shape of W104 (#624) and the atom `Button`. The two mistakes at 12 become the `helperText` of their field. Test: `CreatePodAdminDialog.test.tsx`.
4. `web/src/features/pod-chief/components/EditPodAdminDialog.tsx` and `DeletePodAdminDialog.tsx`: task or question as title, what is lost in one sentence.
5. `web/src/locales/{en,af,zu}/translation.json`, `podAdministrators.*`: sentence case, the question, what is lost.
6. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--pod-administrators` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not touch `PodChiefWidgets.tsx`, `WardWidgets.tsx`, `SectorWidgets.tsx`, `SetupBanner.tsx`, `SetupBanners.tsx` or the two dashboard pages.
- Do not share a dialog with `web/src/features/admin-management` now. Both pages are being built at the same time.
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
  title: The list and its filters
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as the pod chief and open Pod Administrators.
    - Filter by a role.
    - Make the window as narrow as a phone.
  expect: Each administrator shows name, email, role, area and two actions, and the page says which filter is set.
  covers: [AC1, AC2, AC4]
- id: E2
  title: Adding an administrator of a ward
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Press the button to add.
    - Choose the role of a ward administrator, then the one of a pod administrator.
    - Leave the email empty and send. Then cancel.
  expect: The question for the ward comes and goes with the role, and the mistake stands under its field.
  covers: [AC3, AC4]
```
