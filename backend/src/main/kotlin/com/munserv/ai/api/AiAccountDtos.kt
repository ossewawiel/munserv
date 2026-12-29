package com.munserv.ai.api

import com.munserv.ai.domain.AiKeyState
import com.munserv.ai.domain.AiKeyTestResult
import com.munserv.ai.domain.AiOffReason
import com.munserv.ai.service.AiAccountView
import io.swagger.v3.oas.annotations.media.Schema
import tools.jackson.core.JsonParser
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.annotation.JsonDeserialize
import tools.jackson.databind.deser.std.StdDeserializer
import java.math.BigDecimal

/**
 * Reads a body of one field without quoting it. Jackson puts a refused value in its exception message,
 * which is logged, and a caller can send the key in any place.
 */
abstract class UnquotedBodyDeserializer<T : Any>(
    type: Class<T>,
    private val field: String,
    private val read: (JsonNode) -> T?,
) : StdDeserializer<T>(type) {
    override fun deserialize(
        parser: JsonParser,
        context: DeserializationContext,
    ): T =
        context.readTree(parser).get(field)?.let(read)
            ?: context.reportInputMismatch(handledType(), "%s is missing or of the wrong type", field)
}

class SaveAiKeyRequestDeserializer :
    UnquotedBodyDeserializer<SaveAiKeyRequest>(
        SaveAiKeyRequest::class.java,
        "key",
        { node -> node.takeIf { it.isString }?.let { SaveAiKeyRequest(it.stringValue()) } },
    )

class SetDailyAiLimitRequestDeserializer :
    UnquotedBodyDeserializer<SetDailyAiLimitRequest>(
        SetDailyAiLimitRequest::class.java,
        "dailyLimitUsd",
        { node -> node.takeIf { it.isNumber }?.let { SetDailyAiLimitRequest(it.decimalValue()) } },
    )

@JsonDeserialize(using = SaveAiKeyRequestDeserializer::class)
data class SaveAiKeyRequest(
    @field:Schema(description = "API key of the pod's account at the AI provider", example = "sk-ant-api03-...")
    val key: String,
) {
    // Spring logs request objects at DEBUG
    override fun toString(): String = "SaveAiKeyRequest(key=****)"
}

@JsonDeserialize(using = SetDailyAiLimitRequestDeserializer::class)
data class SetDailyAiLimitRequest(
    @field:Schema(description = "Most the pod spends in a day, in US dollars, 0.10 to 100.00", example = "2.50")
    val dailyLimitUsd: BigDecimal,
)

data class AiKeyResponse(
    @field:Schema(description = "Whether there is a key, whether it can be read, and whether the AI service refused it")
    val state: AiKeyState,
    @field:Schema(description = "Last four characters of the key; left out without a key", example = "wXyZ")
    val lastFour: String?,
    @field:Schema(description = "When the key was saved; left out without a key", format = "date-time")
    val savedAt: String?,
)

data class AiAccountResponse(
    val key: AiKeyResponse,
    @field:Schema(description = "False when the server has no AI_KEY_SECRET")
    val canSaveKey: Boolean,
    @field:Schema(description = "Daily AI limit in US dollars", example = "1.00")
    val dailyLimitUsd: BigDecimal,
    @field:Schema(description = "What today's calls have cost, in US dollars", example = "0.0123")
    val spentTodayUsd: BigDecimal,
    val helpers: AiHelpersResponse,
)

data class AiHelpersResponse(
    @field:Schema(description = "Whether the AI helpers ask the service")
    val on: Boolean,
    @field:Schema(description = "Why they do not; left out when on is true")
    val reason: AiOffReason?,
)

data class AiKeyTestResponse(
    val result: AiKeyTestResult,
)

private const val NANO_SCALE = 9
private const val CENT_SCALE = 2

/** All the parts of a cent that there are, and never fewer than two decimals. */
private fun spentUsd(nanoUsd: Long): BigDecimal {
    val usd = BigDecimal.valueOf(nanoUsd, NANO_SCALE).stripTrailingZeros()
    return usd.setScale(maxOf(usd.scale(), CENT_SCALE))
}

fun AiAccountView.toResponse() =
    AiAccountResponse(
        key = AiKeyResponse(keyState, lastFour, savedAt?.toString()),
        canSaveKey = canSaveKey,
        dailyLimitUsd = dailyLimit.toUsd(),
        spentTodayUsd = spentUsd(spentTodayNanoUsd),
        helpers = AiHelpersResponse(on = helpers.reason == null, reason = helpers.reason),
    )
