---
issue: 636
story: W116
title: "Pod Settings are three clear cards"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/pod-settings, web/src/features/support-access]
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

# W116 · Pod Settings are three clear cards (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

Two folders in one story, because the page of the first shows the parts of the second, in the same picture. After this story, W49 (#438) puts a map in place of the card on boundaries, and W92 (#588) adds a card for the AI helpers.

## Outcome
Pod Settings follow the look.

## Acceptance criteria
- [ ] AC1 The page shows the name and logo, the boundaries and the support access as cards of their own, with one main button in each at most.
- [ ] AC2 The support access says in words whether somebody has access now, until when, and with which role. Its list is a table of the kit.
- [ ] AC3 The dialogs to give and to take back access ask one question each, and say what the other person can do or loses.
- [ ] AC4 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC5 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: cards, fields, the table of W103 (#623) and the dialogs of W104 (#624). The canvases of the first design for these parts settle which states exist, not how they look.

The design reviewer looks first at `pages-routes--settings-pod`, `features-podsettings-*`, `features-supportaccess-*`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/pod-settings/components/PodIdentitySection.tsx`, `PodLogoUpload.tsx` and `BoundaryPlaceholderCard.tsx`: `MainCard`; no own borders around the logo, which lies on a square of `tertiaryContainer`; notes at 14; the atom `Button` with `isLoading` in place of own spinners. Tests of the three stay green.
2. `web/src/features/pod-settings/PodSettingsPage.tsx`: gaps of 24. Test: `PodSettingsPage.test.tsx`.
3. `web/src/features/support-access/SupportAccessSection.tsx`: the two notes in one sentence with an icon; nothing in capitals. Test: `SupportAccessSection.test.tsx`.
4. `web/src/features/support-access/components/SupportGrantsTable.tsx`: the `mobile` fields; the status as icon and word. Test: `SupportGrantsTable.test.tsx`.
5. `web/src/features/support-access/components/GrantAccessDialog.tsx` and `RevokeGrantDialog.tsx`: the shape of W104 (#624), the question as title. Tests of both stay green.
6. `web/src/locales/{en,af,zu}/translation.json`, `podSettings.*` and `supportAccess.*`: the questions. The default words in the code go.
7. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--settings-pod`, `pages-podsettings-podsettingspage` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not draw a boundary. W49 (#438) does that.
- Do not let the browser count down what the server decides. The end of the access comes from the server, as today.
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
  title: The three cards
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - Log in as the pod chief and open Pod Settings.
    - Change the name of the pod and save. Change it back and save.
  expect: Name and logo, boundaries and support access lie in three cards, and saving says that it worked.
  covers: [AC1, AC4]
- id: E2
  title: Giving and taking back access
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - Give access to support, with a role and a reason.
    - Read what the page says about it.
    - Take the access back.
  expect: Each dialog asks one question, and the page says in words who has access and until when.
  covers: [AC2, AC3]
```
