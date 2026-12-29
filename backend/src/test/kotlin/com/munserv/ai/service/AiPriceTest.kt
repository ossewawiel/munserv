package com.munserv.ai.service

import com.munserv.ai.config.AiModel
import com.munserv.ai.config.AiThinking
import com.munserv.ai.domain.AiPicture
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.domain.AiUsage
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.Duration
import javax.imageio.ImageIO

class AiPriceTest {
    private val haiku = AiPrice(AiModel(BigDecimal("0.10"), BigDecimal("0.50"), AiThinking.OFF))
    private val sonnet = AiPrice(AiModel(BigDecimal("2"), BigDecimal("10"), AiThinking.LOW))

    private fun picture(
        width: Int,
        height: Int,
    ): AiPicture {
        val bytes = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpg", bytes)
        return AiPicture(bytes.toByteArray())
    }

    private fun question(pictures: List<AiPicture>) =
        AiQuestion(
            model = "any",
            instructions = "abcd",
            pictures = pictures,
            // Two bytes in UTF-8
            text = "é",
            // {"type":"object"} is 17 bytes
            answerSchema = mapOf("type" to "object"),
            maxAnswerTokens = 300,
            timeout = Duration.ofSeconds(1),
        )

    @Test
    fun `should price the tokens of a usage in nano-dollars`() {
        val usage = AiUsage(inputTokens = 1200, outputTokens = 34)

        // 1200 * 100 + 34 * 500
        haiku.costNanoUsd(usage) shouldBe 137_000L
        // 1200 * 2000 + 34 * 10000
        sonnet.costNanoUsd(usage) shouldBe 2_740_000L
    }

    @Test
    fun `should take the highest cost from the patches, the bytes, the margin and the longest answer`() {
        // ceil(1000/28) * ceil(750/28) = 36 * 27 = 972; input = 972 + 4 + 2 + 17 + 1000 = 1995
        val question = question(listOf(picture(1000, 750)))

        // 1995 * 100 + 300 * 500
        haiku.highestCostNanoUsd(question) shouldBe 349_500L
        // 1995 * 2000 + 300 * 10000
        sonnet.highestCostNanoUsd(question) shouldBe 6_990_000L
    }

    @Test
    fun `should count the patches of each picture`() {
        // 1 * 1 = 1 and 2 * 1 = 2; input = 3 + 4 + 2 + 17 + 1000 = 1026
        val question = question(listOf(picture(28, 28), picture(29, 10)))

        haiku.highestCostNanoUsd(question) shouldBe 1026 * 100 + 300 * 500L
    }
}
