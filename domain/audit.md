# Audit

## Definition
The append-only log of super user and support-access actions, of the export and erasure of member data, and of changes to the pod's AI account.

## Why it exists
Central Authority staff can reach into any pod for support. Communities own their data, so every such action must be visible to them afterwards. The same holds when somebody exports or erases a member's data.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.audit.domain.AuditLog`, `AuditAction`, `AuditActorType`, `AuditService` |
| Database | `audit_logs`, enum `audit_action_type` |
| TypeScript | none yet (session history view is story W30) |
| Dart | none |

## Values
`SUPER_USER_LOGIN_SUCCESS`, `SUPER_USER_LOGIN_FAILURE`, `POD_CHIEF_CREATED`, `SUPPORT_ACCESS_GRANTED`, `SUPPORT_ACCESS_REVOKED`, `SUPPORT_ACCESS_EXPIRED`, `SUPPORT_ACCESS_LOGIN`, `SUPPORT_ACCESS_ACTIVITY`, `AI_KEY_SAVED`, `AI_KEY_REMOVED`, `AI_LIMIT_CHANGED`, `AI_KEY_TESTED`. The pod chief is the actor of the four `AI_` actions; `AI_KEY_TESTED` is written from story B119 on.

Stories B55 and B57 add `MEMBER_ERASED` and `MEMBER_DATA_EXPORTED`, and the actor types `ADMIN` and `MEMBER`.

These are the only wire values written in `UPPER_CASE`; they predate the snake_case rule and are kept for compatibility.

## Invariants
- Rows are never updated or deleted.
- Every request that changes data under a support grant writes one `SUPPORT_ACCESS_ACTIVITY` entry with the method, path and answer status, also when it is refused.
- An entry about the [AI key](ai-helper.md) never holds the key, not even its last four characters.
- Every entry records actor type, actor, action, timestamp and a detail payload.
- An entry about a member holds the member's id and never a name, email or phone. When the member is the actor, the entry has no actor email.

## Say / do not say
- Say **audit log**. Application logs are not the audit log, and issue state history is a different record.

## Decided by
Story B7, issue #48; V034.
