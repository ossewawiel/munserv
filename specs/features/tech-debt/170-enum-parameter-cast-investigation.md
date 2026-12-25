# Investigation: two repository queries compare an enum column with varchar

**Issue:** #170 (same family as #166)
**Date:** 2026-12-25
**Platforms:** Backend only
**Handoff:** `170-TD170-enum-parameter-cast-backend.md`

## Problem

`IssueRepository.findByState` and `AuditLogRepository.findByPodIdAndAction` fail on every run. Neither has a caller, so nothing fails in production yet.

## Steps taken

1. Read both queries, their entities and the migrations that create the columns. The `postgres` MCP was not available, so the schema comes from the migrations.
2. Listed every entity column that maps to a Postgres enum, then every query that compares one of them with a parameter.
3. Ran both methods in a scratch copy of the backend, on Testcontainers, before and after the cast.

| Method | Today | With the cast |
|---|---|---|
| `findByState` | `ERROR: operator does not exist: issue_state = character varying` | Returns the seeded `confirmed` issue and no other state |
| `findByPodIdAndAction` | `ERROR: operator does not exist: audit_action_type = character varying` | Returns the matching entries, newest first |

## Root cause

`JpaIssueRepository.kt:24` (a derived query) and `JpaAuditLogRepository.kt:19` (JPQL) bind a Kotlin `String`, which reaches Postgres as `varchar`, while the columns are the enum types `issue_state` (V008) and `audit_action_type` (V034). Postgres has no `=` between those types; the entities' `@ColumnTransformer(write = "?::...")` casts written values only, not query parameters.

## The other queries

| Query | Column type | Verdict |
|---|---|---|
| `JpaMemberRepository`, `JpaAdminRepository`, `MessageRepository` by status, role or type | Postgres enum | Correct: native query with `CAST` |
| `findOpenIssues`, `countUnread` | Postgres enum | Correct: compared with literals, which Postgres converts |
| `JpaIssueVerificationRepository` by status or type | `VARCHAR(20)` (V021) | Correct |
| `JpaGroundAdminApplicationRepository` by status | `VARCHAR(20)` (V022) | Correct |
| `JpaSupportGrantRepository.findByPodIdAndStatus` | `VARCHAR(20)` (V035) | Correct |

These two are the only ones left.

## Affected components

Backend: `JpaIssueRepository.kt`, `JpaAuditLogRepository.kt`. No route, DTO, migration or client changes.

## Fix approach

Native queries with `CAST(:state AS issue_state)` and `CAST(:action AS audit_action_type)`, as in `JpaMemberRepository.findBySectorIdAndStatus`. Neither Impl class has a repository test today, so each gets one, on Testcontainers.

## Risk

- **Low.** No callers.
- `findByState` returns soft-deleted issues, as it does today. Its first caller must decide whether that is right.

## Open

`VerificationService.triggerAutoVerification` has no caller, so the sector verification modes have no effect. The issue notes it as related. Whether to connect or remove it is a product decision, and it has no issue of its own that this investigation found.
