# Investigation: who may act on an issue, and what record it leaves

Issues: #254, #255, #256, #257, #258, #270 · Investigated 2026-12-25 on `e50224f` · Platform: backend

| Handoff | Issue | Waits for |
|---|---|---|
| `254-FIX254-admin-sector-scope-backend.md` | #254 | nothing |
| `255-FIX255B-support-grant-activity-audit-backend.md` | #255, grant half | nothing |
| `257-FIX257-member-reports-in-own-sector-backend.md` | #257 | FIX254 |
| `255-FIX255-issue-history-actors-backend.md` | #255, history half | FIX257, FIX255B |
| `258-FIX258-override-state-legal-transitions-backend.md` | #258 | FIX255 |
| `256-FIX256-verification-assignee-sector-backend.md` | #256 | FIX258 |
| `270-FIX270-revoke-expires-assigned-verifications-backend.md` | #270 | FIX256 |

FIX254 and FIX255B share no file and can run together. The rest edit `IssueService` or `VerificationService` and land one after the other.

## Problem
The backend asks what role a caller has. It rarely asks where the caller works, and it does not always write down what they did. A sector admin in Northcliff can close a sewage leak in Fairlands. A ground admin confirms a pothole, and the timeline still ends at Reported.

## Evidence
A throwaway test ran on a scratch copy of the backend, against a Testcontainers database. It changed nothing in this checkout or the dev database. The `postgres` MCP was not available, so the schema comes from the migrations.

| Call | Answer | Effect |
|---|---|---|
| #254: sector admin of `…0001`, `PATCH state` on an issue in `…0002` | `200` | State changed |
| #254: same admin, `request-verification` | `200` | Row created |
| #254: same admin, photo upload, then delete | `201`, `204` | Photo stored, then deleted |
| #254: ward admin, `PATCH state` in a sector with no ward | `200` | State changed |
| #257: member of `…0001` creates an issue in `…0002` | `201` | Issue created |
| #257: admin token creates an issue | `500` | Foreign key on `reporter_id` |
| #258: sector admin, `override-state` `closed` from `reported` | `200` | State `closed`, history still ends at `reported` |
| #255: ground admin answers `confirmed` | `200` | State `confirmed`, no history row |
| #255: the same after an admin rejected the issue | `200` | State went from `rejected` to `confirmed` |
| #255: support grant, `PATCH state` | `200` | `changed_by` null, no new `audit_logs` row |
| #256: `assignTo` a ground admin of another sector, or a plain member | `200` | Row assigned to them |
| #256: `assignTo` an unknown id | `500` | Foreign key on `assigned_to` |
| #256: `message` sent | `200` | Text not in the message body |
| #256, not in the issue: ground admin of `…0002` answers an unassigned verification in `…0001` | `200` | Issue rejected |
| #270: revoke, then request again | `200`, `409` | Row still `pending`, assigned to the revoked member |

`override-state` in another sector was not run again; the #169 record holds that result. The migration text in FIX255 ran on the scratch database without an error.

## Steps taken
1. Read the domain files, `v1.md`, the #169, #253 and #56 records, and `openapi.json`.
2. Followed each request from `SecurityConfig` through controller, service, repository and migration.
3. Ran the test above, then checked `web/src`, `mobile/lib` and `scripts/` for callers.

## Root causes
**#254.** `RoleAuthorizationAspect.kt:79-114` compares the caller's role and drops the admin row, so no later code knows the caller's area. `IssueService.kt:107-142` and `VerificationService.kt:59-98` and `:274-295` load the issue and never compare its sector, and `PhotoActor.kt:20` answers true for every admin.

**#257.** `IssueController.kt:294-311` copies `sectorId` from the request into the command. `IssueService.kt:66-99` saves it without loading the member, so the rule in `domain/member.md` has no code.

**#255.** `VerificationService.kt:374-395` saves the new state through `issueRepository`. It goes around `IssueService.updateState`, the only code that checks the transition and writes history. For grants, no code calls `AuditAction.SUPPORT_ACCESS_ACTIVITY`, and `issue_state_history.changed_by` (V010) can hold only an admin id.

**#258.** `VerificationService.kt:274-295` is a second bypass of `IssueService.updateState`. It never reads `adminId`, calls `withState` directly, and expires the verifications first.

**#256.** `VerificationService.kt:87` parses `assignTo` and uses it without loading the member. `:321-334` accepts `customMessage` and never uses it; `@Suppress("UNUSED_PARAMETER")` hides the warning.

**#270.** `GroundAdminService.kt:428-461` changes the member and sends a message, and does not touch verifications. The row stays `pending`, so `VerificationService.kt:78-85` answers `409`, and the query at `JpaIssueVerificationRepository.kt:230-242` hides it from everyone else.

## Choices made from the domain
| Question | Choice | Basis |
|---|---|---|
| Grant scope | Every sector in its pod | A grant has a pod and no sector (`support_grants`, V035), and #169 fixed its access at `200` |
| Sector with no ward | Outside every ward | `domain/ward.md`, #56 |
| #257 answer | `403` | A question of who may act. `400` would say the request is malformed |
| "Audit rows" for verification outcomes | `issue_state_history` rows | `domain/audit.md` keeps `audit_logs` for super user and support access, and calls state history a different record |
| Actor on those rows | Two new columns | `domain/issue.md` asks for the actor. `changed_by` references `admins` |
| Outcome after the issue moved on | Keep the answer, leave the state | `issue-state.md` forbids the move, and the answer counts in the response rate |
| `message` | Deliver it | `openapi.json` publishes it, and the web type and dialog send it. The ground admin invitation already adds an admin's text the same way (`GroundAdminService.kt:289`) |
| Who can be assigned | An active ground admin of the sector | `domain/verification.md` and `ground-admin.md`: `active` "receives requests" |
| Revoke | Expire, not unassign | An unassigned row is still `pending` and still answers `409` |

## Open questions for the owner
1. **M1 says "audit rows".** The handoff writes state history. If M1 means `audit_logs`, `domain/audit.md`, two enums and the plan change. A `confirmed` fix or a `cannot_verify` leaves only its `issue_verifications` row, because the state does not move.
2. **A ground admin's `not_found` rejects the issue, and `rejected` is final.** `issue-state.md` gives that move to the sector admin only. The handoffs keep today's behaviour.
3. **After a revoke, nobody is told that a request expired.** An admin must ask again.
4. **A ground admin on hold keeps their assigned verifications, and cannot answer them.** The same `409` lasts until they return or are revoked.
5. **Support staff reads are not logged.** FIX255B records changes only.
6. **The timeline does not say that a ground admin or support made a change.** The database will know; the API will not show it.

## Findings outside the six issues
| Finding | Status |
|---|---|
| Ground admin approve, decline, revoke, status and list accept an admin of another sector, and invite refuses ward and pod roles. The #253 record points at #254, but the issue text does not name them | Verified in the #253 record; not in FIX254 |
| Member list, approve and reject, the dashboard, the heat report and sector settings do not compare the caller's area | Read in code, not run. M8 to M10 cover the dashboard, reports and suspension only |
| `GET /issues/{id}` sends `reporterId` to every logged-in caller; `domain/issue.md` says admins only | Response seen with an admin token; no role check in the code |
| `triggerAutoVerification` has no caller, so a sector's verification mode has no effect on new issues | Read in code |

## Affected components
- **Backend:** `issues`, `verification`, `photos`, `groundadmin`, `support`, `audit`, `messages`, `shared/security`, and one migration.
- **Web:** no change. No screen calls `override-state` or `request-verification`. A ward role now gets `403` from Change State until its ward has sectors.
- **Mobile:** no change. `report_issue_page.dart:85` always sends the member's own sector.
- **Dev data:** the seed puts no sector in a ward (V030), so the two ward accounts can change no issue after FIX254. Seed issue `…0104` in `…0002` belongs to a member of `…0001`; it stays, and FIX254 uses it as the refusal example.

## Risk
- **Medium: ward roles lose access they have today.** This is the rule from M4, but it shows at once in the demo.
- **Medium: six of the seven stories edit the same two services.** Rebase each on the merged one before it starts.
- **Low: test isolation.** The new tests commit. Each restores wards, members and messages, and `AdminManagementWardScopeTest` needs sector `…0001` in no ward.
- **Low: overlap with other queued fixes.** #265 and #267 edit `GroundAdminService`, as FIX270 does. #170 edits `issues/repository` and `audit/repository`, and #261 edits `issues/domain`. Run none of them beside a handoff here that touches the same folder.
- **Low: migration number.** `V040` is free on `e50224f`. Another story can take it first.
