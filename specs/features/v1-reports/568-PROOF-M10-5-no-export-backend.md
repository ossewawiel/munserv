---
issue: 568
story: PROOF-M10-5
title: "Prove exit M10-5: nothing exports, prints or mails a report"
platform: backend
status: pending
depends_on: [551, 552, 555, 556, 557, 560, 561, 562, 563, 492]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M10-5"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M10-5 · Prove exit M10-5: nothing exports, prints or mails a report (Backend)

Read `domain/README.md`, `domain/area-report.md`, `domain/personal-data.md` and `domain/ground-admin.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M10-5 is proven on master: "No export, no PDF, no monthly email and no ground admin rate ship. #57 goes on the after-v1 list."

## Acceptance criteria
- [ ] AC1 No route under `/admin/reports` answers anything but JSON or holds a figure about one ground admin, and no path or parameter there asks for a file or a format.
- [ ] AC2 The run of the monthly report sends no email. It writes messages in the portal, as v1 says.
- [ ] AC3 No tab of the reports, for any of the six roles, has a button or link to export, download, print or mail, or a figure about a ground admin.
- [ ] AC4 `specs/requirements/v1.md` names #57 under After v1.
- [ ] AC5 `python3 scripts/check-exits.py --prove M10-5` says `proven`.

## Contract
None changes. Routes: `GET /admin/reports/summary`, `/admin/reports/issues`, `/admin/reports/performance`.

## Steps
What the tests must show; how is yours to decide.
1. **The routes** (server): walk the operations under `/admin/reports` in `specs/contracts/openapi.json`. Every success answer is `application/json`. Ask each also with `Accept: text/csv` and `Accept: application/pdf`, and get no file. Search the answers of a sector with an active ground admin for their name and for a rate.
2. **The mail** (server): run the job of B73 (#492) for a finished month with a mocked `JavaMailSender`. It sends nothing, and the messages are there.
3. **The page** (portal): draw each tab with rows for each role, and compare all buttons and links inside the page with a written set. Something new fails the test. A search for the word export alone would miss an icon.
4. **Faults**, at least one per test: a download button in the issue table, a print button beside the title, the monthly report calls the email service, the performance answer gets a field with a ground admin's rate.
5. For AC4 look at the file and say so in the summary. A fault in a document proves nothing.
6. In the row `M10-5` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not count the export of a member's own data (M6) as a report. The law asks for it.
- Do not judge the page Ground Admins. Its column Response Rate is older than this exit, and the owner decides about it (see `spec.md`, Questions).

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M10-5
```
The last command must print `M10-5: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
