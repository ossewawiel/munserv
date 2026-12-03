---
issue: 143
story: TD143
title: "CORS allowed origins come from configuration, not WebConfig"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared/config, backend/src/main/resources, backend/src/test/kotlin/com/munserv/shared/config, scripts/console, infrastructure]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-03"
files_changed: [backend/src/main/kotlin/com/munserv/shared/config/CorsProperties.kt, backend/src/main/kotlin/com/munserv/shared/config/WebConfig.kt, backend/src/main/resources/application.yml, backend/src/test/kotlin/com/munserv/support/api/SupportAccessControllerTest.kt, scripts/console/services.yaml, scripts/console/showcase.py, scripts/test-console.py, infrastructure/CLAUDE.md]
tests_added: [CorsConfigurationTest, CorsDefaultConfigurationTest, CorsProfileConfigTest, test_remote_backend_start_allows_the_lan_web_origin, test_showcase_backend_allows_the_lan_web_origin]
---

# TD143 · CORS allowed origins come from configuration, not WebConfig (Backend)

Read `domain/README.md` (term: pod). This handoff is complete on its own. Title `refactor(backend): CORS origins from configuration (#143)`; the PR body says `Plan step: none` and `Closes #143`.

## Outcome
A pod deployment sets the browser origins allowed to call `/api/**` through one setting, and no developer's LAN address remains in the code.

## Acceptance criteria
The issue has no checklist; these are its sentences, split.
- [ ] AC1: Move the list to configuration (`munserv.cors.allowed-origin-patterns` in `application.yml`, with the local profile carrying the dev patterns)
- [ ] AC2: A pod deployment sets its own origins
- [ ] AC3: No developer's network leaks into the codebase

## Visual (ui stories only)
None.

## Contract
None. No route or DTO changes; `specs/contracts/openapi.json` must stay byte-identical.

## Steps
Why the LAN pattern existed: the Vite dev and preview proxies (`web/vite.config.ts`, `changeOrigin` rewrites only `Host`) forward the browser's `Origin`. A remote eyeball opens the portal at `http://<lan-ip>:3000` (showcase `:4000`), so the backend sees a cross-origin request from the LAN address. The console knows that address (`{host}`, `{hostname}` in `scripts/console/services.yaml`; `remote.host()` in `showcase.py`), so it passes the origins at start instead of the code holding them.

Design: one property `munserv.cors.allowed-origin-patterns` (list of Spring origin patterns). Base value `"${CORS_ALLOWED_ORIGIN_PATTERNS:}"` (empty: no cross-origin browser calls). A `local` profile document in `application.yml` sets `"${CORS_ALLOWED_ORIGIN_PATTERNS:http://localhost:*,http://127.0.0.1:*}"`. Do not put it in `application-local.yml`: that file is read-denied to agents and holds nothing CORS-related.

1. `backend/src/main/kotlin/com/munserv/shared/config/CorsProperties.kt` (new): `@ConfigurationProperties(prefix = "munserv.cors") data class CorsProperties(val allowedOriginPatterns: List<String> = emptyList())` with KDoc naming the env var and the empty default, plus `fun patterns(): List<String> = allowedOriginPatterns.map { it.trim() }.filter { it.isNotEmpty() }` (an empty env value binds to `[""]` on some paths). `@ConfigurationPropertiesScan` on `MunServApplication` already picks it up. Test: step 4.
2. `backend/src/main/kotlin/com/munserv/shared/config/WebConfig.kt`: constructor-inject `CorsProperties`; when `patterns()` is empty, return before `addMapping` (a `CorsRegistration` starts from permit-all defaults, so an empty pattern list must not register a mapping); otherwise replace the four literal patterns with `*patterns.toTypedArray()`. Keep mapping, methods, headers, credentials and `maxAge(3600)` as they are; move `3600` to a named `private const val PREFLIGHT_MAX_AGE_SECONDS = 3600L`. Test: step 4.
3. `backend/src/main/resources/application.yml`: add under a new top-level `munserv:` key `cors.allowed-origin-patterns: "${CORS_ALLOWED_ORIGIN_PATTERNS:}"` with a one-line comment (comma-separated Spring origin patterns; a pod sets them). Append a second YAML document: `---`, `spring.config.activate.on-profile: local`, and the local value from Design above, with a comment that the console adds the LAN origin through the env var. Test: step 5.
4. `backend/src/test/kotlin/com/munserv/shared/config/CorsConfigurationTest.kt` (new; annotations as `SecurityConfigTest`, plus `@SpringBootTest(properties = ["munserv.cors.allowed-origin-patterns=http://portal.pod.example:*"])`). Preflight with MockMvc `options("/api/v1/auth/register")`, headers `Origin` and `Access-Control-Request-Method: POST`: `should allow a preflight when the origin matches a configured pattern` (200, `Access-Control-Allow-Origin` equals `http://portal.pod.example:3000`); `should refuse a preflight when the origin matches no configured pattern` (Origin `http://79.6.23.52:3000`, 403, no `Access-Control-Allow-Origin`). Add `CorsDefaultConfigurationTest.kt` (same annotations, no properties): `should send no allow-origin header when no origins are configured` (Origin `http://localhost:3000`; assert `Access-Control-Allow-Origin` is absent, whatever the status).
5. `backend/src/test/kotlin/com/munserv/shared/config/CorsProfileConfigTest.kt` (new, plain unit test, no Spring context): load `ClassPathResource("application.yml")` with `YamlPropertySourceLoader().load("application", ...)`, add the source whose `spring.config.activate.on-profile` is `local` to a `StandardEnvironment`, bind with `Binder.get(env).bind("munserv.cors", CorsProperties::class.java)`. `should allow localhost and loopback when the local profile is active` (patterns equal `[http://localhost:*, http://127.0.0.1:*]`). Also `should keep no cross-origin pattern when no profile is active` on the base document (patterns empty). Skip both with `Assumptions.assumeTrue(System.getenv("CORS_ALLOWED_ORIGIN_PATTERNS") == null)`.
6. `scripts/console/services.yaml`: prefix the `backend.start` command with `CORS_ALLOWED_ORIGIN_PATTERNS='http://localhost:*,http://127.0.0.1:*,http://{host}:*,http://{hostname}:*' ` (single quotes keep `*` literal; the console runs it through a shell). Add one comment line saying why (the Vite proxy forwards the LAN origin). Test: `scripts/test-console.py` `test_remote_backend_start_allows_the_lan_web_origin` (in the class holding `test_remote_backend_start_points_emailed_links_at_the_public_web_url`; asserts `http://192.168.1.42:*` is in the start command).
7. `scripts/console/showcase.py`: in `backend_command`, prefix `CORS_ALLOWED_ORIGIN_PATTERNS=` with `shlex.quote("http://localhost:*,http://127.0.0.1:*," f"http://{remote.host()}:*,http://{remote.hostname()}:*")`. Test: `scripts/test-console.py` `test_showcase_backend_allows_the_lan_web_origin` in the same remote-mode class, asserting `http://192.168.1.42:*` is in `showcase.backend_command(Path("/w/app.jar"))`; the existing `test_backend_command_runs_the_jar_under_the_demo_profile` must still pass.
8. `infrastructure/CLAUDE.md`: add a row to the environment table after `JWT_SECRET`: `| CORS_ALLOWED_ORIGIN_PATTERNS | Browser origins allowed to call /api/** (comma-separated Spring patterns, e.g. https://portal.example.org) | empty: no cross-origin calls; local profile allows localhost and 127.0.0.1; the console adds the LAN host |`. Test: none (docs).

## Do not
- Do not read or edit `backend/src/main/resources/application-local.yml`; the local dev patterns go in the `application.yml` profile document.
- Do not keep `79.6.23` or any other specific network anywhere under `backend/`, including tests' expected allowed values (the refused-origin test may use it as the refused input).
- Do not add a `CorsConfigurationSource` bean or change `.cors { }` in `SecurityConfig`; Spring Security already reads the MVC mapping.
- Do not widen `allowedHeaders`, methods or the `/api/**` mapping, and do not use `allowedOrigins("*")` (illegal with credentials).
- Do not touch `scripts/test-tui.py`; its `79.6.23.52` values are fixture data for the TUI.
- Do not touch web, mobile or `specs/contracts/openapi.json`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
test -z "$(grep -rn '79\.6\.23' backend/src/main)"
python3 scripts/test-console.py
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
