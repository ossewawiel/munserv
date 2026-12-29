package com.munserv.ai.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.math.BigDecimal
import java.time.Duration

/** Where the AI service is, and what each of its models costs. */
@ConfigurationProperties("munserv.ai")
data class AiProperties(
    val baseUrl: String,
    val models: Map<String, AiModel>,
    val helpers: AiHelperSettings,
    /** For a pod without real residents: takes the place of the privacy notice. */
    val inventedDataOnly: Boolean = false,
)

data class AiHelperSettings(
    val photoCheck: AiCallSettings,
    val reportSuggestion: AiCallSettings,
    val duplicateHint: AiCallSettings,
)

/** How one helper asks. */
data class AiCallSettings(
    val model: String,
    val maxAnswerTokens: Int,
    val timeout: Duration,
)

data class AiModel(
    val inputUsdPerMillion: BigDecimal,
    val outputUsdPerMillion: BigDecimal,
    val thinking: AiThinking,
)

/** How much a model thinks: not at all, or as little as it can. */
enum class AiThinking {
    OFF,
    LOW,
}
