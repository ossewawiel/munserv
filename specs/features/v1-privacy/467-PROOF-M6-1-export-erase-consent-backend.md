---
issue: 467
story: PROOF-M6-1
title: "Prove exit M6-1: export and erasure work end to end, and consent stores its version"
platform: backend
status: pending
depends_on: [449, 451, 452, 453, 454, 455, 459, 458, 460, 461, 464, 425]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/privacy, web/src/features, mobile/test]
ui: false
user_facing: false
proves: "M6-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M6-1 · Prove exit M6-1: export and erasure work end to end, and consent stores its version (Backend)

Read `domain/README.md`, `domain/personal-data.md`, `domain/consent.md` and `domain/queued-report.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M6-1 is proven on master: "Code part: member export and erasure work end to end, and consent stores its version at registration."

## Acceptance criteria
- [ ] AC1 A person registers, uses everything a member can use, and gets an export that holds each thing they gave or did, with the bytes of their photos.
- [ ] AC2 After the erasure, asked for by the member and by an administrator, no table and no answer of the API holds a value that says who they were, and the issues still have their state, heat and history.
- [ ] AC3 The registration stores the version and the language that the person saw in the portal, and cannot be done without them.
- [ ] AC4 The portal and the app send exactly the requests that the server tests use, and after an erasure the phone holds nothing of the member and sends no queued report.
- [ ] AC5 `python3 scripts/check-exits.py --prove M6-1` says `proven`.

## Contract
None changes. Routes: `POST /auth/register/web`, `GET /members/me/export`, `GET /admin/members/{id}/export`, `POST /members/me/erasure`, `POST /admin/members/{id}/erasure`. Their shapes stand in `specs/contracts/openapi.json`.

## Steps
What the tests must show; how is yours to decide. No test here runs the app or the portal against the real backend, so the halves meet in the request bodies.
1. **A full life** (server, real database and photo store). Through the API only: register with a notice, get approved, report an issue with a photo that has a time and a place inside, apply as ground admin and get approved, answer a verification with a note and a photo, get messages, and have an administrator change the state with the member's name in the note. Give the person values that occur nowhere else.
2. **The export** holds every one of those values, and the photos byte for byte. It holds no value of a second member who did the same.
3. **The erasure.** Search every text and JSON column of the whole schema, and every place column, for the values; take the columns from the schema and not from a list. Then ask, as an administrator, every route that can show something about the member or the issue, and search the answers. The tokens from before are refused. The second member is untouched.
4. **The issue lives on**: the same state, heat, report count, place, photos and number of history rows as before.
5. **The consent**: the row has the version and language of the request; an outdated version and a missing one store neither a member nor a consent.
6. **The portal** (web tests with the fake server): the version in the request is that of the text on the screen, also after the notice changed; the erase dialog sends the typed name; the export saves the file.
7. **The app** (whole app, temporary folder, fake server): with a report in the queue, the member erases the account on Profile. The folder, the storage and the queue are empty, and no request for the report goes out, also after the signal comes back.
8. **Faults**, at least one per test, each a mistake a person could make. For example: messages from the member are forgotten, the note of a state change is not cleaned, the photo facts stay, one table is left out of the export, the consent stores the current version in place of the sent one, the app clears the tokens but not the folder.
9. In the row `M6-1`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not search only the tables that `domain/personal-data.md` names. The proof is there to find the one that somebody forgot.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd ../web && pnpm lint && pnpm typecheck && pnpm test:run
cd ../mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M6-1
```
The last command must print `M6-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
