---
issue: 574
story: PROOF-M5-2
title: "Prove exit M5-2: a reset leaves only invented people"
platform: infra
status: completed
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
files_changed: [scripts/test-showcase-data.py, specs/requirements/exits.yaml]
tests_added: [scripts/test-showcase-data.py]
---

# PROOF-M5-2 · Prove exit M5-2: a reset leaves only invented people (Infra)

Read `domain/README.md` and `domain/demo-account.md` first. Written for the `prover` agent, after I40 has merged. You did not build it, and you do not fix it. It needs the suite `scripts` in `scripts/check-exits.py`. If `SUITES` there does not name it, end with `BLOCKED: check-exits.py has no scripts suite`.

## Outcome
Exit M5-2 is proven on master: "Demo part: a script resets the stack to invented data, and the stack holds no real resident's data."

## Acceptance criteria
- [ ] AC1 On a real PostGIS with the project's migrations, a member and an administrator with an address outside the invented domains, an issue and a photo row are there before the reset and gone after it.
- [ ] AC2 The people check fails before the reset and passes after it.
- [ ] AC3 A second database beside it keeps every row.
- [ ] AC4 Every address in `scripts/console/accounts.yaml` and in the migrations passes the check, and so does every one that `scripts/dev-seed.py` registers.
- [ ] AC5 `python3 scripts/check-exits.py --prove M5-2` says `proven`.

## Contract
None changes. The row uses the suite `scripts`: a Python `unittest` file `scripts/test-*.py`, and the name of a `test_` method that no other method in the file has. A fault may be planted in `scripts/showcase*.py` and `scripts/console/showcase*.py`, and nowhere else under `scripts/`. A test must fail an assertion on a fault: an error, such as a database that is down, does not count.

## Steps
1. `scripts/test-showcase-data.py` (new): starts PostGIS in Docker, applies the migrations with `psql` in the order of their numbers, and calls the reset's own functions.
2. The row M5-2: the tests, and faults until each test has failed on one. For example a domain rule that accepts everything (AC2), a reset that skips the drop (AC1), a drop that names another database (AC3), and an invented domain that is missing from the list (AC4).
3. The row stays honest about the seed: AC4 reads the files, because the seed itself needs a running backend.

## Do not
- Do not change the reset, the people check or `scripts/check-exits.py`. A gap is a new issue.
- Do not use a real person's address in the test. `someone@munserv-proof.test` is outside the list too, and nobody owns it.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/test-showcase-data.py
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --prove M5-2
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
