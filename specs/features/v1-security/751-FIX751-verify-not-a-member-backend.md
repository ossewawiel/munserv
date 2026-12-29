---
issue: 751
story: FIX751
title: "An administrator who submits a verification gets 403"
platform: backend
status: completed
depends_on: [663]
touches: [backend/src/main/kotlin/com/munserv/verification/service, backend/src/test/kotlin/com/munserv/verification]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2026-12-29"
files_changed:
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/test/kotlin/com/munserv/verification/api/VerificationSectorScopeTest.kt
tests_added:
  - "VerificationSectorScopeTest: should answer 403 and change nothing when an administrator of the area answers"
  - "VerificationSectorScopeTest: should answer 403 and change nothing when a plain member answers"
  - "VerificationSectorScopeTest: should answer 404 when the verification does not exist"
---

# FIX751 · An administrator who submits a verification gets 403 (Backend)

Read `domain/README.md` and `domain/verification.md` first. This handoff is complete on its own. Title `fix(backend): an administrator who submits a verification gets 403 (#751)`; the PR body says `Plan step: S27` and `Closes #751`.

`VerificationService.submitVerification` looks the caller up as a member. An administrator is no member, so the lookup finds nothing and answers `NotFound("Member not found")`: 404. Only a ground admin may submit a verification, so the right answer is 403, as `openapi.json` says for this operation. The call is refused today too, and nothing changes in the database.

## Outcome
Everybody who is not an active ground admin gets the same refusal when they submit a verification.

## Acceptance criteria
- [ ] AC1 A sector admin, a sector chief and a pod chief who submit a verification on a real, pending one get 403 with the message "Not an active Ground Admin".
- [ ] AC2 A plain member still gets 403, and the ground admin of the sector still gets 200.
- [ ] AC3 A verification that does not exist still gets 404 "Verification not found".

## Contract
None. 403 is in the contract already.

## Steps
Write step 1 first and see AC1 fail with 404.
1. `backend/src/test/kotlin/com/munserv/verification/api/VerificationSectorScopeTest.kt`: one test for AC1 through HTTP that loops over the three roles, each with an issue in their own area, so that only the role decides. After each call the verification is still pending. Add a test for each part of AC2 and AC3 that has none yet, and name in the summary the ones that exist.
2. `VerificationService.submitVerification`: a caller who is no member gets `VerificationResult.Forbidden("Not an active Ground Admin")`, the same as the next check. Put both in one condition when that reads better.
3. `VerificationServiceTest.kt`: change a test that expects "Member not found" from this function, if there is one.

## Do not
- Do not change `listMyPendingVerifications` or another function that answers "Member not found".
- Do not change the order of the other checks.
- Do not touch `specs/requirements/exits.yaml`, `AccessMatrixExitTest.kt` or another test it names. The prover takes the call out of `WAITS_ON_A_BUG` afterwards, in #403.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
