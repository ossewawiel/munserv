---
issue: 426
story: B40
title: "A new database holds an empty pod"
platform: backend
status: pending
depends_on: [395]
touches: [backend/src/main/resources, backend/src/main/kotlin/com/munserv/bootstrap, infrastructure/CLAUDE.md, README.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B40 · A new database holds an empty pod (Backend)

Read `domain/README.md`, `domain/pod.md` and `domain/bootstrap.md` first. This handoff is complete on its own.

Migrations `V003` to `V037` put demo data in every database: a pod, two sectors, a ward, a member, six administrators with published passwords, five issues. A real pod would start with all of it. And `SUPER_USER_EMAIL` and `SUPER_USER_PASSWORD` do nothing, because `application.yml` never reads them.

`depends_on` 395: after it, a backend without the local profile does not start without `JWT_SECRET`. That keeps a bare `./gradlew bootRun` from emptying a developer's database.

## Outcome
A backend outside the local profile starts on an empty database with one empty pod, and the super user can create the pod chief.

## Acceptance criteria
- [ ] AC1 Outside the local profile, a new database holds after its migrations one pod named `New pod`, and no ward, sector, member, administrator, issue, photo or sector settings.
- [ ] AC2 With the local profile, and in the tests, the demo data stays as it is today.
- [ ] AC3 When rows that are not demo data point to demo rows, the migration fails, nothing is deleted and the backend does not start.
- [ ] AC4 `SUPER_USER_EMAIL`, `SUPER_USER_PASSWORD` and `BOOTSTRAP_SUPER_USER_ENABLED` set the super user outside the local profile, as the infrastructure card says.
- [ ] AC5 On the empty pod the super user logs in, creates the pod chief, and the pod chief logs in with the password from the mail.

## Contract
None.

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/FreshDatabaseTest.kt` (new; the class annotations of `AdminManagementWardScopeTest`, with `@SpringBootTest(properties = ["spring.flyway.placeholders.demo-data=remove"])`). The property gives the test its own context, and so its own container.
   - `` `should hold one empty pod when demo data is removed` ``: count the rows of `pods`, `wards`, `sectors`, `members`, `admins`, `issues`, `issue_photos`, `issue_state_history`, `sector_settings`. One pod, named `New pod`, display name `Munserv Pod New pod`, `uses_wards` false. Everything else is 0.
   - `` `should let the super user create the first pod chief on an empty pod` ``: set `bootstrap.super-user.*` as test properties and mock the mail sender as `WebRegistrationApiContractTest` does. Log in through `POST /api/v1/auth/admin/login`, create the pod chief through the route in `BootstrapController`, read the temporary password from the captured mail, and log in with it.
2. `backend/src/test/kotlin/com/munserv/RemoveDemoDataMigrationTest.kt` (new; no Spring context). Start a container of the image in `TestContainersConfig` and run `Flyway.configure()` against it. Migrate to the version before the new one, insert a member of your own in sector `…0001`, then migrate on with `demo-data=remove`. The migration throws, and every row is still there. A second case with `demo-data=keep` changes no row.
3. `backend/src/main/resources/db/migration/V0NN__remove_demo_data.sql` (the next free number on master). One `DO` block that does nothing unless `'${demo-data}' = 'remove'`:
   1. When a demo sector or administrator exists, and so does a ward, sector, member, administrator or issue that is not demo data, `RAISE EXCEPTION 'Demo data is mixed with real data; remove it by hand'`.
   2. Delete by id, never by name: issues `…0100` to `…0104` (photos, history and verifications go with them), member `…0010`, administrators `…0020`, `…0021`, `…0031` to `…0034`, sectors `…0001` and `…0002`, ward `…0030`. All ids start with `550e8400-e29b-41d4-a716-44665544`.
   3. Update the pod row when its name is still `MunServ Development Pod`: `New pod`, `Munserv Pod New pod`, `uses_wards` false. Keep the row: login and bootstrap need it.
4. `backend/src/main/resources/application.yml`: `spring.flyway.placeholders.demo-data: remove` in the base document, `keep` in the `local` document at the end. `backend/src/test/resources/application-test.yml`: `keep`.
5. `application.yml`, base document: `bootstrap.super-user` with `enabled: ${BOOTSTRAP_SUPER_USER_ENABLED:false}`, `email: ${SUPER_USER_EMAIL:}` and `password: ${SUPER_USER_PASSWORD:}`. Test: `BootstrapConfigTest`, a case that loads `application.yml` with the three variables set and no profile, and one with none set, where `isConfigured()` is false.
6. `infrastructure/CLAUDE.md`: a line that says that demo data exists only under the local profile. `README.md`, `backend/README.md`, `backend/CLAUDE.md` and the table in the root `CLAUDE.md`: the start command is `SPRING_PROFILES_ACTIVE=local ./gradlew bootRun`, where B16 has not changed it already.

## Do not
- Do not edit an old migration. Flyway refuses a changed checksum on every existing database.
- Do not move the demo rows to a second migration folder. Existing databases have the old versions in their history.
- Do not open `application-local.yml`. The project settings deny it, and this story does not need it.
- Do not make the pod's id or the pod row disappear. `PodRepository.findCurrent()` needs the row.
- Do not change how mail is sent. A pod needs a working mail server before its first pod chief; that belongs to M5 and M8.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
