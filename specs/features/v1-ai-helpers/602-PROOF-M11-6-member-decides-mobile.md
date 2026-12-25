---
issue: 602
story: PROOF-M11-6
title: "Prove exit M11-6: the member decides about the suggestion"
platform: mobile
status: pending
depends_on: [583, 591, 592, 425]
touches: [specs/requirements/exits.yaml, mobile/test/features, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M11-6"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M11-6 · Prove exit M11-6: the member decides about the suggestion (Mobile)

Read `domain/README.md`, `domain/ai-helper.md` and `domain/issue-type.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M11-6 is proven on master: "After the photo, the app suggests an issue type and a description, and the member accepts, changes or ignores them."

## Acceptance criteria
- [ ] AC1 After a photo the form marks the suggested type and offers the suggested text.
- [ ] AC2 What is sent holds the suggestion when the member took it over, the member's version when they changed it, and only the member's own choice when they ignored it.
- [ ] AC3 A member who touches nothing of the suggestion cannot send a type that they did not choose.
- [ ] AC4 The server gives a suggestion for each of the seven types and each language, and keeps nothing of it.
- [ ] AC5 `python3 scripts/check-exits.py --prove M11-6` says `proven`.

## Contract
None changes. `POST /issues/suggestion`.

## Steps
What the tests must show; how is yours to decide.
1. **The form** (app): go through the pages with taps, as a member does, and read the request that goes out. Take over both, change the text, choose another type, write a text before the suggestion comes, and ignore all.
2. **Late and gone** (app): an answer after the step was left, and one for a photo that the member has removed.
3. **The server**: Use a fake server of your own on the address in `munserv.ai.base-url`, not `FakeClaude` of the building stories. Compare the number of rows of all tables, but for the one that counts the cost, and the files in the store before and after.
4. **Faults**, at least one per test: the suggested type is chosen at once, the text replaces what the member wrote, the suggestion of a removed photo stays, the language is always English, the picture is stored.
5. In the row `M11-6` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test && cd ..
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M11-6
```
The last command must print `M11-6: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
