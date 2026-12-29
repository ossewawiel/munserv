---
issue: 579
story: B119
title: "No call to the AI service passes the pod's daily limit"
platform: backend
status: completed
depends_on: [578, 448]
touches: [backend/src/main/kotlin/com/munserv/ai, backend/src/main/resources/db/migration, backend/src/main/resources/application.yml, specs/contracts/openapi.json, backend/src/main/kotlin/com/munserv/audit, infrastructure/ai.md, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC1, AC2, AC4, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/ai/api/AiAccountController.kt
  - backend/src/main/kotlin/com/munserv/ai/api/AiAccountDtos.kt
  - backend/src/main/kotlin/com/munserv/ai/claude/ClaudeAdvisor.kt
  - backend/src/main/kotlin/com/munserv/ai/config/AiProperties.kt
  - backend/src/main/kotlin/com/munserv/ai/domain/AiAccount.kt
  - backend/src/main/kotlin/com/munserv/ai/domain/AiCall.kt
  - backend/src/main/kotlin/com/munserv/ai/domain/AiHelper.kt
  - backend/src/main/kotlin/com/munserv/ai/repository/AiAccountRepository.kt
  - backend/src/main/kotlin/com/munserv/ai/repository/AiCallRepository.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiAccountService.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiCalls.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiHelpersState.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiPrice.kt
  - backend/src/main/kotlin/com/munserv/pod/domain/Pod.kt
  - backend/src/main/kotlin/com/munserv/pod/service/PodService.kt
  - backend/src/main/resources/application.yml
  - backend/src/main/resources/db/migration/V045__create_ai_calls.sql
  - backend/src/test/kotlin/com/munserv/ai/api/AiAccountTest.kt
  - backend/src/test/kotlin/com/munserv/ai/claude/ClaudeAdvisorTest.kt
  - specs/contracts/openapi.json
  - specs/contracts/types.md
  - domain/ai-helper.md
  - domain/language.yaml
  - infrastructure/ai.md
tests_added:
  - backend/src/test/kotlin/com/munserv/ai/service/AiCallsTest.kt
  - backend/src/test/kotlin/com/munserv/ai/service/AiPriceTest.kt
  - backend/src/test/kotlin/com/munserv/ai/AiBoundaryTest.kt
---

# B119 · No call to the AI service passes the pod's daily limit (Backend)

Read `domain/README.md`, `domain/ai-helper.md` and `domain/privacy-notice.md` first. This handoff is complete on its own.

B117 (#577) asks, B118 (#578) has the key and the limit. This story puts one door in front of both, `AiCalls`. Every helper goes through it. B50 (#448) brings the privacy notice.

## Outcome
There is one way to the AI service, and it stops at the limit.

## Acceptance criteria
- [ ] AC1 Before a call, `AiCalls` sets its highest possible cost aside in the database. When that and today's spend together pass the limit, no call goes out. Fifty calls at the same moment do not pass it either.
- [ ] AC2 After a call the real cost, from the token counts, takes the place of the amount set aside. A call that may have cost something without an answer keeps the full amount. An error that costs nothing gives it back.
- [ ] AC3 A day begins at midnight in the pod's time zone. The account shows what today has cost.
- [ ] AC4 `AiCalls` sends nothing and says why when: there is no key, the key is unreadable or was refused, the privacy notice does not name Anthropic in every language, or the limit is reached. The account shows the same reason.
- [ ] AC5 The pod chief can test the key. The answer says whether it works, was refused, has no credit, or whether the service or the limit stands in the way. Each test writes an audit row.
- [ ] AC6 When the service refuses the key during a call, the account says `refused`, and no helper asks again until a test works or a new key is saved. The test itself always goes out while a key can be read and the limit has room.

## Contract
- `POST /api/v1/pod/ai/key/test` (`testAiKey`), pod chief, `200`: `{"result": "works"}`, or `no_key`, `key_unreadable`, `refused`, `no_credit`, `limit_reached`, `unreachable`.
- `GET /api/v1/pod/ai` gains `"spentTodayUsd": 0.0123` and `"helpers": {"on": false, "reason": "privacy_notice"}`. Reasons, the first that holds: `no_key`, `key_unreadable`, `privacy_notice`, `key_refused`, `limit_reached`. Left out when `on` is true.

```kotlin
fun ask(helper: AiHelper, question: AiQuestion): AiOutcome   // Answer(json, model), NoAnswer, NotAsked(reason), TryLater
```
Settings: `munserv.ai.helpers.<photo-check|report-suggestion|duplicate-hint>` with `model`, `max-answer-tokens` and `timeout`; all three start with `claude-haiku-5-5`. `munserv.ai.invented-data-only: ${AI_INVENTED_DATA_ONLY:false}`: true takes the place of the privacy notice, for a pod without real residents.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/ai/service/AiCallsTest.kt` (new, real database, `FakeClaude`, a fixed `Clock`; not `@Transactional`): one test per criterion. For AC1, a limit that has room for 7 calls and 50 threads behind a `CountDownLatch`: exactly 7 requests reach the fake. For AC3, a call at 23:59 and one at 00:01 in `Africa/Johannesburg`.
2. A migration, `V0NN__create_ai_calls.sql`: `id`, `pod_id`, `helper`, `model`, `day DATE`, `reserved_nano_usd BIGINT NOT NULL`, `cost_nano_usd BIGINT NULL`, `input_tokens`, `output_tokens`, `result`, the two dates, and an index on `(pod_id, day)`. Money is whole nano-dollars: one Haiku token costs 100. The table names no member, issue or photo.
3. `backend/src/main/kotlin/com/munserv/ai/service/AiPrice.kt` (new, pure): the cost of a usage, and the highest cost of a question: `ceil(w/28) * ceil(h/28)` for each picture, one token for each byte of instructions, text and schema, 1,000 more for what the service adds, and all of `maxAnswerTokens`. Test: `AiPriceTest`, with both models and numbers worked out by hand.
4. `backend/src/main/kotlin/com/munserv/ai/service/AiCalls.kt` (new). Set aside in a transaction of its own: lock the row of `ai_accounts` with `FOR UPDATE`, add up today's `COALESCE(cost_nano_usd, reserved_nano_usd)`, insert or refuse. Then ask, with no transaction open. Then settle in a second transaction. A row that was never settled, because the server stopped, keeps its full amount for that day.
5. `backend/src/main/kotlin/com/munserv/ai/service/AiHelpersState.kt` (new): on, paused (`limit_reached`, `key_refused`), or off (the other reasons), with the first reason in the order of the contract. The notice comes before the refused key, so that a pause never hides a missing notice. "Names Anthropic" is a search in the text of all languages of the notice.
6. The test of a key asks for one word with a tiny `maxAnswerTokens` through the same way, also after the key was refused and when the notice does not name Anthropic, because it holds no data. The limit holds for it too. It uses the text `Say yes.` and no picture. Any `200` of the service means `works`.
7. The route, the two fields, and the audit row `AI_KEY_TESTED` with the result. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. `infrastructure/ai.md`: `AI_INVENTED_DATA_ONLY`. `domain/ai-helper.md` and `audit.md`: the names.
8. A test that reads the source files under `backend/src/main/kotlin`: only `AiCalls` names `AiAdvisor`, apart from the adapter and its own file.

## Do not
- Do not hold a database lock while the service answers.
- Do not try again inside `AiCalls`. Each try costs; the caller decides.
- Do not keep the sum in memory. A restart would forget it.
- Do not call the real service in a test, and do not ask for a key.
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
  title: The account shows today's cost and why the helpers are off
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/AI%20account/getAiAccount
  probe: {method: GET, path: /api/v1/pod/ai, expect_status: 200, expect_body: [spentTodayUsd, helpers, dailyLimitUsd]}
  steps:
    - Take a token for the pod chief and paste it under Authorize.
    - Open the address above and run it.
  expect: The answer has what today cost, and says whether the helpers are on.
  covers: [AC3]
- id: E2
  title: Testing without a key says so
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/AI%20account/testAiKey
  probe: {method: POST, path: /api/v1/pod/ai/key/test, expect_status: 200, expect_body: result}
  steps:
    - Remove the key at http://localhost:8080/swagger-ui/index.html#/AI%20account/removeAiKey.
    - Open the address above and run it.
  expect: The answer is 200 with the result no_key.
  covers: [AC5]
```
