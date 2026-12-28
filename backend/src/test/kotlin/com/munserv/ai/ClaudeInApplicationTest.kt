package com.munserv.ai

import com.munserv.TestContainersConfig
import com.munserv.ai.config.AiProperties
import com.munserv.ai.config.AiThinking
import com.munserv.ai.domain.AiAdvisor
import com.munserv.ai.domain.AiKey
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.domain.AiReply
import com.munserv.ai.domain.AiUsage
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.math.BigDecimal
import java.time.Duration

@SpringBootTest
@Import(TestContainersConfig::class)
@ActiveProfiles("test")
class ClaudeInApplicationTest {
    @Autowired
    private lateinit var advisor: AiAdvisor

    @Autowired
    private lateinit var properties: AiProperties

    @Test
    fun `should ask through the bean inside the running application`() {
        val question =
            AiQuestion(
                model = "claude-haiku-5-5",
                instructions = "Answer.",
                pictures = emptyList(),
                text = "Is this a pothole?",
                answerSchema = mapOf("type" to "object"),
                maxAnswerTokens = 100,
                timeout = Duration.ofSeconds(10),
            )

        advisor.ask(AiKey("sk-ant-test"), question) shouldBe AiReply.Answer("""{"looks_right":true}""", AiUsage(1200, 34))
    }

    @Test
    fun `should bind the price and the thinking of each model`() {
        val haiku = requireNotNull(properties.models["claude-haiku-5-5"])
        val sonnet = requireNotNull(properties.models["claude-sonnet-5-6"])

        listOf(haiku.inputUsdPerMillion, haiku.outputUsdPerMillion) shouldBe listOf(BigDecimal("0.10"), BigDecimal("0.50"))
        listOf(sonnet.inputUsdPerMillion, sonnet.outputUsdPerMillion) shouldBe listOf(BigDecimal("2"), BigDecimal("10"))
        listOf(haiku.thinking, sonnet.thinking) shouldBe listOf(AiThinking.OFF, AiThinking.LOW)
    }

    companion object {
        private val fake = FakeClaude()

        @JvmStatic
        @DynamicPropertySource
        fun fakeService(registry: DynamicPropertyRegistry) {
            registry.add("munserv.ai.base-url") { fake.baseUrl }
        }

        @JvmStatic
        @AfterAll
        fun stop() = fake.close()
    }
}
