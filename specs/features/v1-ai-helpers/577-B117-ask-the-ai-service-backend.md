---
issue: 577
story: B117
title: "The backend can ask Claude a question about pictures"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/ai, backend/build.gradle.kts, backend/src/main/resources/application.yml, specs/privacy/processors.md, infrastructure, domain]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/ai/domain/AiKey.kt
  - backend/src/main/kotlin/com/munserv/ai/domain/AiAdvisor.kt
  - backend/src/main/kotlin/com/munserv/ai/config/AiProperties.kt
  - backend/src/main/kotlin/com/munserv/ai/claude/ClaudeAdvisor.kt
  - backend/src/main/kotlin/com/munserv/ai/service/AiPictureMaker.kt
  - backend/src/main/kotlin/com/munserv/photos/service/PhotoRewriter.kt
  - backend/src/main/resources/application.yml
  - specs/privacy/processors.md
  - infrastructure/ai.md
  - infrastructure/CLAUDE.md
  - domain/ai-helper.md
  - domain/language.yaml
tests_added:
  - backend/src/test/kotlin/com/munserv/ai/FakeClaude.kt
  - backend/src/test/kotlin/com/munserv/ai/claude/ClaudeAdvisorTest.kt
  - backend/src/test/kotlin/com/munserv/ai/ClaudeInApplicationTest.kt
  - backend/src/test/kotlin/com/munserv/ai/service/AiPictureMakerTest.kt
---

# B117 · The backend can ask Claude a question about pictures (Backend)

Read `domain/README.md`, `domain/ai-helper.md` and `domain/processor.md` first. This handoff is complete on its own.

Nothing in the backend calls an AI service yet. This story adds the port, the adapter for Claude and a fake server for tests. No route uses them; B118 (#578) stores the key and B119 (#579) guards the money.

Facts from Anthropic's documentation, read on 2026-12-25. Use these, not memory:
- `claude-haiku-5-5` costs $0.10 per million tokens in and $0.50 out. `claude-sonnet-5-6` costs $2 and $10. Haiku thinks by default, thinking counts as output and against `max_tokens`, and `thinking: {"type": "disabled"}` turns it off. Sonnet 5.6 answers `400` to that, so it gets `output_config.effort: "low"` and no `thinking`.
- Send no `temperature`, `top_p` or `top_k`. Pictures come before the text, each after a text `Image 1:`, `Image 2:`.
- `output_config.format` takes a JSON schema. The answer is only usable when `stop_reason` is `end_turn`; `refusal` and `max_tokens` are not.
- `401` and `403` refuse the key, `402` is a billing problem, `429` and `529` mean busy.

## Outcome
One function call asks Claude, and nothing outside `com.munserv.ai` knows which company answers.

## Acceptance criteria
- [ ] AC1 `AiAdvisor.ask` sends the model, the instructions, the pictures in order, the text and the answer schema as the facts say, and gives back the answer as JSON text with the tokens in and out.
- [ ] AC2 A refusal, an answer that was cut off, a refused key, a billing problem, a busy service, a timeout and a service that is down each give their own result. No exception leaves the adapter. It makes one try, never two.
- [ ] AC3 A picture goes out as a JPEG of at most 1,000 px on the long side, without any metadata, whatever its size was.
- [ ] AC4 The SDK and its Jackson 2 work inside the running application beside Jackson 3, and no answer of the API changes.
- [ ] AC5 The key stands in no log line, no exception text and no `toString`, also with the log at `DEBUG`. When `ANTHROPIC_LOG` is set, the backend does not start and says why.
- [ ] AC6 The list of processors has the host and what is sent.

## Contract
No route. In `com.munserv.ai.domain`:
```kotlin
interface AiAdvisor { fun ask(key: AiKey, question: AiQuestion): AiReply }
data class AiQuestion(model: String, instructions: String, pictures: List<AiPicture>, text: String, answerSchema: Map<String, Any>, maxAnswerTokens: Int, timeout: Duration)
data class AiUsage(inputTokens: Long, outputTokens: Long)
sealed interface AiReply { Answer(json, usage); NoAnswer(usage); KeyRefused; NoCredit; Busy; Failed(mayCost: Boolean) }
```
`mayCost` is true when the question may have reached the service, as after a timeout. Settings: `munserv.ai.base-url: ${AI_BASE_URL:https://api.anthropic.com}` and `munserv.ai.models`, one entry per model id with `input-usd-per-million`, `output-usd-per-million` and `thinking` (`off` or `low`).

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/ai/FakeClaude.kt` (new): a JDK `HttpServer` on a free port that keeps each request with its headers and body, and answers `POST /v1/messages` with what the test sets: an answer, a stop reason, a status, or a delay. The other stories of this milestone use it too.
2. `backend/src/test/kotlin/com/munserv/ai/claude/ClaudeAdvisorTest.kt` (new, with `FakeClaude`): one test for each part of AC1, AC2 and AC5. Compare the whole request body for both models. `backend/src/test/kotlin/com/munserv/ai/ClaudeInApplicationTest.kt` (new, `@SpringBootTest`): one question through the bean, for AC4.
3. `backend/build.gradle.kts`: `implementation("com.anthropic:anthropic-java:3.27.0")`, with a comment that it brings Jackson 2 (`com.fasterxml`), as `jjwt-jackson` does already. **When the two do not live side by side** (the version check of the SDK fails, or an answer of our API changes), take the dependency out, write the adapter with Spring's `RestClient` on `POST /v1/messages`, headers `x-api-key` and `anthropic-version: 2023-06-01`, and say in the summary what failed. The tests stay the same.
4. `backend/src/main/kotlin/com/munserv/ai/domain/`: the types above, and `AiKey`, a value class whose `toString` is `AiKey(****)`.
5. `backend/src/main/kotlin/com/munserv/ai/service/AiPictureMaker.kt` (new): `make(bytes): AiPicture?`, scaled with the reader and the limit of 60 million pixels that `PhotoThumbnailer` has (`PhotoRewriter` after B19, #398). Test: `AiPictureMakerTest`, 4000x3000, a small one, a tall one, a PNG, no image, and a JPEG with EXIF.
6. `backend/src/main/kotlin/com/munserv/ai/claude/ClaudeAdvisor.kt` and `backend/src/main/kotlin/com/munserv/ai/config/AiProperties.kt` (new): `AnthropicOkHttpClient` with `apiKey`, `baseUrl`, `timeout` and `maxRetries(0)`; never `fromEnv()`. One shared HTTP client is fine; the key belongs to the call.
7. `specs/privacy/processors.md`, the row Anthropic. Gets: "A small copy of a photo without hidden data, and the issue type. No name, address, place or text of a member. The picture itself can show a person, a number plate or a house". Host `api.anthropic.com`, status `off`. `infrastructure/ai.md` (new): `AI_BASE_URL`, and that `ANTHROPIC_LOG` must stay unset. The card `infrastructure/CLAUDE.md` is full at 80 lines, so only name the new file in a line that is there. `domain/ai-helper.md` and `language.yaml`: the names.

## Do not
- Do not read a key from the environment.
- Do not write a question for a helper here.
- Do not call the real service in a test, and do not ask for a key.
- Do not log a picture, a question or an answer. Log the model, the result and the milliseconds.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
