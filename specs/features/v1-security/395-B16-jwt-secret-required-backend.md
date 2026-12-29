---
issue: 395
story: B16
title: "The backend refuses to start without its own token secret"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/resources/application.yml, backend/src/test/resources/application-test.yml, backend/src/main/kotlin/com/munserv/auth/service, infrastructure/CLAUDE.md, specs/operations/environments.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [backend/src/main/kotlin/com/munserv/auth/service/JwtService.kt, backend/src/main/resources/application.yml, backend/src/test/kotlin/com/munserv/auth/service/JwtSecretConfigTest.kt, backend/src/test/kotlin/com/munserv/shared/config/SecurityConfigTest.kt, backend/src/test/resources/application-test.yml, infrastructure/CLAUDE.md, specs/operations/environments.md]
tests_added: [backend/src/test/kotlin/com/munserv/auth/service/JwtSecretConfigTest.kt, "SecurityConfigTest: should answer 401 when the token is signed with the old built-in secret"]
---

# B16 · The backend refuses to start without its own token secret (Backend)

Read `domain/README.md` and `domain/pod.md` first. This handoff is complete on its own.

Today `JWT_SECRET` has no effect. `application.yml` puts it in `jwt.secret`, and `JwtService` reads `munserv.jwt.secret`, which nothing sets. Every backend therefore signs with the default value in `JwtService.kt`, and that file is public.

## Outcome
A pod signs tokens with its own `JWT_SECRET`, and a backend outside the local profile does not start without one.

## Acceptance criteria
- [ ] AC1 Outside the local profile and without `JWT_SECRET`, the app stops at start, and the error names `JWT_SECRET`.
- [ ] AC2 With a `JWT_SECRET` shorter than 32 bytes, the app stops at start. The error gives the smallest length and does not show the value.
- [ ] AC3 The value of `JWT_SECRET` signs the tokens. A token signed with the old built-in value gets `401`.
- [ ] AC4 With the local profile and no `JWT_SECRET`, the app starts with the development value from `application.yml`.
- [ ] AC5 No Kotlin file and no base setting holds a secret. Tokens live as long as today: 15 minutes for access, 7 days for refresh.

## Contract
None. No route or DTO changes.

## Steps
Write step 1 first and see AC1, AC2 and AC3 fail.
1. `backend/src/test/kotlin/com/munserv/auth/service/JwtSecretConfigTest.kt` (new, no database). Use `ApplicationContextRunner` with `ConfigDataApplicationContextInitializer`, `AutoConfigurations.of(PropertyPlaceholderAutoConfiguration::class.java)`, a `Clock` bean and `JwtService`. Without that auto-configuration an unknown placeholder passes in silence and the test proves nothing. Skip the class with `Assumptions` when the machine sets `JWT_SECRET`, as `CorsProfileConfigTest` does.
   - `` `should not start when no profile is active and JWT_SECRET is missing` ``: the failure's causes name `JWT_SECRET`.
   - `` `should not start when JWT_SECRET is shorter than 32 bytes` ``: the message holds `32` and not the value.
   - `` `should sign with JWT_SECRET when it is set` ``: a token from the bean validates in a `JwtService` built with the same value, and not in one built with another.
   - `` `should start with the development value when the local profile is active` ``.
2. `backend/src/main/resources/application.yml`:
   - Delete the `jwt:` and `otp:` blocks. No code reads them. Their lifetimes (24 hours, 90 days) were never in use, so do not carry them over.
   - Base document: `munserv.jwt.secret: ${JWT_SECRET}`, with no default.
   - `local` document at the end of the file: `munserv.jwt.secret: ${JWT_SECRET:<development value>}`, with a value of 32 bytes or more that says it is for development.
3. `backend/src/main/kotlin/com/munserv/auth/service/JwtService.kt`: `@Value("\${munserv.jwt.secret}")` without a default. In `init`, before the key is made, `require` 32 bytes with the message `JWT_SECRET must be at least 32 bytes long`. Leave both `*-ttl` defaults.
4. `backend/src/test/resources/application-test.yml`: add `munserv.jwt.secret` with a test value of 32 bytes or more.
5. `backend/src/test/kotlin/com/munserv/shared/config/SecurityConfigTest.kt`: replace `fallbackSecret` and its comment with the value injected from `munserv.jwt.secret`. Add `` `should answer 401 when the token is signed with the old built-in secret` ``: sign a token that has not expired with `default-secret-key-that-is-at-least-256-bits-long-for-hs256`.
6. `infrastructure/CLAUDE.md`, row `JWT_SECRET`: default "development value in the local profile; outside it the app does not start without one (32 bytes or more)". Say the same in `specs/operations/environments.md`.

## Do not
- Do not open or edit `application-local.yml`. The project settings deny it. The `local` document in `application.yml` is the place.
- Do not change how long tokens live, the claims or the algorithm.
- Do not read the secret in a second place, and do not log it.
- Do not touch the `logging` block. B17 (#396) changes it.
- Do not edit `specs/requirements/exits.yaml` or a test it names. PROOF-M1-2 (#404) proves the exit.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
test -z "$(grep -rl 'default-secret-key' src/main)"
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
