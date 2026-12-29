package com.munserv.ai.domain

import java.time.Duration

/** Asks an AI service one question about pictures. Nothing outside this module knows which service. */
interface AiAdvisor {
    fun ask(
        key: AiKey,
        question: AiQuestion,
    ): AiReply
}

/** A small JPEG without metadata, ready to be sent. */
class AiPicture(
    val jpeg: ByteArray,
)

data class AiQuestion(
    val model: String,
    val instructions: String,
    val pictures: List<AiPicture>,
    val text: String,
    /** The JSON schema that the answer follows. */
    val answerSchema: Map<String, Any>,
    val maxAnswerTokens: Int,
    val timeout: Duration,
)

/** The tokens a call is billed for. */
data class AiUsage(
    val inputTokens: Long,
    val outputTokens: Long,
)

sealed interface AiReply {
    data class Answer(
        val json: String,
        val usage: AiUsage,
    ) : AiReply

    /** The service declined, or cut the answer off. The call is billed all the same. */
    data class NoAnswer(
        val usage: AiUsage,
    ) : AiReply

    data object KeyRefused : AiReply

    data object NoCredit : AiReply

    data object Busy : AiReply

    /** [mayCost] is true when the question may have reached the service, as after a timeout. */
    data class Failed(
        val mayCost: Boolean,
    ) : AiReply
}
