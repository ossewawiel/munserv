---
issue: 421
story: PROOF-M2-3
title: "Prove exit M2-3: the member's own list opens without signal"
platform: mobile
status: pending
depends_on: [413, 416, 418, 425]
touches: [specs/requirements/exits.yaml, mobile/test/features/issues]
ui: false
user_facing: false
proves: "M2-3"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M2-3 · The member's own list opens without signal (Mobile)

Read `domain/README.md`, `domain/issue.md` and `domain/member.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M2-3 is proven on master: "With no signal, the member opens their own issue list from the cache, and it shows the time of the last sync."

## Acceptance criteria
- [ ] AC1 The whole app, started with the network off, takes a member with a session to My Reports and shows the issues of the last sync.
- [ ] AC2 The page shows the time of that sync, and not the time of the failed try.
- [ ] AC3 `python3 scripts/check-exits.py --prove M2-3` says `proven`.

## Contract
None changes.

## Steps
What the tests must show; how is yours to decide.
1. Start the real app widget with a fake server and a temporary folder. Log in, open My Reports and let it load. Note the time through a fixed clock.
2. Drop every provider, as a closed app does. Move the clock on by hours. Make every request fail with a connection error. Start the app again on the same folder and storage.
3. Go to My Reports the way a member does, from Home. The same issues are there, no login came up, and the time on the page is the time of step 1.
4. A second member on the same phone, without signal, does not see the first member's issues.
5. **Faults**, at least one per test, each a mistake a person could make. For example: a connection error clears the session, the copy is not written, a failed load writes a new sync time, the copy has one file name for all members.
6. In the row `M2-3`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M2-3
```
The last command must print `M2-3: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
