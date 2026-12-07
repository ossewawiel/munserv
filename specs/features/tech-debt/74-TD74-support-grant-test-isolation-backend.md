---
issue: 74
story: TD74
title: "Support grant test classes cannot collide on the seed pod's one active grant"
platform: backend
status: completed
depends_on: []
touches: [backend/src/test/kotlin/com/munserv/support, backend/src/test/kotlin/com/munserv/groundadmin/api, backend/src/test/kotlin/com/munserv/issues/api]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-07"
files_changed:
  - backend/src/test/kotlin/com/munserv/support/SeedPodGrantLock.kt
  - backend/src/test/kotlin/com/munserv/support/SeedPodGrantLockTest.kt
  - backend/src/test/kotlin/com/munserv/support/api/SupportGrantAccessRevocationTest.kt
  - backend/src/test/kotlin/com/munserv/support/api/SupportGrantSelfControllerTest.kt
  - backend/src/test/kotlin/com/munserv/support/api/SupportAccessRoleAuthorizationTest.kt
  - backend/src/test/kotlin/com/munserv/support/repository/JpaSupportGrantRepositoryTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminEndpointsAccessTest.kt
  - backend/src/test/kotlin/com/munserv/issues/api/IssueAdminEndpointsAccessTest.kt
tests_added:
  - "SeedPodGrantLockTest: should find every Spring test class that holds a support grant repository"
  - "SeedPodGrantLockTest: should lock the seed pod grant in every Spring test class that holds a support grant repository"
  - "SeedPodGrantLockTest: should leave a revoked grant untouched when revokeIfActive runs"
  - "SeedPodGrantLockTest: should save an active grant once as revoked when revokeIfActive runs"
---

# TD74 · Support grant test classes cannot collide on the seed pod's one active grant (Backend)

Read `domain/README.md` (terms: pod, support grant), `domain/pod.md` and `domain/support-grant.md`. This handoff is complete on its own. Title `test(backend): isolate support grant test classes (#74)`; the PR body says `Plan step: none` and `Closes #74`.

## Outcome
A future switch to JUnit parallel execution cannot make two test classes fight over the one active support grant the seed pod allows.

## Acceptance criteria
The issue has no checklist. AC1 is its closing sentence, verbatim; AC2 and AC3 are its other two sentences turned into checks.
- [ ] AC1: Before enabling JUnit parallel execution, either give each class its own pod fixture or move the shared setup into a per-test transactional fixture that rolls back.
- [ ] AC2: No test class that saves an active grant for the seed pod relies on an unguarded teardown; a non-transactional class revokes only when `status.canTransitionTo(REVOKED)`.
- [ ] AC3: Every class that saves or reads the seed pod's active grant holds one shared JUnit resource lock, and a test fails when a new such class omits it.

## Visual (ui stories only)
None.

## Contract
None. Test code only; `specs/contracts/openapi.json` and everything under `backend/src/main` stay byte-identical.

## Steps
Why: `uq_support_grants_one_active_per_pod` (V035) allows one `active` row per pod. The "own pod fixture" option is closed: V038 `uq_pods_single_pod` refuses a second pods row (ADR 008). So the three support API classes become `@Transactional` (each test's grant rolls back), and the two classes that must commit keep a guarded teardown. Six classes touch the seed pod's grant (pod `550e8400-e29b-41d4-a716-446655440000`), not the three the issue counted: the issue predates `GroundAdminEndpointsAccessTest` and `IssueAdminEndpointsAccessTest`, and `JpaSupportGrantRepositoryTest` asserts "no active grant". A committed grant from one class breaks a transactional insert or that assertion in another, so all six share `@ResourceLock`. Parallel execution itself stays off.

1. `backend/src/test/kotlin/com/munserv/support/SeedPodGrantLock.kt` (new, package `com.munserv.support`): `object SeedPodGrantLock` with KDoc giving the reason above in two sentences, `const val KEY = "support_grants.seed_pod_active"`, and `fun revokeIfActive(repository: SupportGrantRepository, id: SupportGrantId?)`. When `id` is not null, find the grant; save `grant.revoked(Instant.now(), null)` only when `grant.status.canTransitionTo(SupportGrantStatus.REVOKED)`. Test: step 8.
2. `backend/src/test/kotlin/com/munserv/support/api/SupportGrantAccessRevocationTest.kt`: add `@Transactional` (`org.springframework.transaction.annotation.Transactional`) and `@ResourceLock(SeedPodGrantLock.KEY)` (`org.junit.jupiter.api.parallel.ResourceLock`) to the class. Delete `createdGrantId`, the `@AfterEach tearDown` and the imports they alone used. Write one line in the class KDoc: the test transaction rolls back the grant. Test: its existing test still passes.
3. `backend/src/test/kotlin/com/munserv/support/api/SupportGrantSelfControllerTest.kt`: same change as step 2. Add a one-line class KDoc. Test: both existing tests still pass.
4. `backend/src/test/kotlin/com/munserv/support/api/SupportAccessRoleAuthorizationTest.kt`: same change as step 2; add the line to the existing KDoc. Test: all three existing tests still pass.
5. `backend/src/test/kotlin/com/munserv/groundadmin/api/GroundAdminEndpointsAccessTest.kt`: add `@ResourceLock(SeedPodGrantLock.KEY)`. In `cleanUp`, replace the `createdGrantId?.let { ... }` block with `SeedPodGrantLock.revokeIfActive(supportGrantRepository, createdGrantId)`. Keep the class non-transactional and keep its KDoc. Test: existing tests still pass.
6. `backend/src/test/kotlin/com/munserv/issues/api/IssueAdminEndpointsAccessTest.kt`: same change as step 5. Test: existing tests still pass.
7. `backend/src/test/kotlin/com/munserv/support/repository/JpaSupportGrantRepositoryTest.kt`: add `@ResourceLock(SeedPodGrantLock.KEY)` to the outer class only (`@Nested` classes run inside it). Test: existing tests still pass.
8. `backend/src/test/kotlin/com/munserv/support/SeedPodGrantLockTest.kt` (new, plain JUnit, no Spring context). Scan `com.munserv` with `ClassPathScanningCandidateComponentProvider(false)` plus `AnnotationTypeFilter` for `SpringBootTest` and `DataJpaTest`. Keep each class whose `declaredFields` include one of type `SupportGrantRepository`. Tests:
   - `should find every Spring test class that holds a support grant repository`: the kept simple names include the six classes in steps 2 to 7, so the scan cannot pass empty.
   - `should lock the seed pod grant in every Spring test class that holds a support grant repository`: each kept class has `getAnnotationsByType(ResourceLock::class.java)` with a `value` equal to `SeedPodGrantLock.KEY`; the failure message names the class.
   - `should leave a revoked grant untouched when revokeIfActive runs`: plain MockK on `SupportGrantRepository`. A grant already revoked comes back from `findById`. Verify `save` is never called. A second case: an active grant is saved once, with status `REVOKED`.

## Do not
- Do not add a second pods row or drop `uq_pods_single_pod`; the "own pod fixture" option is closed by ADR 008.
- Do not make `GroundAdminEndpointsAccessTest` or `IssueAdminEndpointsAccessTest` `@Transactional`; their KDoc explains why they commit.
- Do not enable JUnit parallel execution (`junit-platform.properties`, `systemProperty` in `build.gradle.kts`); this story only makes it safe.
- Do not use `@Isolated` or `@Execution(SAME_THREAD)`; the shared lock is the narrower tool.
- Do not touch `backend/src/main`, migrations, `SupportAccessControllerTest` (`@WebMvcTest`, mocked) or the unit tests under `support/service` and `support/domain`.
- Do not use `!!`; use `requireNotNull` in the scan test.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
test -z "$(grep -ln 'createdGrantId' backend/src/test/kotlin/com/munserv/support/api/*.kt)"
test -z "$(git diff --name-only origin/master -- backend/src/main specs/contracts)"
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
