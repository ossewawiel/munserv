---
issue: 517
story: PROOF-M8-4
title: "Prove exit M8-4: verification requests and ground admin messages arrive by push"
platform: backend
status: pending
depends_on: [502, 510, 425, 673]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, mobile/test]
ui: false
user_facing: false
proves: "M8-4"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-4 · Prove exit M8-4: verification requests and ground admin messages arrive by push (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/device-registration.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-4 is proven on master: "`verify_new_issue` and `verify_fix` reach a ground admin's phone by push, and m05 to m08 follow the same channel."

## Acceptance criteria
- [ ] AC1 Each of the six types that this exit names leaves the server for the phone of its recipient, and for no other phone.
- [ ] AC2 What leaves the server holds nothing that says who or what it is about, apart from the issue's id for the two verify types.
- [ ] AC3 The app shows a notification for each form that the server sends, and a tap opens Messages.
- [ ] AC4 A member who turned push off gets none of the six.
- [ ] AC5 `python3 scripts/check-exits.py --prove M8-4` says `proven`.

## Contract
None changes. What is sent stands in `domain/message.md`, Push.

## Steps
What the tests must show; how is yours to decide.
No test here reaches Google or a real phone, so the halves meet in what is sent. A person checks the real phone for exit M8-3.
1. **Leaving** (server, with a small HTTP server in the place of Google, and a key that the test makes): two ground admins and two members, each with a phone that is registered through the API. Do the act for each of the six types through the API; a report and a move to `fixed` ask for the verifications by themselves (B128, #673). Compare which installation ids got a request.
2. **What is in it**: give the people, the issue and the notes rare values, and search the whole request for them, and for the type, a title and a member's id. Keep the six bodies as text in the test, word for word.
3. **Arriving** (app): give the same six bodies to the code that handles a push in the background and in the open app, with a fake in place of Android's notifications. There is one notification for each, in the language of the app, and the tap leads to Messages.
4. **Off**: turn push off through the route, do the six acts again, and count no request. The messages are in the inbox.
5. **Faults**, at least one per test: one type is missing in the list of pushed types, the title of the message goes along, the push goes to every phone of the sector, the switch is not looked at, the app ignores a push with no keys.
6. In the row `M8-4` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not call Google, and do not use the key of the laptop.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-4
```
The last command must print `M8-4: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
