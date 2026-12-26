---
issue: 542
story: W75
title: "A sector admin merges a duplicate on the issue page"
platform: web
status: pending
depends_on: [543, 538, 628]
touches: [web/src/features/issues, web/src/locales, design/registry/web.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC7]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W75 · A sector admin merges a duplicate on the issue page (Web)

Read `domain/README.md`, `domain/issue.md` (Merging a duplicate) and `web/CLAUDE.md` first. This handoff is complete on its own.

It uses `useMainIssueCandidates`, `useMergeIssue` and `toMergeProblem` of W71 (#538). M11 will show a hint about likely duplicates next to the same button, so keep the button a component of its own.

## Outcome
A duplicate is gone in three clicks, and the main issue is hotter.

## Acceptance criteria
- [ ] AC1 On an open issue the page offers to merge it into another one. On an issue that is not open it does not.
- [ ] AC2 The dialog lists the open issues nearby, the nearest first, with picture, type, state, heat, date and distance. When there are none, it says so.
- [ ] AC3 Before the merge the dialog shows both issues side by side, says which one stays, that the member of the other one will follow the main issue, and that the merge cannot be undone. It works only after a choice.
- [ ] AC4 After the merge the page shows the main issue with its new count and heat.
- [ ] AC5 When the server refuses, the dialog stays open and says why in plain words.
- [ ] AC6 The main issue lists its merged reports with date and text. Opening the address of a merged report leads to the main issue and says that the report was merged into it.
- [ ] AC7 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-dashboards/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the issue page with the button; the dialog with several candidates, with none, with a choice (both issues side by side), while it works, and with each refusal; the main issue with one and with six merged reports; the notice after the address of a merged report. Leave a place beside the button for the duplicate hint of M11.

## Contract
Through W71 (#538). The problems are `already_merged`, `main_is_merged`, `other_sector`, `not_open`, `not_allowed`, `not_found` and `unknown`. `GET /issues/{id}` of a merged report answers with the main issue, so the `id` in the answer differs from the one in the address.

## Steps
1. `web/src/features/issues/components/MergeButton.tsx` (new): the button and the state of the dialog, shown for an open issue. Test: each of the seven states.
2. `web/src/features/issues/components/MergeDialog.tsx` (new), with the list and the comparison. It takes the candidates and the problem as props and fetches nothing. Test: no candidates, a choice, no choice, while it works, each problem. Stories for the same.
3. `web/src/features/issues/components/MergedReports.tsx` (new): the list of `mergedReports`, absent when there is none, and a report without a text. Test and story.
4. `web/src/features/issues/IssueDetailPage.tsx`: the three components. After a success go to the main issue. When the answer's `id` differs from the address, replace the address and show the notice of AC6. Test: `IssueDetailPage.test.tsx` (new, unless W35 (#402) made it): the merge from click to new heat, a refusal, a merged address.
5. `web/src/locales/{en,af,zu}/translation.json` under `issues.merge.*`; `design/registry/web.md`; a journey in `scripts/console/smoke.yaml` that merges the duplicate of the demo data. Take the baselines from CI.

## Do not
- Do not say "link", "close as duplicate" or "parent". The words are merge, main issue and merged report.
- Do not choose the main issue for the administrator, and do not preselect the nearest.
- Do not offer an undo, and do not promise one.
- Do not show who reported either of the two in the dialog. It is not needed for the choice.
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
  title: The sector admin merges Thandi's report
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Log in as the sector admin and note the heat of the pothole at 45 Beyers Naude Drive.
    - Open the other pothole at that place and press Merge.
    - Choose the pothole at 45 Beyers Naude Drive, read the text, and confirm.
  expect: The dialog says that it cannot be undone, and then the main issue shows with 5 more heat, one more report and the merged report below.
  covers: [AC1, AC2, AC3, AC4, AC6]
- id: E2
  title: A merge that somebody else made first is explained
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Open the illegal dumping issue in two browser tabs, and open the merge dialog in both.
    - In the first tab merge it into the water leak on Doreen Road.
    - In the second tab merge it into the street light.
  expect: The second tab keeps the dialog open and says that the report was already merged.
  covers: [AC5]
- id: E3
  title: A finished issue cannot be merged
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues/550e8400-e29b-41d4-a716-446655440104
  steps:
    - Log in as the pod admin and open the address above, a fixed issue.
  expect: The page has no Merge button.
  covers: [AC1]
```
