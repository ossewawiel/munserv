---
issue: 255
story: FIX255B
title: "Every change made under a support grant leaves an audit entry"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/support, backend/src/main/kotlin/com/munserv/audit, domain/audit.md, domain/support-grant.md]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/audit/service/AuditService.kt
  - backend/src/main/kotlin/com/munserv/support/service/SupportAccessService.kt
  - backend/src/main/kotlin/com/munserv/support/api/SupportGrantActivityFilter.kt
  - backend/src/test/kotlin/com/munserv/support/api/SupportGrantActivityAuditTest.kt
  - backend/src/test/kotlin/com/munserv/audit/service/AuditServiceTest.kt
  - backend/src/test/kotlin/com/munserv/support/service/SupportAccessServiceTest.kt
  - backend/src/test/kotlin/com/munserv/support/api/SupportGrantActivityFilterTest.kt
  - domain/audit.md
  - domain/support-grant.md
tests_added:
  - SupportGrantActivityAuditTest (5 cases)
  - AuditServiceTest.should log support access activity with method, path and status
  - SupportAccessServiceTest.should audit activity under the configured super user email
  - SupportGrantActivityFilterTest.should audit after the chain when an active grant sends a change
  - SupportGrantActivityFilterTest.should not audit when the grant only reads
  - SupportGrantActivityFilterTest.should not audit when the grant is no longer active
---

# #255 · Support grant activity reaches the audit log (Backend)

Read `domain/README.md`, `domain/audit.md` and `domain/support-grant.md` first. This handoff is complete on its own. The evidence is in `254-issue-actors-and-records-investigation.md`; read it only if a step surprises you.

This is one of two handoffs for #255. It shares no file with the other, `255-FIX255-issue-history-actors-backend.md`. Write `Refs #255` in the PR body, not `Closes`: the other handoff closes the issue.

## Outcome
A community can see in the audit log every change that support staff made under a grant; today the log shows the login and nothing after it.

## Acceptance criteria
- [ ] AC1 Each `POST`, `PUT`, `PATCH` or `DELETE` request that an active support grant sends writes one `audit_logs` row with action `SUPPORT_ACCESS_ACTIVITY`, `actor_type` `SUPER_USER`, `actor_email` the configured super user, `pod_id` the grant's pod, `target_type` `SUPPORT_GRANT` and `target_id` the grant id.
- [ ] AC2 `details` holds `method`, `path` and `status`. A refused request is recorded with its `403`. The query string and the body are not recorded, because they can hold personal data.
- [ ] AC3 A `GET` under a grant, any request by an ordinary admin or a member, and a request whose grant is revoked or expired write no such row.

## Contract
None. No route, DTO or enum value changes. `SUPPORT_ACCESS_ACTIVITY` exists in `AuditAction` and in the database enum since V034, and nothing writes it. No migration.

## Steps
Write step 1 first. Run it and see the first two cases fail with zero rows.
1. `backend/src/test/kotlin/com/munserv/support/api/SupportGrantActivityAuditTest.kt` (new; `@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles("test")`, `@Import(TestContainersConfig::class)`, not `@Transactional`). Copy `grantToken`, `createFreshIssue` and the grant revoke in `@AfterEach` from `IssueAdminEndpointsAccessTest`. Select rows with `WHERE action = 'SUPPORT_ACCESS_ACTIVITY' AND target_id = ?`. Do not delete audit rows: the log is append-only, and each test has its own grant id.
   - `` `should write one audit row with method, path and status when a grant changes an issue` ``: `PATCH …/state`, answer `200`. Assert every column that AC1 and AC2 name.
   - `` `should write the row with status 403 when a grant is refused` ``: a `sector_admin` grant sends a valid body to `POST /api/v1/support-access/grants`, which needs a pod chief. An invalid body answers `400` before the role check.
   - `` `should write no row when a grant only reads` ``: `GET /api/v1/issues`.
   - `` `should write no row when an ordinary admin changes an issue` ``: count all `SUPPORT_ACCESS_ACTIVITY` rows before and after.
   - `` `should write no row when the grant is revoked` ``: revoke first, expect `401`.
2. `backend/src/main/kotlin/com/munserv/audit/service/AuditService.kt`: add `logSupportAccessActivity(superUserEmail, grantId, podId, method, path, status)`, shaped like `logSupportAccessLogin`. Test: `AuditServiceTest` `` `should log support access activity with method, path and status` ``.
3. `backend/src/main/kotlin/com/munserv/support/service/SupportAccessService.kt`: inject `BootstrapConfig` and add `auditActivity(grant: SupportGrant, method: String, path: String, status: Int)`. It calls step 2 with `bootstrapConfig.email ?: "unknown"`, the fallback `AuthService.handleSuperUserLogin` uses. Update the constructor call in `SupportAccessServiceTest` and add `` `should audit activity under the configured super user email` ``.
4. `backend/src/main/kotlin/com/munserv/support/api/SupportGrantActivityFilter.kt`: keep the `SupportGrant` from the `Granted` result. After `filterChain.doFilter`, when a grant is held and the method is not `GET`, `HEAD` or `OPTIONS`, call `auditActivity` with `request.method`, `request.requestURI` and `response.status`. Test: `SupportGrantActivityFilterTest`: `` `should audit after the chain when an active grant sends a change` ``, `` `should not audit when the grant only reads` ``, `` `should not audit when the grant is no longer active` ``.
5. `domain/audit.md`, Invariants: add "Every request that changes data under a support grant writes one `SUPPORT_ACCESS_ACTIVITY` entry with the method, path and answer status, also when it is refused." `domain/support-grant.md`, Relationships: add `SUPPORT_ACCESS_ACTIVITY` to the list of entries a grant produces.

## Do not
- Do not hang the audit write on `recordActivity`. It is throttled to one write a minute, so it would drop actions.
- Do not write the entry in `IssueService` or `VerificationService`. The filter sees every route, the ground admin and member ones included.
- Do not record reads. Whether support reads belong in the log is an open question for the owner.
- Do not edit `issue_state_history`; the other #255 handoff does.
- Do not add an endpoint to read the log. The session history view is W30.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
