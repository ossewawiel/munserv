---
issue: 403
story: PROOF-M1-1
title: "Prove exit M1-1: every route refuses strangers, and downloads hold no EXIF"
platform: backend
status: completed
depends_on: [398, 254, 257, 379]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/shared/security]
ui: false
user_facing: false
proves: "M1-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/photos/ExifJpeg.kt]
tests_added: [backend/src/test/kotlin/com/munserv/shared/security/AccessMatrixExitTest.kt]
---

# PROOF-M1-1 · Every route refuses strangers, and downloads hold no EXIF (Backend)

Read `domain/README.md`, `domain/admin-role.md` and `domain/photo.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M1-1 is proven on master: "The curl matrix passes on master: anonymous 401, stranger 403, no EXIF in a download."

## Acceptance criteria
- [ ] AC1 One matrix test walks every operation in `specs/contracts/openapi.json`. An anonymous call gets `401`, unless the operation is on a written list of public routes. A new open route that nobody listed fails the test.
- [ ] AC2 A signed-in stranger gets `403`: a plain member on every route for administrators, and an administrator of another sector on every route that acts on one sector.
- [ ] AC3 A photo uploaded with EXIF comes back from its download address without EXIF.
- [ ] AC4 `python3 scripts/check-exits.py --prove M1-1` says `proven`.

## Contract
None changes. The test reads `specs/contracts/openapi.json` (77 operations today). `OpenApiContractTest` keeps that file equal to the code, so the matrix covers every controller route.

## Steps
What the tests must show; how is yours to decide.
1. **Anonymous.** Every operation in the file is called without a token, with a UUID in each path parameter. The list of operations comes from the file and never from the test.
   - An operation that is not on the public list answers `401` with the code `UNAUTHENTICATED`.
   - The public list stands in the test, one line per route with the reason. A reviewer then sees each addition. Today it is: `POST /auth/admin/login`, `/auth/member/login`, `/auth/login`, `/auth/refresh`, `/auth/register`, `/auth/register/web`, `/auth/verify-otp`, `/auth/complete-registration`; `GET /auth/check-phone`, `/sectors`, `/sectors/{id}`.
   - An entry on the list that is no longer in the file fails the test. So does an entry that answers `UNAUTHENTICATED`, because it is not public.
2. **Member as stranger.** Every other operation, called with the token of a plain member, answers `403`, unless it is on a second written list: routes that are open to every member. Give the reason per line. An operation on neither list fails the test.
3. **Administrator as stranger.** A sector administrator of sector `…0001` gets `403` on every operation that reads or changes one other sector's members, ground admins, settings, issues, verifications or photos. Use real rows in sector `…0002`: a `404` proves nothing. Leave out `GET /admin/dashboard` and `GET /admin/reports/heat`, which belong to milestones M9 and M10, and `GET /issues/**`, which every signed-in caller may read.
4. **EXIF.** A JPEG with a time, a GPS place and a phone model goes in through `POST /issues/{issueId}/photos`. The bytes from its `url` and its `thumbnailUrl` hold no EXIF. First show that the sent file does hold it. `backend/src/test/kotlin/com/munserv/photos/ExifJpeg.kt` can make the file.
5. **Faults**, at least one per test, each a mistake a person could make. For example: a route opened by mistake in `SecurityConfig`, a missing `@RequireRole`, `mayActIn` that always says yes, a `PhotoRewriter` that gives the sent bytes back. Plant the photo fault in `PhotoRewriter.kt`, because B27 (#409) deletes `LocalPhotoStorageService.kt`.
6. In the row `M1-1`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not write a number of routes into the test, and do not skip a route that is awkward to call.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M1-1
```
The last command must print `M1-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
