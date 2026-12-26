---
issue: 420
story: PROOF-M2-2
title: "Prove exit M2-2: a retried photo makes no duplicate"
platform: backend
status: pending
depends_on: [410, 411, 414, 415, 425]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/photos, mobile/test/features/report_queue]
ui: false
user_facing: false
proves: "M2-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M2-2 · A retried photo makes no duplicate (Backend)

Read `domain/README.md`, `domain/photo.md` and `domain/queued-report.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M2-2 is proven on master: "A retried photo creates no duplicate."

## Acceptance criteria
- [ ] AC1 A photo sent twice through the API leaves one photo on the issue, one row and one pair of files in the bucket.
- [ ] AC2 A report whose answer got lost, sent again, leaves one issue with one of each photo.
- [ ] AC3 In the app, a photo whose answer got lost is sent again with the same id, and the queue ends empty with each photo confirmed once.
- [ ] AC4 `python3 scripts/check-exits.py --prove M2-2` says `proven`.

## Contract
None changes. Ids: `id` on `POST /issues`, `photoId` on `POST /issues/{issueId}/photos`. A repeat answers `200`.

## Steps
What the tests must show; how is yours to decide. The row's `missing` asks for both sides, so this one handoff writes tests in the backend and in the app.
1. **Server.** Through the real HTTP layer, database and photo store: send the same photo twice, and count through the API, the table and the bucket. The issue shows the photo once. Do the same with a report and its photos, all sent twice.
2. **Server, at once.** The same photo sent by two calls at the same moment still leaves one.
3. **App.** A fake server that stores what it receives and then drops the answer. The app sends again by itself. The fake server saw the same id both times, and holds one photo. Repeat with the app's queue read from disk by a new instance between the two tries, as after a restart.
4. **Faults**, at least one per test, each a mistake a person could make. For example: the server makes its own id when the app sent one, the service skips the look-up of the id, the app makes a new id for each try, the queue is not saved after a confirmation.
5. In the row `M2-2`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd ../mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M2-2
```
The last command must print `M2-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
