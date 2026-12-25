# Investigation: sector scope on admin routes, the reporter's id, and applications in the inbox

Issues: #379, #380, #381 · Investigated 2026-12-25 on `e50224f` · Platforms: backend, mobile

| Handoff | Issue | Waits for |
|---|---|---|
| `379-FIX379B-member-and-settings-sector-scope-backend.md` | #379, members and settings | #254 |
| `379-FIX379-ground-admin-sector-scope-backend.md` | #379, ground admins | #254, #267, FIX379B |
| `380-FIX380M-issue-models-without-reporter-mobile.md` | #380, app | nothing |
| `380-FIX380B-reporter-id-admins-only-backend.md` | #380, API | #254, FIX380M |
| `../ground-admin/381-ground-admin-application-approval-backend.md` | #381 | #267 (both halves), FIX379 |

## Problem
- **#379.** A sector admin in Northcliff opens the member list of Fairlands and reads phone numbers and home addresses. They can also delete a pending registration there.
- **#380.** A neighbour opens a pothole in the app. The response names the member who reported it.
- **#381.** An admin presses Approve on an application. The message closes, the member hears nothing, and a new application answers `409`.

## Evidence
A throwaway test ran on a scratch copy of the backend, on a Testcontainers database. The copy held the fixes of #265, #266 and #267, because #381 cannot be reached without them. Then the same test ran with a draft of these fixes and of the area check from #254. This checkout and the dev database did not change. The `postgres` MCP did not connect, so the schema comes from the migrations.

### #379: target in another sector, or in no ward for a ward role
| Route | Today | With the draft |
|---|---|---|
| Ground admin invite | `403` | `403` |
| Revoke invitation, approve, decline, revoke, `PATCH status`, list | `200` | `403` |
| `GET /admin/members`, `…/pending-count` | `200`, with phone and address | `403` |
| `DELETE /admin/members/{id}` | `204`, row deleted | `403` |
| `POST /admin/members/{id}/approve` | passes the role check, then `500`: this test had no mail server (#165) | `403` |
| `GET` and `PATCH /sectors/{id}/settings`, `sector_chief` and ward roles | `200` | `403` |

Inside the area nothing changed, with one exception. Invite answered `403` to ward and pod roles in every sector, and now answers `200` in their area.

### #380 and #381
| Case | Today | With the draft |
|---|---|---|
| Issue detail as neighbour, member of another sector, reporter | `reporterId` present | absent |
| Issue detail as admin or support grant | present | present |
| Approve in the inbox | `200`, application `pending`, member unchanged, no message | `200`, `approved`, member `active`, message sent |
| Reject in the inbox with a note | `200`, application `pending`, no message | `200`, `declined`, reason sent, can apply again |
| Apply again after either answer | `409` | `409` after approve, `200` after reject |
| Second admin's copy after an approve | `200`, no effect | `409` for both actions, message stays open |
| Reject with no note or a blank one | `200` | `400` |
| Neighbour approves an application message from before #265 | `200`, no effect | `403` |
| Neighbour approves a step-down message from before #265 | **`200`, the ground admin loses the role** | `403` |

The draft ran against 11 test classes, 166 tests, and 12 failed. Eleven assert behaviour that these handoffs change, or are the contract test that rewrites `openapi.json`; each handoff names the ones it owns. The last is a scratch-only test that asserted the #381 fault. The full suite and `ktlintCheck` did not run on the draft, and five unit test classes were left out because their constructors change. The mobile half is read in code: this machine has no Flutter.

## Root causes
**#379.** `RoleAuthorizationAspect.kt` compares the role and drops the admin row, as in #254. `GroundAdminService.kt` takes only an id, and uses it to fill `processed_by`. `RegistrationService.kt:81` and `:121` take no caller at all. `AdminController.kt` (`getMembers`, `getPendingMemberCount`) and `SectorSettingsService.kt` trust the sector id in the request. `invite` is the exception: it compares with `admin.sectorId`, which is null for ward and pod roles, so it refuses them everywhere.

**#380.** `IssueResponse.kt:102` copies `reporterId` for every caller, and `getIssue` never looks at who asks.

**#381.** `MessageService.performAction` calls the domain for invitations, and after #267 for step-downs. An application falls through to `markAsActioned`. Nothing calls `approveApplication`.

## Who uses `reporterId`
- **Mobile** parses it as a required string in two models (`issue.dart:24`, `state_history.dart:38`) and never reads it. "My reports" uses `GET /issues/mine`. A response without the key throws in `fromJson`, so the detail and verify screens show an error. Creating a report does not parse those models.
- **Web** declares it in `features/issues/types.ts:31` and never reads it.
- **Released clients:** none. The repository has no release and no tag, and v1 has no Play build yet. Copies exist only on test phones.

So the smallest contract is to leave the field out for members. An `isMine` flag would have no reader. The app merges first, because it must accept both shapes. Test phones need the new app before their stack updates.

## Choices made
| Question | Choice | Basis |
|---|---|---|
| Area check | `SectorScopeService` from #254 | One rule in one place |
| Invite for ward and pod roles | Allowed in their area | `admin-role.md`; the #253 record left it to #254 |
| Order of checks | Missing target `404`, then area `403`, then status | As FIX254 |
| Settings for `triggerAutoVerification` | Keeps an unchecked read | The system acts, not an admin |
| Reporter reads their own issue | Field absent too | The issue says only admins receive it, and no client needs it |
| Admin of another sector reads an issue | Field present | `GET /issues/{id}` has no area rule, and the domain says "admins" |
| Reject without a reason | `400` | The decline route requires `reason`, and the member reads it |
| Old messages held by members | `403` on answer | No clean-up migration; only invented data exists |

## Open questions for the owner
1. **The other admins' copies of a decided application stay open.** Both buttons answer `409`, and the portal shows no error. For a step-down, Reject still clears the copy. Should one answer close every copy? This extends open point 3 of the #267 record.
2. **The verification history names the ground admin to every member.** `GET /issues/{id}/verifications` sends `verifiedBy` and `verifiedByName` to any logged-in caller. The domain does not say whether that is wanted.

## Findings outside the three issues
| Finding | Status |
|---|---|
| **#267 opens a hole until #381 lands.** A member who holds an old step-down message can end a ground admin's role. The recipient guard now sits in FIX267B, so the hole never opens | Run on the scratch copy |
| `GET /admin/dashboard` answers `200` for another sector | Run. M9 owns it |
| `GET /admin/reports/heat` answers `200` for another sector | Run. M10 owns it |
| A support grant gets `403` from every `/api/v1/admin/**` route, in its own role too. `SecurityConfig` asks for `ROLE_ADMIN`, and a grant token carries the granted role. `domain/support-grant.md` expects the role to work | Run. No issue yet |
| `/pod/dashboard/**` needs a pod chief, so it leaks nothing across sectors | Read in code |
| `GET /issues`, `/issues/{id}`, its photos and its verifications have no area rule for members or admins | Read in code; FIX254 leaves reads out |

## Affected components
- **Backend:** `groundadmin`, `admin/api`, `auth`, `sectors`, `issues`, `messages`, `photos/api` (one shared function), `shared/security`. No migration.
- **Mobile:** two models and their generated files.
- **Web:** no change. The portal sends only the admin's own sector.
- **Contract:** `reporterId` becomes nullable, `performMessageAction` gains `403`, and thirteen `403` texts change.

## Order
FIX380M can start now. After #254, run FIX379B, FIX379 and FIX381 one after the other, with #265 and #267 before FIX379. FIX380B follows #254 and FIX380M.

These share files with other queued handoffs, and `touches` must keep them apart:
- `GroundAdminService`: #265, #267, FIX379, #270.
- `IssueController`: #254, #257, #255, FIX380B.
- `AdminController`: TD165, FIX379B.
- `messages`: #267, #256, FIX381.
- `openapi.json`: #254, #257, #258, #256, TD165 and four of these five. Rebase, then regenerate it.

FIX270 also edits `revoke`. After FIX379 its first parameter is an `AdminActor`, so the unit tests of whichever story lands second follow that signature.

## Risk
- **Medium: ward roles lose access they have today,** as with #254. The seed puts no sector in a ward, so both ward accounts get `403` everywhere.
- **Medium: an old app fails on issue detail** after FIX380B. Rebuild the test phones first.
- **Low: test isolation.** New tests change `sectors.ward_id` and `sector_settings`, and restore them.
