---
issue: 469
story: PROOF-M6-3
title: "Prove exit M6-3: the notice promises no South African storage"
platform: backend
status: pending
depends_on: [448]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/privacy]
ui: false
user_facing: false
proves: "M6-3"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M6-3 · Prove exit M6-3: the notice promises no South African storage (Backend)

Read `domain/README.md` and `domain/privacy-notice.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M6-3 is proven on master: "Code part: the notice text slot makes no promise of South African storage."

## Acceptance criteria
- [ ] AC1 The notice that a person gets from the server, in each of the three languages, does not say that data is stored in South Africa.
- [ ] AC2 The test finds the promise in each language when it is there, also in other words than the obvious ones.
- [ ] AC3 `python3 scripts/check-exits.py --prove M6-3` says `proven`.

## Contract
`GET /api/v1/privacy-notice?language=en` gives `{"version", "language", "title", "sections": [{"heading", "text"}]}`. The text comes from `backend/src/main/resources/privacy-notice/{en,af,zu}.txt`.

## Steps
What the tests must show; how is yours to decide.
1. Ask the route for each language, without a login. Join title, headings and texts, and look for the country and for a place of storage. The country alone is no promise: a later notice may name a South African law or the Information Regulator. The two together in one sentence are.
2. The names of the country at least: "South Africa", "South African", "Suid-Afrika", "Suid-Afrikaanse", "iNingizimu Afrika" with its other beginnings (`eNingizimu`, `aseNingizimu`, `yaseNingizimu`), "RSA", and also "this country", "hierdie land" and "kuleli zwe". Words for storage at least: store, keep, hold, host, server; berg, bewaar, stoor, bediener; gcina, londoloza, iseva. Match them without regard to capitals, and as the beginning of a word where a language adds endings.
3. Show that the check itself works: a small set of sentences with the promise in each language is found, and a sentence that only names the law is not.
4. The three answers are not empty, and each has the language that was asked for.
5. **Faults**: one for each language, so that a test for each language fails: add a sentence with the promise to `en.txt`, `af.txt` and `zu.txt`. `check-exits.py` replaces a text that occurs once in the file.
6. In the row `M6-3`, name the tests and faults and remove `missing`. The test of step 3 catches no fault in the app, so do not name it in the row.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not read the files in place of the route. A person gets the answer of the route.
- Do not forbid the name of the country. The lawyer's text will need it.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M6-3
```
The last command must print `M6-3: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
