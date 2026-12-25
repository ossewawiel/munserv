---
issue: 482
story: PROOF-M3-2
title: "Prove exit M3-2: issue and member lists page in SQL"
platform: backend
status: pending
depends_on: [470, 471]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/issues, backend/src/test/kotlin/com/munserv/admin]
ui: false
user_facing: false
proves: "M3-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M3-2 · Prove exit M3-2: issue and member lists page in SQL (Backend)

Read `domain/README.md`, `domain/issue.md` and `domain/member.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M3-2 is proven on master: "Issue and member lists page in SQL."

## Acceptance criteria
- [ ] AC1 A request for one page of issues, of own issues and of members makes the database send no more rows of that list than the page holds.
- [ ] AC2 The pages together hold every issue and every member once.
- [ ] AC3 `python3 scripts/check-exits.py --prove M3-2` says `proven`.

## Contract
None changes. The lists are `GET /issues`, `GET /issues/mine` and `GET /admin/members`. The helper `SqlRecorder` in `backend/src/test/kotlin/com/munserv/shared/persistence` counts the statements and the rows of a request. You may use it; it is a tool and not a test.

## Steps
What the tests must show; how is yours to decide.
1. Through the real HTTP layer and database: a sector with 60 issues or more, and one with 60 members or more. Ask for a page of 10. The database sends no more than 10 rows of that list, and the answer says how many there are in all. Allow for the few rows that the login check reads, and say in the test how many those are.
2. Walk through all pages of each list. Every issue and every member stands in them exactly once, also when many have the same heat and the same time.
3. **Faults**, at least one per test, each a mistake a person could make, all in `backend/src/main`. For example: the list loads every row and cuts the page in Kotlin; the limit is left out of the query; the order loses its last column, so that equal rows change places between two pages. Look at the last one with care: it must fail each time, not by luck.
4. In the row `M3-2`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not measure time. A slow runner would fail a test that is true.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M3-2
```
The last command must print `M3-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
