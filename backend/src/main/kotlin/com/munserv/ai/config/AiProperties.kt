package com.munserv.ai.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.math.BigDecimal

/** Where the AI service is, and what each of its models costs. */
@ConfigurationProperties("munserv.ai")
data class AiProperties(
    val baseUrl: String,
    val models: Map<String, AiModel>,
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
