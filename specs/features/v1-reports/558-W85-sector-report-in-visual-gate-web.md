---
issue: 558
story: W85
title: "The visual gate sees the report of a sector"
platform: web
status: pending
depends_on: []
touches: [web/src/features/reports, web/src/components/templates, web/e2e/visual]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W85 · The visual gate sees the report of a sector (Web)

Read `web/CLAUDE.md` first. This handoff is complete on its own.

#109 found that no baseline showed a sector in the Reports menu. #342 has since put two sectors into `ReportsPage.stories.tsx`, so the baselines of `General` and `WardScope` list them. Still missing: the page of a sector itself, with its entry marked in the menu. This story adds it and closes #109: write `Closes #109` in the PR.

## Outcome
Pod, ward and sector report each have a baseline.

## Acceptance criteria
- [ ] AC1 Storybook has a story for the report of a sector. The menu is open, lists the ward and both sectors, and marks the sector.
- [ ] AC2 It has a baseline in light and in dark, and no other baseline changes.
- [ ] AC3 Lint, typecheck, tests, build and the visual gate pass.

## Contract
None.

## Steps
1. `web/src/features/reports/ReportsPage.stories.tsx`: a story `SectorScope`, as `WardScope`, at `/reports/sector/550e8400-e29b-41d4-a716-446655440001`. The two sectors stay in one place in the file.
2. `web/src/components/templates/DashboardLayout.stories.tsx`: look whether its stories show the Reports menu open. If none does, change nothing and say so; the page's stories draw the same `Sidebar`.
3. Push, take the two images from the CI report as `web/CLAUDE.md` says, and commit them. Look at both before you commit: the title is `Ward 42 - Northcliff`.

## Do not
- Do not change `ReportsPage.tsx`, `Sidebar.tsx` or the shared mock answers. Other baselines would move.
- Do not render the images on the laptop. It has other fonts.
- Do not set the label `design-approved` yourself. The design reviewer does, after a look at the images.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/check-story-screenshots.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
