# Ground admin

## Definition
A trusted member who verifies issues and fixes on the ground for their sector. This is the implemented name for what the early spec called a community administrator.

## Why it exists
Sector administrators need eyes on the street. Ground admins are members with extra trust and no web access.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.groundadmin.domain.GroundAdminApplication`, `ApplicationStatus`, `ApplicationType`, `GroundAdminStatus`, flags on `Member` (`isGroundAdmin`, `isCurrentGroundAdmin`, `groundAdminStatus`, `groundAdminSince`, `groundAdminResponseRate`) |
| Database | `ground_admin_applications`, enum `ground_admin_status`, columns on `members` |
| TypeScript | `GroundAdmin`, `GroundAdminStatus`, `GroundAdminApplication` |
| Dart | `GroundAdminStatus`, ground admin pages |

## Becoming one
Two paths, both recorded as a `GroundAdminApplication`:
- `application`: the member applies; a sector admin approves or declines.
- `invitation`: a sector admin invites; the member accepts or declines.

Application status: `pending` → `approved` | `declined` (application path) or `accepted` | `rejected` (invitation path); `withdrawn` when the member pulls out.

## Status once active
`ground_admin_status`: `active` (receives requests), `on_hold` (paused for low response rate), `inactive` (stepped down or revoked).

## Invariants
- A ground admin is always also a [member](member.md) of the same sector.
- Only an active member can apply or be invited.
- A sector's minimum number of ground admins is a sector setting; the portal warns below it.
- Revocation and step-down produce [messages](message.md).
- Revocation and an approved step-down expire the pending [verifications](verification.md) assigned to that person, so the issue can be sent to someone else.
- A sector admin's approval of a step-down request ends the role with status `inactive`; a rejection leaves the role unchanged. Only an admin whose area holds the member's sector can approve. A request from before the current term has no effect.
- [Erasure](personal-data.md) of the member ends the role without a message, expires the pending verifications assigned to them, and deletes their applications.
- An ended role keeps `is_ground_admin = true` with status `inactive`; the member returns only through a new application or invitation. `isCurrentGroundAdmin` is true only while the flag is set and the status is not `inactive`.
- Suspending a member ends the role through the revoke path, and withdraws an open application or invitation. Reinstating does not bring either back.
- Only an admin whose area holds the member's sector may invite, approve, decline, revoke, pause or list ground admins there.

## Relationships
- Is a [member](member.md); belongs to a [sector](sector.md); handles [verifications](verification.md).

## Say / do not say
- Say **ground admin**. Do not say "community administrator", "community admin" or "verifier".

## Decided by
Ground admin lifecycle and messaging feature (January 2026), V013, V018, V022.
