---
issue: 58
story: TD58
title: "One pod per deployment is an enforced invariant"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/pod/repository, backend/src/main/kotlin/com/munserv/auth/service, backend/src/main/kotlin/com/munserv/bootstrap/api, backend/src/main/resources/db/migration, domain, specs/architecture/decisions]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-30"
files_changed:
  - backend/src/main/kotlin/com/munserv/pod/repository/PodRepository.kt
  - backend/src/main/kotlin/com/munserv/pod/repository/JpaPodRepository.kt
  - backend/src/main/kotlin/com/munserv/auth/service/AuthService.kt
  - backend/src/main/kotlin/com/munserv/bootstrap/api/BootstrapController.kt
  - backend/src/main/resources/db/migration/V038__enforce_single_pod.sql
  - backend/src/test/kotlin/com/munserv/auth/service/AuthServiceTest.kt
  - backend/src/test/kotlin/com/munserv/pod/repository/PodRepositoryTest.kt
  - domain/pod.md
  - specs/architecture/decisions/008-one-pod-per-deployment.md
  - specs/architecture/decisions/README.md
tests_added:
  - "PodRepositoryTest: should return the seed pod when findCurrent is called"
  - "PodRepositoryTest: should refuse a second pod when one pod exists"
---

# TD58 · One pod per deployment is an enforced invariant (Backend)

Read `domain/README.md`, `domain/pod.md` and `domain/bootstrap.md` first. This handoff is complete on its own. Title `refactor(backend): enforce one pod per deployment (#58)`; the PR body says `Plan step: none` and `Closes #58`.

## Outcome
The rule "a deployment holds exactly one pod" is written down in an ADR, enforced by the database, and named in the code, so no "MVP" comment hides it.

## Acceptance criteria
- [ ] AC1: Decide via ADR: one pod per deployment is an invariant, or multi-pod is supported
- [ ] AC2: Code reflects the decision; no 'MVP' comments remain

Decided for this story: **invariant**. `domain/pod.md` defines a pod as one deployment with its own database, and `specs/requirements/v1.md` lists multi-pod under "After v1". A later multi-pod story supersedes the ADR.

## Visual (ui stories only)
None.

## Contract
None. No route, DTO or response body changes; `specs/contracts/openapi.json` must stay byte-identical.

## Steps
Today two callers read "the current pod" with `PodRepository.findFirst()` (oldest row): `AuthService.adminLogin` and `BootstrapController.createPodChief`. Every `/pod/*` controller resolves the pod from the admin through `PodIdResolver`; leave those alone. The only pod row is the V003 seed `550e8400-e29b-41d4-a716-446655440000`; no test inserts another.

1. `specs/architecture/decisions/008-one-pod-per-deployment.md` (new, ADR template in `specs/architecture/decisions/README.md`, Status Accepted, date 2026-11-30). Context: auth and bootstrap read the oldest pod row and called it MVP. Decision: a deployment holds exactly one pod; unique index `uq_pods_single_pod` refuses a second row; code reads it with `PodRepository.findCurrent()`. Consequences: no pod id needed on login or bootstrap; multi-pod (After v1) needs a new ADR, a pod id on login and dropping the index. Add the row `| 008 | [One pod per deployment](008-one-pod-per-deployment.md) | Accepted | 2026-11 |` to the README table. Test: none (docs).
2. `backend/src/main/resources/db/migration/V038__enforce_single_pod.sql` (new; header comment like V003, one statement): `CREATE UNIQUE INDEX uq_pods_single_pod ON pods ((true));` with the rollback comment `-- Rollback: DROP INDEX uq_pods_single_pod;`. Check first that V037 is still the highest number; if not, take the next one. Test: step 3.
3. `backend/src/main/kotlin/com/munserv/pod/repository/PodRepository.kt` and `JpaPodRepository.kt`: rename `findFirst()` to `findCurrent(): Pod?`, KDoc "The deployment's one pod (ADR 008); null before the seed pod exists." Implement as `springDataRepository.findAll().singleOrNull()?.toDomain()` and delete `findFirstByOrderByCreatedAtAsc` with its MVP KDoc. Test: `backend/src/test/kotlin/com/munserv/pod/repository/PodRepositoryTest.kt` (new; annotations as `wards/repository/WardRepositoryTest.kt`): `should return the seed pod when findCurrent is called` (id `...440000`); `should refuse a second pod when one pod exists` (save a `Pod` with `PodId.generate()`, `shouldThrow<org.springframework.dao.DataAccessException>`, assert `mostSpecificCause.message` contains `uq_pods_single_pod`, then `findCurrent()` still returns the seed id).
4. `backend/src/main/kotlin/com/munserv/auth/service/AuthService.kt`: in `adminLogin` replace the MVP comment and `findFirst()` with `podRepository.findCurrent()` and the comment `// One pod per deployment (ADR 008)`. Test: `backend/src/test/kotlin/com/munserv/auth/service/AuthServiceTest.kt`: change both `findFirst()` mocks to `findCurrent()` and the line-71 comment to `// Default: no pod row yet`; the existing tests must pass unchanged otherwise.
5. `backend/src/main/kotlin/com/munserv/bootstrap/api/BootstrapController.kt`: in `createPodChief` replace the MVP comment and `findFirst()` the same way. Keep the `no_pod` 500 body as it is. Test: `./gradlew test` (contract test proves no shape change).
6. `domain/pod.md`: replace the first Invariants bullet with "A deployment holds exactly one pod (ADR 008). The unique index `uq_pods_single_pod` refuses a second row; code reads it with `PodRepository.findCurrent()`." Add "ADR 008 (one pod per deployment)" to Decided by. Test: `python3 scripts/validate-domain-language.py` exits 0.

## Do not
- Do not build multi-pod support, add a pod id to the login or bootstrap request, or change any DTO.
- Do not touch `PodIdResolver` or the `getCurrentPodId()` helpers in the `/pod/*` and `wards` controllers; they read the admin's pod and are correct.
- Do not edit merged migrations (V003) or remove the seed pod row.
- Do not change the `no_pod` error code or HTTP status in `BootstrapController`.
- Do not touch web, mobile or `specs/contracts/openapi.json`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/validate-domain-language.py
test -z "$(grep -rn 'MVP' backend/src)"
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
