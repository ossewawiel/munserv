---
issue: 578
story: B118
title: "The pod chief saves, limits and removes the pod's AI key"
platform: backend
status: completed
depends_on: [577]
touches: [backend/src/main/kotlin/com/munserv/ai, backend/src/main/kotlin/com/munserv/audit, backend/src/main/resources/db/migration, backend/src/main/resources/application.yml, specs/contracts/openapi.json, infrastructure/ai.md, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/ai/api/AiAccountController.kt
  - backend/src/main/kotlin/com/munserv/ai/api/AiAccountDtos.kt
  - backend/src/main/kotlin/com/munserv/ai/domain/AiAccount.kt
  - backend/src/main/kotlin/com/munserv/ai/domain/AiKey.kt
  - backend/src/main/kotlin/com/munserv/ai/repository/AiAccountRepository.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiAccountService.kt
  - backend/src/main/kotlin/com/munserv/ai/service/KeyCipher.kt
  - backend/src/main/kotlin/com/munserv/audit/domain/AuditAction.kt
  - backend/src/main/kotlin/com/munserv/audit/service/AuditService.kt
  - backend/src/main/resources/application.yml
  - backend/src/main/resources/db/migration/V042__create_ai_accounts.sql
  - backend/src/main/resources/db/migration/V043__add_ai_audit_actions.sql
  - domain/ai-helper.md
  - domain/audit.md
  - domain/language.yaml
  - infrastructure/ai.md
  - specs/contracts/openapi.json
  - specs/contracts/types.md
tests_added:
  - backend/src/test/kotlin/com/munserv/ai/api/AiAccountTest.kt
  - backend/src/test/kotlin/com/munserv/ai/service/KeyCipherTest.kt
---

# B118 · The pod chief saves, limits and removes the pod's AI key (Backend)

Read `domain/README.md`, `domain/ai-helper.md` and `domain/audit.md` first. This handoff is complete on its own.

The key is money. Whoever reads it can spend it, so it is encrypted with a secret that is not in the database.

## Outcome
The pod has an AI account that only the pod chief can touch, and nobody can read the key back.

## Acceptance criteria
- [ ] AC1 The pod chief can save a key, replace it, remove it, and set a daily limit from $0.10 to $100.00. Without a choice the limit is $1.00. Other roles get `403`, and a support grant too.
- [ ] AC2 The key stands in the database only as AES-256-GCM, with a new nonce each time. A copy of the table without `AI_KEY_SECRET` gives nothing.
- [ ] AC3 No answer and no log line at any level holds more of the key than its last four characters. An audit row holds none of it.
- [ ] AC4 Without `AI_KEY_SECRET` the backend starts, and saving a key answers `409` with the reason `secret_missing`. A secret that is not 32 bytes in Base64 stops the start with a clear message.
- [ ] AC5 After the secret was replaced, the account says that the key is `unreadable`. Saving the key again mends it; nothing else is needed.
- [ ] AC6 Saving, replacing or removing the key and changing the limit each write one audit row with the pod chief as actor. A refused call writes none.

## Contract
New tag `AI account`, pod chief only:
- `GET /api/v1/pod/ai` (`getAiAccount`), `200`: `{"key": {"state": "ready", "lastFour": "wXyZ", "savedAt": "…"}, "canSaveKey": true, "dailyLimitUsd": 1.00}`. `state` is `none`, `ready`, `unreadable` or `refused`; the last one comes with B119 (#579). `lastFour` and `savedAt` are left out for `none`.
- `PUT /api/v1/pod/ai/key` (`saveAiKey`) `{"key": "sk-ant-…"}`, `DELETE /api/v1/pod/ai/key` (`removeAiKey`), `PUT /api/v1/pod/ai/limit` (`setDailyAiLimit`) `{"dailyLimitUsd": 2.50}`. Each answers `200` with the account.
- Errors in the form of `shared/api/ErrorResponse`: `400` `VALIDATION_ERROR`; `409` `CONFLICT` with `details.reason` `secret_missing`.

Setting: `munserv.ai.key-secret: ${AI_KEY_SECRET:}`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/ai/api/AiAccountTest.kt` (new; class annotations of `AdminManagementWardScopeTest`): one test per criterion. For AC3, put a Logback appender on the root logger at `TRACE`, save a key with a rare text, and search the log, every answer and every column of the database for it. MockMvc never reaches Tomcat, whose `org.apache.coyote` logs the raw bytes of a request at `TRACE`. So one more test saves a key over a real port (`RANDOM_PORT`) and searches the log, and `application.yml` pins `org.apache.coyote: INFO`.
2. A migration with the next free number, `V0NN__create_ai_accounts.sql`: `ai_accounts` with `pod_id` as primary key and reference to `pods`, `key_ciphertext BYTEA`, `key_nonce BYTEA`, `key_last_four VARCHAR(4)`, `key_saved_at`, `key_refused_at`, all null without a key, `daily_limit_nano_usd BIGINT NOT NULL DEFAULT 1000000000`, and the two dates every table has. A check says that the first four are all there or all null. A second migration file adds the audit actions with `ALTER TYPE … ADD VALUE`, because a new value cannot be used in the transaction that adds it.
3. `backend/src/main/kotlin/com/munserv/ai/service/KeyCipher.kt` (new, `javax.crypto`): `encrypt(key, podId)` and `decrypt(…)`, sealed results `NoSecret` and `Unreadable`. The pod id is the additional data. Test: `KeyCipherTest`: round trip, two nonces for one key, another secret, another pod, one changed byte.
4. `backend/src/main/kotlin/com/munserv/ai/domain/AiAccount.kt`, `ai/repository/AiAccountRepository.kt` (`NamedParameterJdbcTemplate`, never a raw key as a parameter), `ai/service/AiAccountService.kt` (`@Transactional`, with the audit row in the same transaction).
5. `backend/src/main/kotlin/com/munserv/audit/domain/AuditAction.kt`: `AI_KEY_SAVED`, `AI_KEY_REMOVED`, `AI_LIMIT_CHANGED`, `AI_KEY_TESTED`. `AuditService.logAiAccountChange`, actor type `POD_CHIEF`. The details hold the old and the new limit, and nothing for a key.
6. `backend/src/main/kotlin/com/munserv/ai/api/AiAccountController.kt` and its DTOs. The request class has its own `toString` without the key. A key is trimmed, starts with `sk-ant-`, has 20 to 300 characters and no space. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
7. `infrastructure/ai.md`: `AI_KEY_SECRET`, made with `openssl rand -base64 32`; to replace it, set the new one, restart, and save the key again. `domain/`: the names, and take "Stories B118 and B119 add" out of `audit.md` for what is here.

## Do not
- Do not give the secret a default, not in the local profile either. A key under a public secret is a key in clear text.
- Do not build a second secret for a change-over. There is one key, and pasting it again takes a minute.
- Do not put the key or the limit into `pods.config`; `GET /pod/settings` could one day show it.
- Do not call the AI service here.
- When a test that `specs/requirements/exits.yaml` names (M4-2 or M9-2) fails because it does not know the new route, do not edit that test. Commit the rest and end with `BLOCKED: <the test> does not know <the route>`.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Without a key the account says so
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/AI%20account/getAiAccount
  probe: {method: GET, path: /api/v1/pod/ai, expect_status: 200, expect_body: [key, state, dailyLimitUsd]}
  steps:
    - Take a token for the pod chief and paste it under Authorize.
    - Open the address above and run it.
  expect: The answer is 200 with the state of the key and the daily limit.
  covers: [AC1]
- id: E2
  title: A saved key never comes back
  as: pod_chief
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/AI%20account/saveAiKey
  steps:
    - 'Run the address above with {"key": "sk-ant-test-0000000000000000wXyZ"}.'
    - Run http://localhost:8080/swagger-ui/index.html#/AI%20account/removeAiKey.
  expect: The first answer shows only wXyZ, or says secret_missing when the server has no secret. The second says that there is no key.
  covers: [AC1, AC4]
- id: E3
  title: A new secret makes the old key unreadable
  as: pod_chief
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/AI%20account/getAiAccount
  steps:
    - Save a key as in E2, and stop the backend.
    - "`cd backend && AI_KEY_SECRET=$(openssl rand -base64 32) SPRING_PROFILES_ACTIVE=local,mailpit ./gradlew bootRun`"
    - Open the address above and run it.
  expect: The state of the key is unreadable, and saving it again makes it ready.
  covers: [AC5]
```
