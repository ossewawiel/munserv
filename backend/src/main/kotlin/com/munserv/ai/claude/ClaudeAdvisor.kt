package com.munserv.ai.claude

import com.fasterxml.jackson.annotation.JsonProperty
import com.munserv.ai.config.AiProperties
import com.munserv.ai.config.AiThinking
import com.munserv.ai.domain.AiAdvisor
import com.munserv.ai.domain.AiKey
import com.munserv.ai.domain.AiPicture
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.domain.AiReply
import com.munserv.ai.domain.AiUsage
import org.slf4j.LoggerFactory
import org.springframework.core.env.Environment
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.net.http.HttpClient
import java.net.http.HttpConnectTimeoutException
import java.time.Duration
import java.util.Base64
import kotlin.time.measureTimedValue

/**
 * [AiAdvisor] with Claude, on Anthropic's `POST /v1/messages`. It makes one try and lets no exception out.
 *
 * Anthropic's own library is not used: its Jackson 2 Kotlin module changes the API contract this backend publishes.
 */
@Component
class ClaudeAdvisor(
    private val properties: AiProperties,
    environment: Environment,
) : AiAdvisor {
    private val log = LoggerFactory.getLogger(javaClass)
    private val mapper = jacksonObjectMapper()

    // One HTTP client for all calls; the key belongs to the call
    private val http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build()

    init {
        // With this variable Anthropic's libraries and tools log requests, with their pictures and texts
        require(environment.getProperty(LOG_VARIABLE).isNullOrBlank()) {
            "$LOG_VARIABLE must stay unset: it asks for a log of what is sent to the AI service. Remove it and start again."
        }
    }

    override fun ask(
        key: AiKey,
        question: AiQuestion,
    ): AiReply {
        val (reply, duration) = measureTimedValue { send(key, question) }
        log.info(
            "AI call model={} result={} ms={}",
            question.model,
            reply.javaClass.simpleName,
            duration.inWholeMilliseconds,
        )
        return reply
    }

    private fun send(
        key: AiKey,
        question: AiQuestion,
    ): AiReply {
        val thinking = properties.models[question.model]?.thinking ?: return AiReply.Failed(mayCost = false)
        // The HTTP client quotes a header value it cannot send in its exception text
        if (key.value.any { it !in PRINTABLE_ASCII }) return AiReply.KeyRefused
        return try {
            post(key, question, thinking)
        } catch (e: ResourceAccessException) {
            AiReply.Failed(mayCost = mayHaveArrived(e))
        } catch (e: RuntimeException) {
            // Only the class: the text of an unknown exception may hold anything
            log.warn("AI call failed with {}", e.javaClass.name)
            AiReply.Failed(mayCost = true)
        }
    }

    private fun post(
        key: AiKey,
        question: AiQuestion,
        thinking: AiThinking,
    ): AiReply {
        val requestFactory = JdkClientHttpRequestFactory(http).apply { setReadTimeout(question.timeout) }
        return RestClient
            .builder()
            .baseUrl(properties.baseUrl)
            .requestFactory(requestFactory)
            .build()
            .post()
            .uri("/v1/messages")
            .header("x-api-key", key.value)
            .header("anthropic-version", API_VERSION)
            .contentType(MediaType.APPLICATION_JSON)
            // As bytes, so that Spring's DEBUG log shows neither the pictures nor the text
            .body(mapper.writeValueAsBytes(bodyOf(question, thinking)))
            .exchange { _, response ->
                val status = response.statusCode
                if (status.is2xxSuccessful) replyOf(response.body.readBytes()) else refusalOf(status.value())
            }
    }

    private fun bodyOf(
        question: AiQuestion,
        thinking: AiThinking,
    ): Map<String, Any> {
        val format = mapOf("type" to "json_schema", "schema" to question.answerSchema)
        val body =
            mapOf(
                "model" to question.model,
                "max_tokens" to question.maxAnswerTokens,
                "system" to question.instructions,
                "messages" to listOf(mapOf("role" to "user", "content" to contentOf(question))),
            )
        return when (thinking) {
            AiThinking.OFF -> {
                body + ("thinking" to mapOf("type" to "disabled")) + ("output_config" to mapOf("format" to format))
            }

            AiThinking.LOW -> {
                body + ("output_config" to mapOf("format" to format, "effort" to "low"))
            }
        }
    }

    /** The pictures, each after its number, and then the text. */
    private fun contentOf(question: AiQuestion): List<Map<String, Any>> =
        question.pictures.flatMapIndexed { index, picture -> listOf(textBlock("Image ${index + 1}:"), imageBlock(picture)) } +
            textBlock(question.text)

    private fun textBlock(text: String): Map<String, Any> = mapOf("type" to "text", "text" to text)

    private fun imageBlock(picture: AiPicture): Map<String, Any> =
        mapOf(
            "type" to "image",
            "source" to
                mapOf(
                    "type" to "base64",
                    "media_type" to MediaType.IMAGE_JPEG_VALUE,
                    "data" to Base64.getEncoder().encodeToString(picture.jpeg),
                ),
        )

    private fun replyOf(body: ByteArray): AiReply {
        val message = mapper.readValue<ClaudeMessage>(body)
        val usage = AiUsage(message.usage.inputTokens, message.usage.outputTokens)
        if (message.stopReason != END_TURN) return AiReply.NoAnswer(usage)
        val json = message.content.firstNotNullOfOrNull { it.text }
        return if (json.isNullOrBlank()) AiReply.Failed(mayCost = true) else AiReply.Answer(json, usage)
    }

    private fun refusalOf(status: Int): AiReply =
        when (status) {
            UNAUTHORIZED, FORBIDDEN -> AiReply.KeyRefused
            PAYMENT_REQUIRED -> AiReply.NoCredit
            TOO_MANY_REQUESTS, OVERLOADED -> AiReply.Busy
            else -> AiReply.Failed(mayCost = status >= FIRST_SERVER_ERROR)
        }

    /** False only when no connection came about, so the service cannot have got the question. */
    private fun mayHaveArrived(failure: Throwable): Boolean =
        generateSequence(failure) { it.cause }.none {
            it is ConnectException ||
                it is HttpConnectTimeoutException ||
                it is UnknownHostException ||
                it is NoRouteToHostException
        }

    private data class ClaudeMessage(
        @param:JsonProperty("stop_reason") val stopReason: String?,
        val content: List<ClaudeBlock>,
        val usage: ClaudeUsage,
    )

    /** Only a text block has [text]; a thinking block has none. */
    private data class ClaudeBlock(
        val text: String?,
    )

    private data class ClaudeUsage(
        @param:JsonProperty("input_tokens") val inputTokens: Long,
        @param:JsonProperty("output_tokens") val outputTokens: Long,
    )

    private companion object {
        const val LOG_VARIABLE = "ANTHROPIC_LOG"
        const val API_VERSION = "2023-06-01"
        const val END_TURN = "end_turn"
        const val UNAUTHORIZED = 401
        const val PAYMENT_REQUIRED = 402
        const val FORBIDDEN = 403
        const val TOO_MANY_REQUESTS = 429
        const val FIRST_SERVER_ERROR = 500
        const val OVERLOADED = 529
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        val PRINTABLE_ASCII = ' '..'~'
    }
}
