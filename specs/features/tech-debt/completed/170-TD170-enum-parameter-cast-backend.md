---
issue: 170
story: TD170
title: "findByState and findByPodIdAndAction run against their Postgres enum columns"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/issues/repository, backend/src/main/kotlin/com/munserv/audit/repository, backend/src/test/kotlin/com/munserv/issues/repository, backend/src/test/kotlin/com/munserv/audit/repository]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/issues/repository/JpaIssueRepository.kt
  - backend/src/main/kotlin/com/munserv/audit/repository/JpaAuditLogRepository.kt
  - backend/src/test/kotlin/com/munserv/issues/repository/JpaIssueRepositoryTest.kt
  - backend/src/test/kotlin/com/munserv/audit/repository/JpaAuditLogRepositoryTest.kt
tests_added:
  - JpaIssueRepositoryTest.should return only issues in the given state when finding by state
  - JpaAuditLogRepositoryTest.should return only the given action newest first when finding by pod and action
---

# TD170 · findByState and findByPodIdAndAction run against their Postgres enum columns (Backend)

Read `domain/README.md` (terms: issue, issue state, audit). This handoff is complete on its own; the evidence is in `170-enum-parameter-cast-investigation.md`. Title `fix(backend): cast enum parameters in two repository queries (#170)`; the PR body says `Plan step: none` and `Closes #170`.

## Outcome
The first caller of either query gets rows instead of `operator does not exist: issue_state = character varying`.

## Acceptance criteria
The issue has no checklist; these come from its Fix section.
- [ ] AC1: `IssueRepository.findByState` returns the issues in the given state, and only those, from a real PostgreSQL database.
- [ ] AC2: `AuditLogRepository.findByPodIdAndAction` returns the entries with the given action, and only those, newest first, from a real PostgreSQL database.
- [ ] AC3: Each query has a repository test that runs it on Testcontainers.

## Visual (ui stories only)
None.

## Contract
None. No route or DTO changes; `specs/contracts/openapi.json` stays as it is.

## Steps
Why: `issues.state` is of type `issue_state` and `audit_logs.action` is of type `audit_action_type`. Hibernate binds the Kotlin `String` as `varchar`, and Postgres has no `=` between those types. The repo already solves this with a native query and `CAST(:x AS enum_type)`; copy `JpaMemberRepository.kt`, `findBySectorIdAndStatus`.

Both test classes use the header of `backend/src/test/kotlin/com/munserv/support/repository/JpaSupportGrantRepositoryTest.kt`: `@DataJpaTest`, `@ActiveProfiles("test")`, `@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)`, `@Import(TestContainersConfig::class, <the Impl class>::class)`. Write both tests and see both fail with `operator does not exist` before step 3.

1. `backend/src/test/kotlin/com/munserv/issues/repository/JpaIssueRepositoryTest.kt` (new, imports `JpaIssueRepositoryImpl`). Test `` `should return only issues in the given state when finding by state` ``: call `repository.findByState(IssueState.Confirmed)`. The ids contain the seeded issue `550e8400-e29b-41d4-a716-446655440101` (V008), and the set of states is exactly `setOf(IssueState.Confirmed)`.
2. `backend/src/test/kotlin/com/munserv/audit/repository/JpaAuditLogRepositoryTest.kt` (new, imports `JpaAuditLogRepositoryImpl`). Test `` `should return only the given action newest first when finding by pod and action` ``: for the seed pod `550e8400-e29b-41d4-a716-446655440000`, save a `SUPPORT_ACCESS_LOGIN` entry at 10:00, a `SUPPORT_ACCESS_GRANTED` entry at 11:00 and a `SUPPORT_ACCESS_LOGIN` entry at 12:00. Use fixed `Instant`s, and give each entry a `details` map so the `jsonb` column is read back too. `findByPodIdAndAction(podId, AuditAction.SUPPORT_ACCESS_LOGIN)` equals `listOf(entryAt12, entryAt10)`.
3. `backend/src/main/kotlin/com/munserv/issues/repository/JpaIssueRepository.kt`: annotate `IssueJpaRepository.findByState`. Test: step 1 passes.
   ```kotlin
   @Query(
       value = "SELECT i.* FROM issues i WHERE i.state = CAST(:state AS issue_state)",
       nativeQuery = true,
   )
   ```
4. `backend/src/main/kotlin/com/munserv/audit/repository/JpaAuditLogRepository.kt`: replace the JPQL `@Query` on `AuditLogJpaRepository.findByPodIdAndAction`. Test: step 2 passes.
   ```kotlin
   @Query(
       value = """
           SELECT a.* FROM audit_logs a
           WHERE a.pod_id = :podId
           AND a.action = CAST(:action AS audit_action_type)
           ORDER BY a.created_at DESC
       """,
       nativeQuery = true,
   )
   ```

## Do not
- Do not delete either method, although neither has a caller today; that was decided.
- Do not write the cast in JPQL or cast the column to text. The native form matches the repo and lets Postgres use the enum index.
- Do not add a `deleted_at` filter to `findByState`; it has none today, and its first caller decides.
- Do not touch the other `findBy...Status` queries. Their columns are `VARCHAR` (V021, V022, V035) and they work.
- Do not write a migration, set `stringtype=unspecified` on the JDBC URL or change the entities.
- Do not touch `VerificationService.triggerAutoVerification`, which the issue mentions only as related.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
test -z "$(git diff --name-only origin/master -- specs/contracts backend/src/main/resources)"
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
