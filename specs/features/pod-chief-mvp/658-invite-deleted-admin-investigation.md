# Investigation: a deleted administrator cannot be invited again

Issue: #658 · Investigated 2026-12-26 on `2bebe00` · Platform: backend · Fix handoff: `658-invite-deleted-admin-backend.md`

## Problem
A pod chief invites an administrator, deletes them and invites the same address again. The answer is `500` `INTERNAL_ERROR` "An unexpected error occurred". Nothing is stored. The address stays blocked for good, because a deleted administrator is in no list and no route brings one back.

## Steps taken
1. Read `domain/admin-role.md`, `password-reset.md`, `personal-data.md`, `audit.md` and `bootstrap.md`, and the v1-privacy spec.
2. Followed both routes to `AdminManagementService.createAdmin`, then `JpaAdminRepository` and V006. Read every migration that names `admins`.
3. Ran a scratch test with real requests on Testcontainers: with the constraint of today, with the old row brought back by hand, and with a constraint on live rows only.
4. Wrote the test of the handoff and ran it without and with the migration. The scratch files are not in this branch.

## Root cause
Two rules about the same address disagree.
- The check: `AdminManagementService.kt:78` calls `existsByEmail`, which is `existsByEmailAndDeletedAtIsNull` (`JpaAdminRepository.kt`). It skips deleted rows.
- The constraint: `uq_admins_email UNIQUE (email)` in `V006__create_admins_table.sql:18` counts them. `deleteAdmin` only sets `deleted_at`, so the old row keeps the address.

The check says "free", and the insert fails when the transaction commits, outside `createAdmin`. No handler exists for that exception, so `GlobalExceptionHandler.handleGenericException` answers `500`.

The check is the side that is right. Every query on administrators skips deleted rows, and the portal tells the pod chief that the person loses access, not that the address is used up.

## Every way to make an administrator
| Way | Today, with the address of a deleted administrator |
|---|---|
| `POST /pod/administrators` | `500`, nothing stored |
| `POST /admins` | `500`, nothing stored |
| `POST /bootstrap/pod-chief` | `500`, nothing stored, **and the welcome email has already gone out** with a password that never works. `save` does not reach the database before the commit. Nobody can delete a pod chief through the API, so this needs a change by hand in the database |
| Seeds in the migrations | Not affected |

## Members do not have this fault
`RegistrationService.registerMember` calls `existsByEmailHash`, which counts every row, as `uq_members_email` and `uq_members_email_hash` do. The two agree, so the answer is `EmailAlreadyRegistered`. A rejected registration deletes its row. Nothing sets the status `deleted` yet; B54 (#452) does, and writes `erased-<id>@erased.invalid` over the address, so it is free again. No member handoff is needed.

## Ways to fix it
| | A. Bring the old row back | B. Count live rows only | C. Change the address on delete | D. Say why not |
|---|---|---|---|---|
| Old login | A token from before the deletion works again with the new role. It lives 15 minutes | Stays refused where the row is looked up | As B | - |
| Old password | Gone only if the code replaces both hashes | Stays with a row that no login finds | As B | - |
| Role, ward, sector, onboarding, nickname, phone, address | Each must be cleared by hand; a forgotten column gives something back unseen | New row, nothing carried over | As B | - |
| Inbox | The old messages return | Empty but for the welcome | As B | - |
| History (`changed_by`, `processed_by`, `granted_by`, `audit_logs.target_id`) | Two periods and two roles become one, and the time between is lost | Each period keeps its own id | As B, but the row no longer says who it was | - |
| Change | Code in two services | One migration, no code | Code, and a migration for old rows | A message |

**Chosen: B.** The new account starts with nothing, because it is a new row. No code can forget a column. It is what `createAdmin` already assumes.

A fails the rule that old access never returns unseen. C does to administrators what B54 does to members. That is an erasure, and nobody has decided that for administrators. D leaves the pod unable to take a person back.

## Evidence
| Case | Today | With B |
|---|---|---|
| Invite again, both routes | `500` | `201`, new id, old row unchanged in every column |
| Invite while a live one has the address | `409` `email_exists` | The same |
| Log in with the old password | `401` | `401`; the new password gives `200` |
| Old token of a sector chief on `GET /admins` | `403` | `403` |
| Second live row, straight into the database | Refused | Refused |

The tests of steps 1 and 3 of the handoff ran on a scratch copy. Without the migration five of the six new cases fail; the sixth guards what the database refuses today. With it all pass, and so does `ktlintCheck`.

The full backend suite ran 1429 tests with the migration, and three failed. All three passed when they ran again. Two are `GroundAdminApplicationTest`, which compares two times taken in a row (see the #267 record). The third is `OpenApiContractTest`, which rewrote its file with Windows line endings and the same content.

The Eyeball probe was not run against a running stack.

## Affected components
Backend: one migration, tests, and one invariant in `domain/admin-role.md`. Web and mobile: no change. The portal already shows the result of a `201`.

## Order
- **Nothing blocks this fix.** B46 (#432), B74 (#493) and TD338B (#338) change `createAdmin` or its caller. This fix changes neither.
- **B74 (#493) should wait for it.** B74 sends the email after `save` and before the commit, as bootstrap does. Until this fix is in, inviting a deleted administrator would send a password that never works. Its `depends_on` and the plan of v1-notifications now name #658.
- B78 (#497) also adds a migration. Both take the next free number, so `touches` keeps them apart.
- M4 of v1 is wards and sectors, and M6 is privacy. No story of M6 touches `admins`.

## Found beside it, not solved here
1. **A deleted administrator's token still works on some routes** until it expires, 15 minutes at most. `GET /admin/members` and `/admin/dashboard` look only at the token, not at the row; both answered `200` for a deleted administrator, with phone numbers. FIX379B (#379) closes the member routes. The dashboard, the heat report and the inbox stay open. B53 (#451) covers members only.
2. **Capital letters make a second account.** `Anna@example.com` and `anna@example.com` can both be live administrators. The check, the constraint and the login compare letter by letter; members are stored in lower case.
3. **Two invitations at the same moment:** one gets `201`, and the others mostly `500` in place of `409`. Only one row is stored. This is so with either constraint.
4. **B78 (#497) does not say what a reset link does** when its administrator was deleted after the email. It should answer `INVALID_RESET_TOKEN`, as for a member.
5. **One person, several sectors.** `domain/admin-role.md` allows it, and the address allows one live row. A second role needs a second address today.

## For the owner
How long does a pod keep the name, email, phone and address of a deleted administrator? Today it is for ever, and B adds a row for each time a person returns. `v1-privacy/spec.md` lists it as a known limit and as a question for the lawyer. This fix does not wait for the answer.

## Risk
Low. The new rule is weaker than the old one, so no existing row can break it. A rollback fails once an address has two rows.
