package com.munserv.ai.claude

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import com.munserv.ai.FakeClaude
import com.munserv.ai.FakeResponse
import com.munserv.ai.config.AiCallSettings
import com.munserv.ai.config.AiHelperSettings
import com.munserv.ai.config.AiModel
import com.munserv.ai.config.AiProperties
import com.munserv.ai.config.AiThinking
import com.munserv.ai.domain.AiKey
import com.munserv.ai.domain.AiPicture
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.domain.AiReply
import com.munserv.ai.domain.AiUsage
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.slf4j.LoggerFactory
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.mock.env.MockEnvironment
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.math.BigDecimal
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Duration
import java.util.Base64

private val anyCall = AiCallSettings("claude-haiku-5-5", 300, Duration.ofSeconds(10))

// The adapter reads none of them
private val helpers = AiHelperSettings(anyCall, anyCall, anyCall)

@ExtendWith(OutputCaptureExtension::class)
class ClaudeAdvisorTest {
    private val mapper = jacksonObjectMapper()
    private val key = AiKey("sk-ant-test-0123456789-secret")
    private val advisor = advisor(fake.baseUrl)
    private val schema =
        mapOf<String, Any>(
            "type" to "object",
            "properties" to mapOf("looks_right" to mapOf("type" to "boolean")),
            "required" to listOf("looks_right"),
            "additionalProperties" to false,
        )

    @BeforeEach
    fun setUp() = fake.reset()

    @Test
    fun `should send pictures in order before the text with thinking off for Haiku`() {
        advisor.ask(key, question(HAIKU))

        val sent = fake.requests.single()
        sent.method shouldBe "POST"
        sent.path shouldBe "/v1/messages"
        sent.headers["x-api-key"] shouldBe key.value
        sent.headers["anthropic-version"] shouldBe "2023-06-01"
        mapper.readTree(sent.body) shouldBe expectedBody(HAIKU, mapOf("thinking" to mapOf("type" to "disabled")), emptyMap())
    }

    @Test
    fun `should send low effort and no thinking for Sonnet`() {
        advisor.ask(key, question(SONNET))

        mapper.readTree(fake.requests.single().body) shouldBe expectedBody(SONNET, emptyMap(), mapOf("effort" to "low"))
    }

    @Test
    fun `should use the key of each call`() {
        advisor.ask(key, question(HAIKU))
        advisor.ask(AiKey("sk-ant-other"), question(HAIKU))

        fake.requests.map { it.headers["x-api-key"] } shouldBe listOf(key.value, "sk-ant-other")
    }

    @Test
    fun `should give back the answer and the tokens when the turn ended`() {
        fake.answerWith(FakeResponse(answer = """{"looks_right":false}""", inputTokens = 900, outputTokens = 12))

        advisor.ask(key, question(HAIKU)) shouldBe AiReply.Answer("""{"looks_right":false}""", AiUsage(900, 12))
    }

    @Test
    fun `should give NoAnswer with the usage on a refusal`() {
        fake.answerWith(FakeResponse(stopReason = "refusal"))

        advisor.ask(key, question(HAIKU)) shouldBe AiReply.NoAnswer(AiUsage(1200, 34))
    }

    @Test
    fun `should give NoAnswer with the usage when the answer was cut off`() {
        fake.answerWith(FakeResponse(stopReason = "max_tokens"))

        advisor.ask(key, question(HAIKU)) shouldBe AiReply.NoAnswer(AiUsage(1200, 34))
    }

    @Test
    fun `should give KeyRefused on 401 and 403`() {
        assertStatus(401, AiReply.KeyRefused)
        assertStatus(403, AiReply.KeyRefused)
    }

    @Test
    fun `should give NoCredit on 402`() = assertStatus(402, AiReply.NoCredit)

    @Test
    fun `should give Busy on 429 and 529`() {
        assertStatus(429, AiReply.Busy)
        assertStatus(529, AiReply.Busy)
    }

    @Test
    fun `should say a rejected question costs nothing`() = assertStatus(400, AiReply.Failed(mayCost = false))

    @Test
    fun `should say a server error may cost`() = assertStatus(500, AiReply.Failed(mayCost = true))

    @Test
    fun `should give Failed that may cost after one try on a timeout`() {
        fake.answerWith(FakeResponse(delay = Duration.ofSeconds(2)))

        val reply = advisor.ask(key, question(HAIKU).copy(timeout = Duration.ofMillis(300)))

        reply shouldBe AiReply.Failed(mayCost = true)
        fake.requests shouldHaveSize 1
    }

    @Test
    fun `should give Failed that costs nothing when the service is down`() {
        val freePort = ServerSocket(0, 0, InetAddress.getLoopbackAddress()).use { it.localPort }
        val down = advisor("http://${InetAddress.getLoopbackAddress().hostAddress}:$freePort")

        down.ask(key, question(HAIKU)) shouldBe AiReply.Failed(mayCost = false)
    }

    @Test
    fun `should give Failed without a call for a model that is not set up`() {
        advisor.ask(key, question("claude-unknown")) shouldBe AiReply.Failed(mayCost = false)

        fake.requests shouldHaveSize 0
    }

    @Test
    fun `should give NoAnswer with its usage when the answer is empty`() {
        fake.answerWith(FakeResponse(stopReason = "end_turn", answer = ""))

        advisor.ask(key, question(HAIKU)) shouldBe AiReply.NoAnswer(AiUsage(1200, 34))
    }

    @Test
    fun `should not show the key in toString`() {
        "$key" shouldBe "AiKey(****)"
        listOf(key).toString() shouldNotContain key.value
    }

    @Test
    fun `should not log the key at DEBUG`(output: CapturedOutput) {
        val root = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val before = root.level
        root.level = Level.DEBUG
        try {
            advisor.ask(key, question(HAIKU))
            fake.answerWith(FakeResponse(status = 401))
            advisor.ask(key, question(HAIKU))
        } finally {
            root.level = before
        }

        output.all shouldContain "model=$HAIKU"
        output.all shouldNotContain key.value
        output.all shouldNotContain "looks_right"
    }

    @Test
    fun `should refuse a key that no header can carry and keep it out of the log`(output: CapturedOutput) {
        advisor.ask(AiKey("sk-ant-broken\nsecret"), question(HAIKU)) shouldBe AiReply.KeyRefused

        fake.requests shouldHaveSize 0
        output.all shouldNotContain "sk-ant-broken"
    }

    @Test
    fun `should not start when ANTHROPIC_LOG is set`() {
        val runner = ApplicationContextRunner().withUserConfiguration(AdvisorOnly::class.java)

        runner.run { it.startupFailure shouldBe null }
        runner.withPropertyValues("ANTHROPIC_LOG=debug").run {
            val failure = requireNotNull(it.startupFailure)
            generateSequence<Throwable>(failure) { cause -> cause.cause }.last().message shouldContain "ANTHROPIC_LOG must stay unset"
        }
        shouldThrowAny { advisor(fake.baseUrl, MockEnvironment().withProperty("ANTHROPIC_LOG", "info")) }
    }

    @Configuration(proxyBeanMethods = false)
    class AdvisorOnly {
        @Bean
        fun claudeAdvisor(environment: Environment) = ClaudeAdvisor(AiProperties("http://localhost", emptyMap(), helpers), environment)
    }

    private fun advisor(
        baseUrl: String,
        environment: Environment = MockEnvironment(),
    ) = ClaudeAdvisor(
        AiProperties(
            baseUrl = baseUrl,
            models =
                mapOf(
                    HAIKU to AiModel(BigDecimal("0.10"), BigDecimal("0.50"), AiThinking.OFF),
                    SONNET to AiModel(BigDecimal("2"), BigDecimal("10"), AiThinking.LOW),
                ),
            helpers = helpers,
        ),
        environment,
    )

    private fun question(model: String) =
        AiQuestion(
            model = model,
            instructions = "Answer about the pictures.",
            pictures = listOf(AiPicture(byteArrayOf(1, 2, 3)), AiPicture(byteArrayOf(4, 5, 6))),
            text = "Is this a pothole?",
            answerSchema = schema,
            maxAnswerTokens = 300,
            timeout = Duration.ofSeconds(10),
        )

    private fun assertStatus(
        status: Int,
        expected: AiReply,
    ) {
        fake.reset()
        fake.answerWith(FakeResponse(status = status))

        advisor.ask(key, question(HAIKU)) shouldBe expected

        fake.requests shouldHaveSize 1
    }

    private fun expectedBody(
        model: String,
        extra: Map<String, Any>,
        extraOutput: Map<String, Any>,
    ) = mapper.valueToTree<tools.jackson.databind.JsonNode>(
        mapOf(
            "model" to model,
            "max_tokens" to 300,
            "system" to "Answer about the pictures.",
            "messages" to
                listOf(
                    mapOf(
                        "role" to "user",
                        "content" to
                            listOf(
                                textBlock("Image 1:"),
                                imageBlock(byteArrayOf(1, 2, 3)),
                                textBlock("Image 2:"),
                                imageBlock(byteArrayOf(4, 5, 6)),
                                textBlock("Is this a pothole?"),
                            ),
                    ),
                ),
            "output_config" to mapOf("format" to mapOf("type" to "json_schema", "schema" to schema)) + extraOutput,
        ) + extra,
    )

    private fun textBlock(text: String) = mapOf("type" to "text", "text" to text)

    private fun imageBlock(bytes: ByteArray) =
        mapOf(
            "type" to "image",
            "source" to
                mapOf("type" to "base64", "media_type" to "image/jpeg", "data" to Base64.getEncoder().encodeToString(bytes)),
        )

    private companion object {
        const val HAIKU = "claude-haiku-5-5"
        const val SONNET = "claude-sonnet-5-6"
        val fake = FakeClaude()

        @JvmStatic
        @AfterAll
        fun stop() = fake.close()
    }
}
