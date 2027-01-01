---
issue: 526
story: PROOF-M8-13
title: "Prove exit M8-13: a suspended member can do nothing, and is no ground admin any more"
platform: backend
status: pending
depends_on: [498, 499, 503, 795]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-13"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-13 · Prove exit M8-13: a suspended member can do nothing, and is no ground admin any more (Backend)

Read `domain/README.md`, `domain/member.md`, `domain/ground-admin.md` and `domain/verification.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-13 is proven on master: "A suspended member's next API call and next token refresh are refused, and a suspended ground admin loses the role through the revoke path."

## Acceptance criteria
- [ ] AC1 From the moment of the suspension, every route that a member can call refuses the member's access token, and the refresh refuses the refresh token.
- [ ] AC2 A suspended ground admin has lost the role in the same way as after a revocation: the status, the pending verifications, the message and the list of ground admins agree.
- [ ] AC3 Reinstating gives back the use of the app and not the role.
- [ ] AC4 `python3 scripts/check-exits.py --prove M8-13` says `proven`.

## Contract
None changes. The refusals: `403` `{"error": {"code": "ACCOUNT_SUSPENDED", …}}`, and flat `account_suspended` from the refresh.

## Steps
What the tests must show; how is yours to decide.
1. **Every route.** Take the list of routes from the running server (`RequestMappingHandlerMapping`), and keep those that answer an active member with something else than `401` or `403`. Suspend the member through the API, and call each of them with the token from before. Each answers `403` with `ACCOUNT_SUSPENDED`, and no table has changed. A new route is in the list by itself.
2. **The refresh** with the token from before is refused, and gives no tokens.
3. **The ground admin**: make two of them, each with a pending verification. Revoke one and suspend the other. Compare the two in the member row, the verifications, the messages, `GET /sectors/{id}/ground-admins`, and in a new request for a verification of the same issue, which works in both cases.
4. **Reinstate**: the calls work again, the answer to `GET /members/me/ground-admin` is that of a person without the role, and an old application cannot be approved.
5. **Faults**, at least one per test: the check looks only at deleted members, the refresh does not look, the suspension sets the ground admin status by itself and leaves the verifications, the reinstatement gives the role back.
6. In the row `M8-13` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not write the list of routes by hand. The proof is there to find the one that somebody forgot.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-13
```
The last command must print `M8-13: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
