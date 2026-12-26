---
issue: 628
story: W108
title: "The page of one issue is the page of the direction"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/issues]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/VPFA73ZLXJuhxY6ym7uS8X"
design_artboards: [design/directions/signpost-web-issue-light.webp, design/directions/signpost-web-issue-dark.webp]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W108 · The page of one issue is the page of the direction (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

This is the second reference screen. W35 (#402), W75 (#542), W93 (#589) and W94 (#590) add the photo check, the merge, its reasons and the hint after this story, and W117 (#676) adds the checks on site. Their parts on the reference are not built here.

## Outcome
The page of an issue looks like the reference screen.

## Acceptance criteria
- [ ] AC1 The page opens with one card: the icon of the type on a large square, the sector, the type as the title (the `h1`), and the main button that opens the choice of its next state.
- [ ] AC2 Below it lies the road of W101 (#621), and then the photo beside a card "What we know" with the place, the small map, the heat, how many members reported it, the dates and the description.
- [ ] AC3 The dialog for the next state asks one question, and offers only the states that `domain/issue-state.md` allows. An issue without a next state shows no main button.
- [ ] AC4 On a narrow screen the cards lie under each other, in the order title, road, photo, facts.
- [ ] AC5 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise. Only the breadcrumb trail goes: "Back" and the rail lead to the same pages.
- [ ] AC6 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
No canvas: the page is one of the reference screens. Match `signpost-web-issue` in light and dark, without "Merge", "Photo looks right", "On site" and "Nearby": other stories bring them, or none does. Three things of today have no place on it: the small map and the description go into "What we know", and the button back stands before the main button.

The design reviewer looks first at `pages-routes--issue-detail` against `signpost-web-issue`, and compares them with `design/direction.md` and the pictures in `design_artboards`.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/issues/components/IssueDetailHeader.tsx`: one `MainCard`: a square of 66 in `secondaryContainer` with the icon of the type, the sector's name as second line when the page knows it, the type as title, the state as mark, the button back, and the main button last. A word that is wider than its place breaks (`overflow-wrap: anywhere`, `hyphens: auto`, `min-width: 0` on its box), and the letters do not get smaller. Between 600 and `md` the buttons go to the next line before a word breaks. Test: `IssueDetailHeader.test.tsx`.
2. `web/src/features/issues/components/IssueFacts.tsx` (new) in place of `IssueDetailsRow.tsx`, which goes with its test: a `dl` with the names in the second text colour. Test: `IssueFacts.test.tsx`: every fact of the old row, a missing address, a missing description.
3. `web/src/features/issues/components/PhotoCarousel.tsx`: the photo fills its card; the buttons are 48; an issue without a photo shows the empty state. Test: `PhotoCarousel.test.tsx`.
4. `web/src/features/issues/components/LocationMapPreview.tsx`: no own border and no text over the map; the words "Open the map" stand under it. Test: `LocationMapPreview.test.tsx`.
5. `web/src/features/issues/components/StateChangeModal.tsx`: the title is a question; the choices are at least 48 high with the marks of W100 (#620); the main button is last. Test: `StateChangeModal.test.tsx`.
6. `web/src/features/issues/IssueDetailPage.tsx`: `Breadcrumbs` goes; the order of the cards, in two columns from `md`; loading in the shape of the cards. Delete `IssueInfoCard.tsx`, which nobody uses.
7. `web/src/locales/{en,af,zu}/translation.json`, `issues.*`: the names of the facts and the question. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--issue-detail` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not draw the merge, the photo check, the hint or a before and after. They are not in this story.
- Do not write the rule for the next state again. Use what the dialog uses today.
- Do not show an id of a sector when its name is not there.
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
  title: The page beside its picture
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector admin and open an issue with a photo.
    - Hold the page beside the picture of Signpost.
    - Switch to dark, and look again.
  expect: Title card, road, photo and facts lie as on the picture, in both themes.
  covers: [AC1, AC2]
- id: E2
  title: The next state
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Open an issue that is reported.
    - Press the main button and confirm it.
    - Make the window as narrow as a phone.
  expect: The dialog asks one question, the road moves on by one stop, and on the narrow window the cards lie under each other.
  covers: [AC3, AC4, AC5]
```
