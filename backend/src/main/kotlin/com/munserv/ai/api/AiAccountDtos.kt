package com.munserv.ai.api

import com.munserv.ai.domain.AiKeyState
import com.munserv.ai.service.AiAccountView
import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal

data class SaveAiKeyRequest(
    @field:Schema(description = "API key of the pod's account at the AI provider", example = "sk-ant-api03-...")
    val key: String,
) {
    // Spring logs request objects at DEBUG
    override fun toString(): String = "SaveAiKeyRequest(key=****)"
}

data class SetDailyAiLimitRequest(
    @field:Schema(description = "Most the pod spends in a day, in US dollars, 0.10 to 100.00", example = "2.50")
    val dailyLimitUsd: BigDecimal,
)

data class AiKeyResponse(
    @field:Schema(description = "Whether there is a key, and whether it can be read")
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
)

fun AiAccountView.toResponse() =
    AiAccountResponse(
        key = AiKeyResponse(keyState, lastFour, savedAt?.toString()),
        canSaveKey = canSaveKey,
        dailyLimitUsd = dailyLimit.toUsd(),
    )
