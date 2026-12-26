---
issue: 590
story: W94
title: "The issue page points to a likely duplicate beside the merge button"
platform: web
status: pending
depends_on: [587, 542]
touches: [web/src/features/issues, web/src/locales, design/registry/web.md, scripts/console/smoke.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W94 · The issue page points to a likely duplicate beside the merge button (Web)

Read `domain/README.md`, `domain/ai-helper.md`, `domain/issue.md` (Merging a duplicate) and `web/CLAUDE.md` first. This handoff is complete on its own.

W75 (#542) brings `MergeButton`, with a place beside it, and `MergeDialog`, which never chooses for the administrator. The hint comes with the issue through W91 (#587).

## Outcome
The hint saves the search, and the decision stays with a person.

## Acceptance criteria
- [ ] AC1 When the issue has a hint, the page says beside the merge button that it may be the same fault as an issue so many metres away. Without a hint there is nothing.
- [ ] AC2 The hint leads to the other issue, and it opens the merge dialog with that issue compared side by side. The merge still needs the confirmation of the dialog.
- [ ] AC3 Opened by its own button, the dialog behaves as before: nothing is chosen.
- [ ] AC4 When the other issue was merged or finished in the meantime, the dialog says so in the words that it has already.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-ai-helpers/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the issue page with the hint beside the merge button, on a wide and a narrow window; the merge dialog as the hint opens it. It continues the canvas of W75 (#542).

## Contract
`duplicateHint` of W91 (#587). The merge itself through `useMergeIssue` of W71 (#538).

## Steps
1. `web/src/features/issues/components/DuplicateHint.tsx` (new): takes the hint and two callbacks, fetches nothing. Test: distance 0, 12 and 50 metres, both actions, and the keyboard. Stories.
2. `web/src/features/issues/components/MergeDialog.tsx`: an optional `initialMainIssueId`. When the candidates do not hold it, the dialog opens without a choice. Test: with it, without it, and with one that is gone.
3. `web/src/features/issues/components/MergeButton.tsx`: the hint in its place, only for an open issue. Test: `IssueDetailPage.test.tsx`, from the hint to the merged issue.
4. The texts under `issues.duplicateHint.*`, `design/registry/web.md`, the journey in `scripts/console/smoke.yaml`. Take the baselines from CI.

## Do not
- Do not merge with one click from the hint.
- Do not write that it is a duplicate. It may be the same fault.
- Do not add a button that hides a hint for good. It needs a table, and no exit asks for it.
- Do not show the hint in the list of issues.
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
  title: From the hint to one issue
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - "`python3 scripts/fake-ai.py --background --duplicate 2`"
    - Report a pothole with a picture as John Doe, as in E1 of W93.
    - Wait ten seconds, log in as the sector admin and open the new issue.
    - Click the hint, compare the two pictures, and confirm.
  expect: The hint names a distance in metres, the dialog shows both issues, and after confirming the older issue is on the page.
  covers: [AC1, AC2]
- id: E2
  title: The dialog's own button chooses nothing
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Report another pothole with a picture in the same way and open it.
    - Press Merge, and not the hint.
  expect: The dialog lists the issues close by and none of them is chosen.
  covers: [AC3]
- id: E3
  title: Too late
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Leave that issue open, and close the issue it hints at in a second tab.
    - Go back to the first tab, click the hint and confirm.
  expect: The dialog says why it cannot merge, and nothing changed.
  covers: [AC4]
```
