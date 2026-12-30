package com.munserv.ai.suggestion

import com.munserv.ai.config.AiProperties
import com.munserv.ai.domain.AiPicture
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.service.AiCalls
import com.munserv.ai.service.AiOutcome
import com.munserv.ai.service.AiPictureMaker
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.shared.types.MemberId
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class ReportSuggesterTest {
    private val timeout = Duration.ofSeconds(3)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val calls = mockk<AiCalls>()
    private val pictures = mockk<AiPictureMaker>()
    private val properties =
        mockk<AiProperties> {
            every { helpers.reportSuggestion } returns mockk(relaxed = true) { every { timeout } returns this@ReportSuggesterTest.timeout }
        }

    private val suggester =
        ReportSuggester(calls, mockk(), pictures, properties, mockk(), jacksonObjectMapper(), Clock.systemUTC(), perHour = 10)

    private fun suggest() = suggester.suggest(MemberId(UUID.randomUUID()), jpeg, NoticeLanguage.EN)

    private fun making(
        takes: Duration,
        onStart: () -> Unit = {},
        onEnd: () -> Unit = {},
    ) {
        every { pictures.pixelsOf(any()) } returns 1_000_000
        every { pictures.make(any()) } answers {
            onStart()
            Thread.sleep(takes.toMillis())
            onEnd()
            AiPicture(jpeg)
        }
    }

    @Test
    fun `should give the call only the time that the picture left`() {
        val question = slot<AiQuestion>()
        every { calls.ask(any(), capture(question)) } returns AiOutcome.TryLater
        making(takes = Duration.ofMillis(500))

        suggest() shouldBe SuggestionResult.Nothing

        question.captured.timeout shouldBeLessThanOrEqualTo timeout - Duration.ofMillis(500)
    }

    @Test
    fun `should not ask when the picture left less than a second`() {
        making(takes = timeout - Duration.ofMillis(500))

        suggest() shouldBe SuggestionResult.Nothing

        verify(exactly = 0) { calls.ask(any(), any()) }
    }

    @Test
    fun `should make at most four pictures at the same moment`() {
        every { calls.ask(any(), any()) } returns AiOutcome.TryLater
        val now = AtomicInteger()
        val most = AtomicInteger()
        making(
            takes = Duration.ofMillis(100),
            onStart = { most.accumulateAndGet(now.incrementAndGet(), ::maxOf) },
            onEnd = { now.decrementAndGet() },
        )

        Executors.newFixedThreadPool(12).use { pool -> pool.invokeAll(List(12) { Callable { suggest() } }).forEach { it.get() } }

        most.get() shouldBeLessThanOrEqual 4
        verify(exactly = 12) { pictures.make(any()) }
    }

    @Test
    fun `should do no work for a member who asked too often`() {
        every { calls.ask(any(), any()) } returns AiOutcome.TryLater
        making(takes = Duration.ZERO)
        val member = MemberId(UUID.randomUUID())

        repeat(11) { suggester.suggest(member, jpeg, NoticeLanguage.EN) shouldBe SuggestionResult.Nothing }

        verify(exactly = 10) { pictures.pixelsOf(any()) }
    }
}
