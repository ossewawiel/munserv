---
issue: 574
story: PROOF-M5-2
title: "Prove exit M5-2: a reset leaves only invented people"
platform: infra
status: pending
depends_on: [I40]
touches: [specs/requirements/exits.yaml, scripts]
ui: false
user_facing: false
proves: "M5-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M5-2 · Prove exit M5-2: a reset leaves only invented people (Infra)

Read `domain/README.md` and `domain/demo-account.md` first. Written for the `prover` agent, after I40 has merged. You did not build it, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M5-2 is proven on master: "a script resets the stack to invented data, and the stack holds no real resident's data."

## Acceptance criteria
- [ ] AC1 On a real PostGIS with the project's migrations, a member and an administrator with an address outside the invented domains, an issue and a photo row are there before the reset and gone after it.
- [ ] AC2 The people check fails before the reset and passes after it.
- [ ] AC3 A second database beside it keeps every row.
- [ ] AC4 Every address in `scripts/console/accounts.yaml` and in the migrations passes the check, and so does every one that `scripts/dev-seed.py` registers.
- [ ] AC5 `python3 scripts/check-exits.py --prove M5-2` says `proven`.

## Contract
None changes. `exits.yaml` knows the suites `backend`, `web` and `mobile`. This row needs a fourth, `scripts`, which runs one Python test file and reads each test's result.

## Steps
1. `scripts/check-exits.py`: the suite `scripts`, with its test beside the others.
2. `scripts/test-showcase-data.py` (new): starts PostGIS in Docker, applies the migrations with `psql` in the order of their numbers, and calls the reset's own functions.
3. The row M5-2: the tests, and two faults, for example a domain rule that accepts everything and a reset that skips the drop.
4. The row stays honest about the seed: AC4 reads the files, because the seed itself needs a running backend.

## Do not
- Do not change the reset or the check. A gap is a new issue.
- Do not use a real person's address in the test. `someone@munserv-proof.test` is outside the list too, and nobody owns it.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/test-showcase-data.py
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --prove M5-2
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
