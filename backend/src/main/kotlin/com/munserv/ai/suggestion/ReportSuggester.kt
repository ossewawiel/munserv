package com.munserv.ai.suggestion

import com.munserv.ai.config.AiProperties
import com.munserv.ai.domain.AiHelper
import com.munserv.ai.domain.AiPicture
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.service.AiCalls
import com.munserv.ai.service.AiHelpersState
import com.munserv.ai.service.AiHelpersStateReader
import com.munserv.ai.service.AiOutcome
import com.munserv.ai.service.AiPictureMaker
import com.munserv.issues.domain.IssueType
import com.munserv.photos.service.PhotoFormat
import com.munserv.pod.service.PodService
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.shared.ratelimit.WindowCounter
import com.munserv.shared.types.MemberId
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.time.Duration
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.time.TimeSource
import kotlin.time.toJavaDuration

private const val MAX_DESCRIPTION = 200
private const val NO_PROBLEM = "none"

/** What the app may offer the member: a type and a short text. Never used for the report itself. */
data class ReportSuggestion(
    val type: IssueType,
    val description: String,
) {
    companion object {
        private val SENTENCE_END = Regex("[.!?](?=\\s|$)")
        private val SPACES = Regex("[\\s\\p{Z}]+")

        // Nobody sees them, a database can refuse them, and some turn the text around
        private val CONTROL_AND_FORMAT = Regex("[\\p{Cc}\\p{Cf}&&[^\\s]]")

        /**
         * Null when [description] has no letter, or is longer than 200 characters without a full
         * sentence within them.
         */
        fun of(
            type: IssueType,
            description: String,
        ): ReportSuggestion? {
            val text = description.replace(CONTROL_AND_FORMAT, "").replace(SPACES, " ").trim()
            val fitting =
                if (text.length <= MAX_DESCRIPTION) {
                    text
                } else {
                    SENTENCE_END
                        .findAll(text)
                        .lastOrNull { it.range.first < MAX_DESCRIPTION }
                        ?.let { text.substring(0, it.range.first + 1) }
                        .orEmpty()
                }
            return fitting.takeIf { it.any(Char::isLetter) }?.let { ReportSuggestion(type, it) }
        }
    }
}

sealed interface SuggestionResult {
    data class Suggested(
        val suggestion: ReportSuggestion,
    ) : SuggestionResult

    /** The app needs no reason. */
    data object Nothing : SuggestionResult

    data object NotAPicture : SuggestionResult
}

/**
 * Asks the AI service what a photo shows. The photo and the answer stay in memory only: see also
 * `file-size-threshold` in application.yml and [com.munserv.photos.service.PhotoRewriter].
 * The question holds nothing of the member, the place or the sector.
 */
@Service
class ReportSuggester(
    private val calls: AiCalls,
    private val helpersState: AiHelpersStateReader,
    private val pictures: AiPictureMaker,
    private val properties: AiProperties,
    private val podService: PodService,
    private val objectMapper: ObjectMapper,
    clock: Clock,
    @Value("\${munserv.ai.suggestions-per-member-per-hour}") private val perHour: Int,
) {
    private val asked = WindowCounter(Duration.ofHours(1), clock)
    private val making = Semaphore(PICTURES_AT_ONCE)
    private val instructions = ClassPathResource("ai/report-suggestion.md").getContentAsString(Charsets.UTF_8)

    fun isOn(): Boolean = podService.currentPodId()?.let { helpersState.stateOf(it) } == AiHelpersState.On

    fun suggest(
        member: MemberId,
        photo: ByteArray,
        language: NoticeLanguage,
    ): SuggestionResult {
        val started = TimeSource.Monotonic.markNow()
        if (PhotoFormat.of(photo) == null) return SuggestionResult.NotAPicture
        // Counted before the work and the call, so that calls at the same moment cannot pass the limit
        if (asked.take(member.value.toString()) > perHour) return SuggestionResult.Nothing
        val pixels = pictures.pixelsOf(photo) ?: return SuggestionResult.NotAPicture
        if (pixels > MAX_PIXELS || !making.tryAcquire(WAIT_FOR_TURN.toMillis(), TimeUnit.MILLISECONDS)) {
            return SuggestionResult.Nothing
        }
        val picture =
            try {
                pictures.make(photo)
            } finally {
                making.release()
            }
        return if (picture == null) SuggestionResult.NotAPicture else ask(picture, language, started)
    }

    /** The picture and the call share one time limit, so the call gets what the picture left. */
    private fun ask(
        picture: AiPicture,
        language: NoticeLanguage,
        started: TimeSource.Monotonic.ValueTimeMark,
    ): SuggestionResult {
        val left = properties.helpers.reportSuggestion.timeout - started.elapsedNow().toJavaDuration()
        if (left < SHORTEST_CALL) return SuggestionResult.Nothing
        return when (val outcome = calls.ask(AiHelper.REPORT_SUGGESTION, question(picture, language, left))) {
            is AiOutcome.Answer -> read(outcome.json)
            is AiOutcome.NoAnswer, is AiOutcome.NotAsked, is AiOutcome.TryLater -> SuggestionResult.Nothing
        }
    }

    private fun question(
        picture: AiPicture,
        language: NoticeLanguage,
        timeout: Duration,
    ): AiQuestion {
        val settings = properties.helpers.reportSuggestion
        return AiQuestion(
            model = settings.model,
            instructions = instructions,
            pictures = listOf(picture),
            text = "Write the description in ${nameOf(language)}.",
            answerSchema = ANSWER_SCHEMA,
            maxAnswerTokens = settings.maxAnswerTokens,
            timeout = timeout,
        )
    }

    private fun nameOf(language: NoticeLanguage): String =
        when (language) {
            NoticeLanguage.EN -> "English"
            NoticeLanguage.AF -> "Afrikaans"
            NoticeLanguage.ZU -> "isiZulu"
        }

    /** An answer that is not as the schema says gives nothing: `none` is no issue type. */
    private fun read(json: String): SuggestionResult {
        val answer = runCatching { objectMapper.readTree(json) }.getOrNull() ?: return SuggestionResult.Nothing
        val wire = answer.path("type").asString("")
        val type = IssueType.entries.firstOrNull { it.toApiString() == wire } ?: return SuggestionResult.Nothing
        val suggestion = ReportSuggestion.of(type, answer.path("description").asString(""))
        return suggestion?.let { SuggestionResult.Suggested(it) } ?: SuggestionResult.Nothing
    }

    private companion object {
        /** The app sends a copy of 1000 pixels. Four megapixels leave room for another client. */
        const val MAX_PIXELS = 4_000_000L

        /** Each picture takes tens of megabytes while it is made smaller. */
        const val PICTURES_AT_ONCE = 4
        val WAIT_FOR_TURN: Duration = Duration.ofSeconds(2)
        val SHORTEST_CALL: Duration = Duration.ofSeconds(1)
        val ANSWER_SCHEMA: Map<String, Any> =
            mapOf(
                "type" to "object",
                "properties" to
                    mapOf(
                        "type" to mapOf("type" to "string", "enum" to IssueType.entries.map { it.toApiString() } + NO_PROBLEM),
                        "description" to mapOf("type" to "string"),
                    ),
                "required" to listOf("type", "description"),
                "additionalProperties" to false,
            )
    }
}
