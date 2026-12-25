---
issue: 466
story: I24
title: "A written procedure for a data breach and for a restore"
platform: infra
status: completed
depends_on: [465]
touches: [specs/privacy, specs/operations, infrastructure/CLAUDE.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - specs/privacy/breach-procedure.md
  - specs/privacy/restore-procedure.md
  - specs/operations/environments.md
  - infrastructure/CLAUDE.md
tests_added: []
---

# I24 · A written procedure for a data breach and for a restore (Infra)

Read `domain/README.md`, `domain/personal-data.md` and `domain/processor.md` first. This handoff is complete on its own.

This is a document, not code. The main session writes it; there is no infra implementer. Exit M6 names the content in its funded part, where a lawyer reads it (S48); this story writes the draft that the lawyer gets. B55 (#453) builds the erasure route that part 2 uses; the text can be written before it.

## Outcome
On a bad day somebody opens one page and does the steps in order, without having to find out first who must be told and how.

## Acceptance criteria
- [ ] AC1 `specs/privacy/breach-procedure.md` says what to do in order: stop the leak, keep the evidence, find out what and who, decide, tell the regulator, tell the members, write down what happened.
- [ ] AC2 It names section 22, the Information Regulator's eServices portal for the notice to the regulator, and an email to each member's address for the notice to the members.
- [ ] AC3 It gives the exact commands for the list of email addresses, for all members and for one sector, and says how the list is protected and deleted.
- [ ] AC4 It has a draft of both notices with open fields, in English, marked as a draft.
- [ ] AC5 `specs/privacy/restore-procedure.md` says how to erase again, after a restore, everybody who was erased since that backup.
- [ ] AC6 Each point that needs a lawyer or the responsible party is marked `LAWYER` or `RESPONSIBLE PARTY`.

## Contract
None. The table `members` holds `email`, `status` and `sector_id`. An erased member has the status `deleted` and an address that ends in `@erased.invalid`. B55 (#453) writes the log line `Member erased: <id>` and an audit row `MEMBER_ERASED` with `target_id`.

## Steps
1. `specs/privacy/breach-procedure.md` (new):
   - Who does what: the operator, the responsible party and the information officer. Names are open fields.
   - The first hour: how to stop the backend, change `JWT_SECRET` (which ends every session), and change the keys of the database, the photo store and the mail. Take the variables from `infrastructure/CLAUDE.md`.
   - The evidence: copy the logs and the audit log before anything is restarted or restored.
   - What and who: which tables hold what, from `domain/personal-data.md`; and which processor, from `specs/privacy/processors.md`.
   - The regulator: the notice goes through the eServices portal on the Information Regulator's website. The account there belongs to the information officer and must exist before the first pilot: `RESPONSIBLE PARTY`. Do not write a web address that you did not open yourself.
   - The members: one email to each address, sent one by one or with the addresses hidden from each other, from the mail provider and not from the app. The list comes from `psql` with `\copy (select email from members where status in ('active','suspended') and email not like '%@erased.invalid') to 'recipients.csv' csv`, and the same with `sector_id`. The file stays on the server, only the operator can read it, and it is deleted after the last mail. Members who wait for approval are asked for in a second query.
   - What a notice must hold, as open points for the lawyer: what happened, what it can mean, what the pod does, what the member can do, and who did it if that is known.
   - `LAWYER`: from when on something counts as a breach, how fast "as soon as reasonably possible" is, when the members may be told later, and the text of both notices.
2. `specs/privacy/restore-procedure.md` (new): before the pod opens again after a restore, take the ids of `Member erased:` from the logs since the time of the backup, and erase each one again with `eraseMemberData` as the pod chief. The restored row still shows the name that the route asks for. Say that the logs must live outside the server that is restored, and that M5 decides where; say how long backups live, as an open field for the responsible party; and that a member who erased themselves is erased again too.
3. `specs/operations/environments.md` and `infrastructure/CLAUDE.md`: one line each that points to the two pages; keep the card within 80 lines.
4. Run each command of both pages once against the development database, and put what you saw in the summary.

## Do not
- Do not write legal advice, a deadline in hours, or a sentence that sounds like the lawyer has read it.
- Do not add a mail function for this to the app. `EmailService` is for account mail only (M8).
- Do not put real addresses in an example, and do not commit `recipients.csv`.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/lint-handoffs.py --cards
grep -l "eServices" specs/privacy/breach-procedure.md
grep -l "MEMBER_ERASED\|Member erased" specs/privacy/restore-procedure.md
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
