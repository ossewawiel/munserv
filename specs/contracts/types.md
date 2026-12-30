# Shared Types

> **Full code**: See [archive/MVP_Development_Guide.md §3](../archive/MVP_Development_Guide.md) for TypeScript interfaces and Dart/Freezed classes.

## Member

| Field | Type | Notes |
|-------|------|-------|
| id | MemberId | UUID |
| phone | string | E.164 format |
| name | string | Display name |
| role | MemberRole | enum |
| sectorId | SectorId | Assigned sector |
| createdAt | DateTime | ISO 8601 |
| noticeToAccept | string | Current privacy notice version, on `GET /members/me` only and left out once the member has a consent for it; accept it with `POST /members/me/consents` |

## Issue

| Field | Type | Notes |
|-------|------|-------|
| id | IssueId | UUID |
| title | string | max 100 chars |
| description | string? | optional, max 1000 |
| state | IssueState | enum |
| typeId | IssueTypeId | Category |
| location | GeoPoint | lat/lng |
| photos | Photo[] | max 5 |
| reporterId | MemberId? | Admins only; left out for members |
| sectorId | SectorId | Where located |
| heat | number | Priority score |
| createdAt | DateTime | ISO 8601 |
| updatedAt | DateTime | ISO 8601 |
| stateHistory | StateHistoryEntry[] | State change audit trail (detail view only) |

## StateHistoryEntry

| Field | Type | Notes |
|-------|------|-------|
| state | IssueState | State after transition |
| changedAt | DateTime | ISO 8601 timestamp |
| changedBy | string? | Admin name (null for system and for a support grant) |
| note | string? | Optional note explaining change |

## Sector

| Field | Type | Notes |
|-------|------|-------|
| id | SectorId | UUID |
| name | string | Display name |
| boundary | GeoPolygon | Geographic area |

## GeoPoint

| Field | Type | Notes |
|-------|------|-------|
| lat | number | -90 to 90 |
| lng | number | -180 to 180 |

## SectorSettings

| Field | Type | Notes |
|-------|------|-------|
| id | SectorSettingsId | UUID |
| sectorId | SectorId | Parent sector |
| newIssueVerificationMode | VerificationMode | enum |
| fixVerificationMode | VerificationMode | enum |
| daysFixedBeforeClosed | number | 1-365 days |
| minimumGroundAdmins | number | 0-100 |
| createdAt | DateTime | ISO 8601 |
| updatedAt | DateTime | ISO 8601 |

## Photo

| Field | Type | Notes |
|-------|------|-------|
| id | PhotoId | UUID |
| url | string | Storage URL |
| thumbnailUrl | string | Thumbnail URL |
| sortOrder | int | Display order |
| createdAt | DateTime | ISO 8601 upload time |
| check | PhotoCheck | optional; only when an administrator or a support grant lists the photos |

`PhotoCheck`: `place` and `time` are `photo_check_result` (`matches`, `differs`, `unknown`); `distanceMeters` (int, left out when the place is unknown); `minutesBeforeUpload` (int, left out when the time is unknown, counted to the moment the member submitted the photo, negative when taken after it). The upload takes an optional `submittedAt` (DateTime) that no answer gives back. The place a photo was taken is never sent.

## Message

| Field | Type | Notes |
|-------|------|-------|
| id | MessageId | UUID |
| type | MessageType | enum |
| title | string | max 200 chars |
| body | string | Message content |
| recipientId | UUID | Member or Admin ID |
| recipientType | string | "member" or "admin" |
| senderId | UUID? | Optional sender |
| senderType | string? | "member", "admin", "system" |
| status | MessageStatus | enum |
| actionType | string? | Action type for actionable messages |
| relatedEntityId | UUID? | Related entity (issue, application) |
| relatedEntityType | string? | Type of related entity |
| actionResult | string? | Result after action performed |
| metadata | object? | Additional JSON data |
| createdAt | DateTime | ISO 8601 |
| readAt | DateTime? | When marked as read |
| actionedAt | DateTime? | When action performed |
| expiresAt | DateTime? | Optional expiration |

## SupportGrant

Temporary super user access to a pod. See [`domain/support-grant.md`](../../domain/support-grant.md).

| Field | Type | Notes |
|-------|------|-------|
| id | SupportGrantId | UUID |
| grantedRole | AdminRole | Strictly below pod_chief |
| purpose | string | 10-500 chars, required |
| status | SupportGrantStatus | enum |
| grantedBy | AdminId | Pod chief who issued it |
| grantedByName | string | Display name of the pod chief |
| grantedAt | DateTime | ISO 8601 |
| expiresAt | DateTime | grantedAt or lastActivity + 1 hour |
| lastActivity | DateTime? | Null until the super user acts |
| revokedAt | DateTime? | Set when status is revoked |
| expiredAt | DateTime? | Set when status is expired |

### SupportGrantStatus
@enum @serialization(snake_case)

| Value | Description |
|-------|-------------|
| active | Super user may log in |
| expired | Idle for an hour; terminal |
| revoked | Ended by the pod chief or by logout; terminal |

### SupportGrantInfo

Carried as `profile.supportGrant` on the `AdminLoginResponse` returned by `POST /auth/admin/login`
when the super user logs in under an active grant instead of via bootstrap. See
[`domain/support-grant.md`](../../domain/support-grant.md).

| Field | Type | Notes |
|-------|------|-------|
| grantId | SupportGrantId | UUID; also the JWT subject for this login |
| grantedRole | AdminRole | The role carried by the minted token, never super_user |
| expiresAt | DateTime | The grant's own, server-owned, sliding expiry |

## AiAccount

The pod's own account at the AI provider, pod chief only. See [`domain/ai-helper.md`](../../domain/ai-helper.md).

| Field | Type | Notes |
|-------|------|-------|
| key.state | AiKeyState | enum |
| key.lastFour | string? | Last four characters of the key; absent for `none`. The key itself is never sent |
| key.savedAt | DateTime? | ISO 8601; absent for `none` |
| canSaveKey | boolean | False when the server has no `AI_KEY_SECRET` |
| dailyLimitUsd | decimal | 0.10 to 100.00, whole cents; 1.00 without a choice |

### AiKeyState
@enum @serialization(snake_case)

| Value | Description |
|-------|-------------|
| none | No key is saved |
| ready | A key is saved and can be read |
| unreadable | The server secret changed or is gone; save the key again |
| refused | The AI service refused the key; ends when a test works or a key is saved |

### AiAccount spend and helpers

| Field | Type | Notes |
|-------|------|-------|
| spentTodayUsd | decimal | What today's calls have cost; a day is a calendar day in the pod's time zone |
| helpers.on | boolean | Whether the helpers ask the AI service |
| helpers.reason | AiOffReason? | enum; absent when `on` is true |

### AiOffReason
@enum @serialization(snake_case)

Where several hold, the first in this order is told.

| Value | Description |
|-------|-------------|
| no_key | No key is saved |
| key_unreadable | The saved key cannot be read |
| privacy_notice | The privacy notice does not name Anthropic in every language |
| key_refused | The AI service refused the key |
| limit_reached | The daily AI limit has no room for the next call |

### AiKeyTestResult
@enum @serialization(snake_case)

Answer of `POST /api/v1/pod/ai/key/test`, as `result`.

| Value | Description |
|-------|-------------|
| works | The AI service answered |
| no_key | No key is saved |
| key_unreadable | The saved key cannot be read |
| refused | The AI service refused the key |
| no_credit | The account at the AI service has no credit |
| limit_reached | The daily AI limit has no room for the test |
| unreachable | The AI service did not answer, or was too busy |

### AiHelper
@enum @serialization(snake_case)

Kept by the backend for each call; no route sends it.

| Value | Description |
|-------|-------------|
| photo_check | The photo check |
| report_suggestion | The report suggestion |
| duplicate_hint | The duplicate hint |
| key_test | The pod chief's test of the key |

### AiCallResult
@enum @serialization(snake_case)

Kept by the backend for each call; no route sends it.

| Value | Description |
|-------|-------------|
| answer | The service answered |
| no_answer | The service declined, or cut the answer off |
| key_refused | The service refused the key |
| no_credit | No credit |
| busy | The service was too busy |
| failed | No usable reply |

---

## Enums

> **Type Generation:** Enums with `@generate` annotations can be auto-generated using `/generate-types` or `./scripts/generate-types.sh`.
> All enum values use **snake_case** for JSON serialization.

### IssueState
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| reported | Initial state |
| confirmed | Verified by admin |
| in_progress | Being addressed |
| fixed | Resolved |
| rejected | Not valid |

### MemberRole
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| member | Regular user |
| admin | Administrator |

### VerificationMode
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| all_notified | All Ground Admins notified simultaneously |
| admin_assigns | Sector Admin manually assigns verification |
| nearest_auto | Nearest Ground Admin auto-assigned |
| first_come | First Ground Admin to accept |

### MessageType
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| ground_admin_invitation | Invitation to become Ground Admin |
| ground_admin_application | Application to become Ground Admin |
| ground_admin_approved | Application/invitation approved |
| ground_admin_declined | Application/invitation declined |
| ground_admin_invitation_declined | Member declined invitation |
| ground_admin_revocation | Ground Admin status revoked |
| ground_admin_stepdown_request | Request to step down |
| verify_new_issue | Request to verify new issue |
| verify_fix | Request to verify fix |
| member_registration | New member registration notification |
| monthly_report | Monthly activity report |
| admin_welcome | Welcome message with initial tasks for a new administrator |

### MessageStatus
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| unread | Not yet read |
| read | Marked as read |
| actioned | Action performed |
| dismissed | Dismissed by recipient |

### GroundAdminStatus
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| pending | Awaiting approval |
| approved | Active ground admin |
| rejected | Application denied |
| revoked | Access removed |

### VerificationReason
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| new_issue | Verify new issue report |
| fix_verification | Verify issue has been fixed |

### NoticeLanguage
@enum @generate(kotlin, typescript, dart)
@serialization(snake_case)

| Value | Description |
|-------|-------------|
| en | English |
| af | Afrikaans |
| zu | isiZulu |

---

## ID Types

All IDs are UUID v4 wrapped in type-safe wrappers:

- `MemberId` - Member identifier
- `IssueId` - Issue identifier
- `SectorId` - Sector identifier
- `SectorSettingsId` - Sector settings identifier
- `IssueTypeId` - Issue type identifier
- `PhotoId` - Photo identifier
- `MessageId` - Message identifier
- `SupportGrantId` - Support grant identifier
