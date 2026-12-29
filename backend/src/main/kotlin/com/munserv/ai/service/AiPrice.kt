package com.munserv.ai.service

import com.munserv.ai.config.AiModel
import com.munserv.ai.domain.AiPicture
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.domain.AiUsage
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.math.RoundingMode
import javax.imageio.ImageIO

/** What calls of one model cost, in billionths of a US dollar. */
class AiPrice(
    private val model: AiModel,
) {
    fun costNanoUsd(usage: AiUsage): Long = nanoUsd(usage.inputTokens, usage.outputTokens)

    /** No call of [question] costs more than this. */
    fun highestCostNanoUsd(question: AiQuestion): Long {
        val texts = listOf(question.instructions, question.text, mapper.writeValueAsString(question.answerSchema))
        // A token is at least one byte of text
        val inputTokens =
            question.pictures.sumOf(::patchesOf) +
                texts.sumOf { it.toByteArray().size.toLong() } +
                ADDED_BY_SERVICE
        return nanoUsd(inputTokens, question.maxAnswerTokens.toLong())
    }

    // A US dollar for a million tokens is 1000 nano-dollars for one token
    private fun nanoUsd(
        inputTokens: Long,
        outputTokens: Long,
    ): Long =
        (BigDecimal(inputTokens) * model.inputUsdPerMillion + BigDecimal(outputTokens) * model.outputUsdPerMillion)
            .movePointRight(NANO_PER_TOKEN_SHIFT)
            .setScale(0, RoundingMode.CEILING)
            .longValueExact()

    /** One token for each patch of 28 by 28 pixels. A picture without a readable size counts one for each byte. */
    private fun patchesOf(picture: AiPicture): Long =
        ImageIO.createImageInputStream(ByteArrayInputStream(picture.jpeg)).use { input ->
            val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return picture.jpeg.size.toLong()
            try {
                reader.input = input
                patchesAlong(reader.getWidth(0)) * patchesAlong(reader.getHeight(0))
            } finally {
                reader.dispose()
            }
        }

    private fun patchesAlong(pixels: Int): Long = ((pixels + PATCH_PIXELS - 1) / PATCH_PIXELS).toLong()

    private companion object {
        const val PATCH_PIXELS = 28
        const val ADDED_BY_SERVICE = 1000L
        const val NANO_PER_TOKEN_SHIFT = 3
        val mapper = jacksonObjectMapper()
    }
}
