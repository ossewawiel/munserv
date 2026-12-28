---
issue: 397
story: B18
title: "The auth routes answer 429 past a limit"
platform: backend
status: completed
depends_on: [395, 396]
touches: [backend/src/main/kotlin/com/munserv/shared/ratelimit, backend/src/main/kotlin/com/munserv/shared/config, backend/src/main/kotlin/com/munserv/shared/api, backend/src/main/resources/application.yml, backend/src/test/resources/application-test.yml, specs/contracts/openapi.json, infrastructure/CLAUDE.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC5, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/shared/ratelimit/AuthLimitProperties.kt
  - backend/src/main/kotlin/com/munserv/shared/ratelimit/WindowCounter.kt
  - backend/src/main/kotlin/com/munserv/shared/ratelimit/AuthRateLimitFilter.kt
  - backend/src/main/kotlin/com/munserv/shared/api/ErrorResponse.kt
  - backend/src/main/kotlin/com/munserv/shared/config/SecurityConfig.kt
  - backend/src/main/kotlin/com/munserv/shared/config/OpenApiConfig.kt
  - backend/src/main/resources/application.yml
  - backend/src/test/resources/application-test.yml
  - specs/contracts/openapi.json
  - infrastructure/CLAUDE.md
tests_added:
  - backend/src/test/kotlin/com/munserv/shared/ratelimit/WindowCounterTest.kt
  - backend/src/test/kotlin/com/munserv/shared/ratelimit/AuthRateLimitTest.kt
---

# B18 · The auth routes answer 429 past a limit (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/admin-role.md` first. This handoff is complete on its own.

`depends_on` 395 and 396 is a file overlap in `application.yml` and `application-test.yml`. A member's PIN has four digits, so without a limit a program finds it in minutes.

## Outcome
Nobody can open an account by guessing, because the server stops answering after a few wrong tries.

## Acceptance criteria
- [ ] AC1 After 5 tries that got `401` for one email or phone number on one auth route within 15 minutes, the next try gets `429`, even with the right password, until the 15 minutes end.
- [ ] AC2 A successful try before the limit clears the count. Another account, and the same account on another auth route, is not affected.
- [ ] AC3 More than 60 requests in one minute from one address to one auth route get `429`.
- [ ] AC4 The `429` carries the code `TOO_MANY_REQUESTS`, a readable message, `details.retryAfterSeconds` and a `Retry-After` header. `openapi.json` lists `429` on all 11 `/api/v1/auth` operations.
- [ ] AC5 Routes outside `/api/v1/auth` have no limit. A phone number with and without `+` counts as one account.
- [ ] AC6 The limits are settings. The local profile allows 600 requests a minute from one address, so that the probe checks still run.

## Contract
New on every `/api/v1/auth/**` operation: status `429`, header `Retry-After: 840`, and the nested error body:
```json
{"error": {"code": "TOO_MANY_REQUESTS", "message": "Too many tries. Wait a few minutes and try again.", "details": {"retryAfterSeconds": 840}}}
```

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/shared/ratelimit/WindowCounterTest.kt` (new, a fake `Clock`): the count rises, starts again after the window, is per key, can be cleared and given back, and an expired key leaves the map.
2. `backend/src/test/kotlin/com/munserv/shared/ratelimit/AuthRateLimitTest.kt` (new; class annotations of `SecurityConfigTest`, plus `@TestPropertySource` with the real limits). Use a new email or phone number and a new `remoteAddr` in each test. One test for each of AC1 to AC5. Assert the whole error body and the header once.
3. `backend/src/main/kotlin/com/munserv/shared/ratelimit/AuthLimitProperties.kt`: `@ConfigurationProperties("munserv.auth-limit")` with `requestsPerAddress = 60`, `addressWindow = 1 minute`, `failuresPerAccount = 5`, `accountWindow = 15 minutes`. The app scans for these classes; see `CorsProperties`.
4. `.../shared/ratelimit/WindowCounter.kt`: a fixed window per key in a `ConcurrentHashMap`, with `take(key): Int` (adds one and returns the count, in one atomic step), `giveBack(key)`, `clear(key)` and `secondsLeft(key)`. `take` also removes expired keys once the map holds more than 10,000.
5. `.../shared/ratelimit/AuthRateLimitFilter.kt`: a `OncePerRequestFilter` that runs only for `/api/v1/auth/` and not for `OPTIONS`.
   - Address: `take("<path>|<remoteAddr>")`. Over the limit: write the `429`.
   - Account: read the body, at most 8 KB; a longer one gets `400`. Take `email` (trimmed, lower case) or `phone` (through `PhoneNumber.fromString`, or the trimmed text when that refuses it). Key: `<path>|<SHA-256 of the value>`, so memory holds no address or number. No such field, or an empty body: no account limit, and the controller answers as today. A non-empty body that `readTree` cannot parse, or a `Content-Type` charset other than UTF-8, gets `400`: the controller might read what the filter cannot, and count nothing. Pass on a request wrapper that gives the same body again.
   - Call `take` before the chain, so that parallel tries cannot pass together. After the chain: a 2xx clears the key, a `401` keeps the count, and any other status gives it back.
6. `backend/src/main/kotlin/com/munserv/shared/api/ErrorResponse.kt`: add the code `TOO_MANY_REQUESTS`.
7. `backend/src/main/kotlin/com/munserv/shared/config/SecurityConfig.kt`: add the filter before `JwtAuthenticationFilter`. It then runs after the CORS filter, so the portal can read the answer.
8. `backend/src/main/kotlin/com/munserv/shared/config/OpenApiConfig.kt`: an `OpenApiCustomizer` bean that adds the `429` to every path under `/api/v1/auth/`. Then run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `openapi.json` and fails, the second passes. The diff holds only the 11 new responses.
9. `application.yml`, `local` document: `munserv.auth-limit.requests-per-address: 600`. `application-test.yml`: `100000` for both counts, because every test calls from one address.
10. `infrastructure/CLAUDE.md`, environment variables: add `MUNSERV_AUTH_LIMIT_*`, and `SERVER_FORWARD_HEADERS_STRATEGY` ("set it to `native` behind a proxy; without it every caller has the proxy's address and shares one limit").

## Do not
- Do not edit `AuthController.kt`. A new `AuthResult` would touch every `when` in it, and #379 edits it too.
- Do not read `X-Forwarded-For` yourself. Anyone can send that header.
- Do not lower the address limit. Phone networks put many members behind one address.
- Do not add a library or a table. A deployment runs one backend, so memory is enough (ADR 008).
- Do not edit `specs/requirements/exits.yaml` or a test it names. PROOF-M1-2 (#404) proves the exit.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The sixth wrong try is stopped
  as: none
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin
  steps:
    - '`for i in 1 2 3 4 5 6; do curl -s -o /dev/null -w "%{http_code}\n" -X POST http://localhost:8080/api/v1/auth/admin/login -H "Content-Type: application/json" -d "{\"email\":\"limit.check@example.com\",\"password\":\"wrongpassword\"}"; done`'
    - '`curl -s -i -X POST http://localhost:8080/api/v1/auth/admin/login -H "Content-Type: application/json" -d "{\"email\":\"limit.check@example.com\",\"password\":\"wrongpassword\"}"`'
  expect: The first command prints 401 five times and then 429, and the second shows TOO_MANY_REQUESTS with a Retry-After line.
  covers: [AC1, AC4]
- id: E2
  title: Another account still logs in
  as: sector_admin
  auto: true
  services: [db, backend, web]
  url: http://localhost:3000/issues
  page:
    expect_text: [Issues]
  steps:
    - Run the first command of E1.
    - Log in as the sector admin.
  expect: The login works and the issue list shows.
  covers: [AC2]
```
