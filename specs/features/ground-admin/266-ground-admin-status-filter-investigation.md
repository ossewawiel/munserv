# Investigation: the ground admin list refuses its status filter

Issue: #266 · Investigated 2026-12-25 on `e50224f` · Platform: backend · Fix handoff: `266-ground-admin-status-filter-backend.md`

## Problem
A sector admin opens Ground Admins and clicks Active. The page shows "Failed to load data". On Hold and Inactive do the same. Sector Settings asks for the active list too, gets `400`, and shows the count as `0`, so the page warns "Below minimum" for a sector with enough ground admins.

## Steps taken
1. Read `domain/ground-admin.md` (`active`, `on_hold`, `inactive`) and the contract for `listGroundAdmins`, which lists the same three values.
2. Followed the request from `GroundAdminsPage.tsx` and `SectorSettingsPage.tsx:49` through `ground-admins/api.ts` to `GroundAdminController.listGroundAdmins`.
3. Compared with `GET /messages?status=`, which works.
4. Ran a scratch copy of the backend on Testcontainers, before and after the fix.

## Root cause
`GroundAdminController.kt:506` binds the query parameter to the enum `GroundAdminStatus`. Spring converts a query string to an enum by constant name, so only `ACTIVE`, `ON_HOLD` and `INACTIVE` match. `@JsonCreator` and `@JsonValue` on `GroundAdminStatus.kt` apply to JSON bodies only.

`shared/config/EnumConverters.kt` solves this for `MessageStatus` and `MessageType` with one `Converter` bean each. `GroundAdminStatus` has none. The web and the contract are right, and the backend is wrong.

### Why no test caught it
`GroundAdminControllerTest.kt:410` sends `ACTIVE`, the Kotlin spelling. No client sends that.

## Evidence
| Call | Before | With the fix |
|---|---|---|
| `?status=active` | `400` | `200`, only `active` rows |
| `?status=on_hold` | `400` | `200`, only `on_hold` rows |
| `?status=inactive` | `400` | `200`, only `inactive` rows |
| `?status=bogus` | `400` `VALIDATION_ERROR` | `400` `VALIDATION_ERROR` |

`GroundAdminStatus` is the only enum still bound from a query parameter without a converter. The other list endpoints take a `String` or have one.

## Affected components
- Backend: `shared/config/EnumConverters.kt`, `GroundAdminControllerTest`, `GroundAdminEndpointsAccessTest`.
- Web, mobile, database, `openapi.json`: no change.

## Fix approach
Add `GroundAdminStatusConverter` beside the two existing converters. `fromString` ignores case, so `ACTIVE` keeps working.

## Open
The status chip on the Ground Admins page shows the raw text `on_hold`. `GroundAdminsPage.tsx:170` and `RevokeDialog.tsx:95` build the key `groundAdmin.status.on_hold`, and the locale file has `onHold`. This is read in code, it exists today on the All tab, and it belongs to a separate web issue.

## Risk
Low. One new bean, used by one parameter.
