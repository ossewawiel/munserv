---
issue: 523
story: PROOF-M8-10
title: "Prove exit M8-10: only account events send email"
platform: backend
status: pending
depends_on: [493, 496, 497, 499]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-10"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-10 · Prove exit M8-10: only account events send email (Backend)

Read `domain/README.md` and `domain/message.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-10 is proven on master: "`EmailService` has no caller outside the account events in the email table."

## Acceptance criteria
- [ ] AC1 The callers of the email service are exactly the ones behind the events in the Email table of `specs/requirements/v1.md`.
- [ ] AC2 Nothing else in the server can send an email by going around it.
- [ ] AC3 A new caller, or a new kind of email, fails the test until the table has a row for it.
- [ ] AC4 `python3 scripts/check-exits.py --prove M8-10` says `proven`.

## Contract
None.

## Steps
What the tests must show; how is yours to decide.
1. **The callers.** Find every place in the compiled classes of the server that calls a function of `EmailService`: read the class files, with the ASM that Spring brings or with ArchUnit, and not the source text. Compare the pairs of calling class and called function with a list in the test. Each entry names its row of the Email table: approved, pod chief created, administrator created, rejected, password forgotten, suspended, reinstated.
2. **No way around**: only `EmailService` uses `JavaMailSender` or any other class of `org.springframework.mail` that sends.
3. **Every function has its row**: each public function of `EmailService` that sends is in the list, and each entry in the list is still true.
4. Do one act that is no account event, for example a report, a change of state, a verification and the monthly job, and see that the mail server of the test kept nothing.
5. **Faults**: a call of `EmailService` in `MessageService`, a second class with a `JavaMailSender`, and an email for a changed issue. Do not add a parameter to a constructor that tests call: they would stop compiling, and that proves nothing. Put the first fault in a small class of its own at the end of an existing file.
6. In the row `M8-10` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not search the source for the word `emailService`. A field can have another name.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-10
```
The last command must print `M8-10: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
