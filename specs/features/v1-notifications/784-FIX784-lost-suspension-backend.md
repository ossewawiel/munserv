---
issue: 784
story: FIX784
title: "A suspension or deletion survives a change of the same person at the same moment"
platform: backend
status: completed
depends_on: [499, 451]
touches: [backend/src/main/kotlin/com/munserv/auth/repository, backend/src/main/kotlin/com/munserv/admin, backend/src/test/kotlin/com/munserv/auth, backend/src/test/kotlin/com/munserv/admin]
ui: false
user_facing: false
proves: ""
eyeball_exempt: [AC1, AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2026-12-30"
files_changed:
  - backend/src/main/kotlin/com/munserv/auth/repository/MemberEntity.kt
  - backend/src/main/kotlin/com/munserv/admin/repository/AdminEntity.kt
  - backend/src/test/kotlin/com/munserv/auth/repository/MemberSavedAtTheSameMomentTest.kt
  - backend/src/test/kotlin/com/munserv/admin/repository/AdminSavedAtTheSameMomentTest.kt
  - backend/src/test/kotlin/com/munserv/members/api/MemberSuspensionTest.kt
tests_added:
  - MemberSavedAtTheSameMomentTest (3 tests)
  - AdminSavedAtTheSameMomentTest (2 tests)
  - MemberSuspensionTest.should leave a member suspended who changes their password at the same moment
---

# FIX784 · A suspension or deletion survives a change of the same person at the same moment (Backend)

Read `domain/README.md` and `domain/member.md` first. This handoff is complete on its own. Branch `fix/784-lost-suspension`. Title `fix(backend): a suspension survives a password change at the same moment (#784)`; the PR body says `Plan step: S34` and `Closes #784`.

`AuthService.changePassword` loads the member, spends most of a second on the password hashes, and saves. Hibernate then writes every column, with the status from the start. A suspension that an administrator made in between is undone, although the answer was `204` and the email went out. By hand, 14 of 14 suspensions in the first 0.8 seconds were lost. The ground admin routes save in the same way. So do the administrators, whose deletion stands in `deleted_at`.

Every one of these services loads and saves in one transaction. So Hibernate still knows what the row held at the start, and can write only the columns that changed: `@DynamicUpdate` on the entity.

## Outcome
A change of one thing about a person never writes back an old value of another.

## Acceptance criteria
- [ ] AC1 A member is suspended while a password change of theirs is under way. Afterwards the member is `suspended`, and the new password is stored.
- [ ] AC2 The same for a deletion of the member, and for a suspension while a promotion to ground admin is under way.
- [ ] AC3 An administrator is deleted while a change of their name is under way. Afterwards `deleted_at` is still set.

## Contract
None.

## Steps
Write step 1 first and see all its tests fail.
1. Tests with the real database, without luck in the timing. Inside one `TransactionTemplate` the test loads the person through the repository, lets **another thread** change the row with `JdbcTemplate` and waits for it, and then saves the changed copy through the repository. After the transaction it reads the row with `JdbcTemplate`. New files `MemberSavedAtTheSameMomentTest.kt` beside the tests of `JpaMemberRepository` and `AdminSavedAtTheSameMomentTest.kt` beside those of the repository of the administrators. No `@Transactional` on these classes: the other thread must see the row.
2. `@DynamicUpdate` (`org.hibernate.annotations.DynamicUpdate`) on `MemberEntity` and on the entity of the table `admins`, each with one line that says what it prevents.
3. Look at each caller of `save` on the two repositories. Each must load and save in the same transaction, or the annotation does nothing. Name in your summary any caller that does not, and put `@Transactional` on it.
4. One test through the API in `MemberSuspensionTest`: change the password in one thread, suspend in another as soon as the first has started, wait for both. Whatever the order, the member is `suspended`.

When a test of step 1 still fails with the annotation, stop and report what Hibernate wrote. Do not take a row lock during the password hashes instead: `findByIdForUpdate` stays with the services that check the status.

## Do not
- Do not add a version column. A lost race would then give an error to somebody who did nothing wrong.
- Do not change the entities of other tables.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
