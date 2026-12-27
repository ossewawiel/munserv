---
issue: 635
story: W115
title: "The settings of a sector say what each one does"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/sector-settings, web/src/App.tsx, web/src/features/placeholder]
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

# W115 · The settings of a sector say what each one does (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

No later story of v1 builds the settings of a sector anew. The page of a ward's settings is only a note today, in English only.

## Outcome
Both pages of settings for an area follow the look.

## Acceptance criteria
- [ ] AC1 The settings lie in three cards. Each setting has a name, one sentence on what it does, and its field.
- [ ] AC2 One main button saves. After saving, a message says so, and a mistake stands inside the card where it belongs.
- [ ] AC3 The page for the settings of a ward says in English, Afrikaans and isiZulu that it comes later, with the icon and shape of an empty page.
- [ ] AC4 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise.
- [ ] AC5 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas. This page is made only of parts that the kit has dressed, and their order stays. The rules in `design/direction.md` settle the rest: cards with one title each, one main button, and the empty state of W104 (#624).

The design reviewer looks first at `pages-routes--settings-sector`, `pages-routes--settings-ward`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/sector-settings/SectorSettingsPage.tsx`, 419 lines: move the three cards to `components/VerificationSettingsCard.tsx`, `IssueLifecycleCard.tsx` and `GroundAdminManagementCard.tsx`, each a `MainCard`. The page keeps the data and the button. The two small notes at 12 become second lines.
2. Same file: the messages about success go through `useFeedback`; loading shows three grey cards.
3. Test: `SectorSettingsPage.test.tsx` (new): it shows what the server has, sends only what was changed as today, and shows a refusal.
4. The page of a ward's settings: `PlaceholderPage` is in `App.tsx`, or in `web/src/features/placeholder/` after W37 (#474). It uses `EmptyState` with `t('common.comingSoon')` and a title from `t`.
5. `web/src/locales/{en,af,zu}/translation.json`, `sectorSettings.*` and `nav.*`. The sentence of AC1 for the two modes tells what each choice does since B128 (#673): all but one ask every ground admin, and the first answer counts; with "Admin assigns Ground Admin" nobody is asked until an administrator chooses. The label `modeOptions.nearestAuto` becomes "Nearest first (asks everyone for now)", because the server does not look for the nearest.
6. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--settings-sector`, `pages-routes--settings-ward` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not build the settings of a ward.
- Do not change a limit, a default or a value that is sent.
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
  title: Changing a setting of a sector
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/sector
  steps:
    - Log in as the sector chief and open Sector Settings.
    - Change one setting and save.
    - Change it back and save.
  expect: Three cards explain each setting in one sentence, and a message says that it is saved.
  covers: [AC1, AC2, AC4]
- id: E2
  title: The settings of a ward come later
  as: ward_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/ward
  steps:
    - Log in as the ward chief and open the address of this check.
  expect: One card says that this page comes later.
  covers: [AC3]
```
