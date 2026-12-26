---
issue: 560
story: W87
title: "The Summary tab shows twelve months of issues and members"
platform: web
status: pending
depends_on: [559, 473, 474, 624]
touches: [web/src/features/reports, web/src/locales, web/perf, design/registry/web.md]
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

# W87 · The Summary tab shows twelve months of issues and members (Web)

Read `domain/README.md`, `domain/area-report.md` and `web/CLAUDE.md` first. This handoff is complete on its own.

`ReportsPage.tsx` has the three tabs and always shows "No report data yet". This story fills the first tab and sets the frame for W88 (#561) and W89 (#562). W37 (#474) loads the page apart from the others, W36 (#473) brings `pnpm budgets`.

## Outcome
The first tab answers the question: do we keep up?

## Acceptance criteria
- [ ] AC1 The tab shows the last twelve months, the running one first and marked as not finished: opened, fixed, closed and rejected.
- [ ] AC2 It shows for each month what was open at its end, by state and by type.
- [ ] AC3 It shows for each month the members who joined, wait and were suspended. A month from before the record is visibly blank, with a sentence that says since when members are counted. It is never a 0.
- [ ] AC4 The page names the area. Loading, an error with Retry, an area outside the caller's own, an area that does not exist, and an area without any issue each have their own state.
- [ ] AC5 Months are written in the language of the user. All texts exist in English, Afrikaans and isiZulu.
- [ ] AC6 Opening the page asks for the open tab only. Its code is not in the download of the login page or the dashboard, no package is added, and the budgets hold for the report page too. Lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-reports/`. Draw it by `design/direction.md`. The build waits for an approved canvas. `design/canvases/pod-chief-mvp/ReportsMenuGeneral.dc.html` and `ReportsWardScope.dc.html` show the empty page of today, not the target. States needed: twelve full months; members blank for the first ten; a new pod with one month; an area without issues; loading; an error; not your area; does not exist. Show it at desktop, tablet and phone width, in light and dark. No chart that needs a package.

## Contract
`useReportSummary(target)` of W86 (#559). The problems are `not_your_area`, `not_found` and `unknown`.

## Steps
1. `web/src/features/reports/components/SummaryTab.tsx` (new) with `MonthMoves.tsx`, `OpenAtMonthEnd.tsx` and `MonthMembers.tsx`, each with a test and stories. They take rows and fetch nothing; the tab calls the hook. A bar, when the artboard has one, is a MUI `Box` or `LinearProgress`, with the number beside it as text.
2. `web/src/features/reports/ReportsPage.tsx`: the tab stays in the address. Only the open tab is drawn, so only its request goes out. The title is `area.name` of the answer; `usePodSetup` goes. The other two tabs keep the empty state until their stories. Test: `ReportsPage.test.tsx`: each state of AC4, the request for each scope, and no request of a tab that is closed, also after a click on it and back.
3. `web/src/shared/utils/`: a function that writes `2026-12` as a month in the language of the user, with `Intl`. Look first whether one exists. Test: three languages.
4. `web/perf/budgets.ts`, `measure.ts` and `stub-answers.ts`: measure `/reports/general` too, LCP 2.5 s and CLS 0.1, with an answer of twelve full months. The five rows that exist stay as they are. Test: `budgets.test.ts`. Run `pnpm budgets` and put the table in the summary.
5. `web/src/locales/{en,af,zu}/translation.json` under `reports.*`; `design/registry/web.md`; the baselines from CI.

## Do not
- Do not add a chart package. It costs more than the page.
- Do not work out a trend, a share or a sum.
- Do not write a dash or a 0 for a blank month without the sentence.
- Do not show an export, print or email button.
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
  title: The pod's months are filled
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general
  steps:
    - Log in as the pod admin and open Reports, then General.
  expect: Twelve months stand there, this month first, with opened, fixed, closed and rejected and what was open at the end.
  covers: [AC1, AC2, AC4]
- id: E2
  title: Members start with the record
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general
  steps:
    - Look at the members of this month and of six months ago.
  expect: This month has numbers, six months ago is blank, and a sentence says since when members are counted.
  covers: [AC3]
- id: E3
  title: The page follows the language
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/reports/general
  steps:
    - Change the language to Afrikaans.
    - Change the language to isiZulu.
  expect: Titles, months and the sentence about members change each time, and no English word is left.
  covers: [AC5]
```
