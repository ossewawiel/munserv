package com.munserv.privacy.service

import com.munserv.privacy.domain.Consent
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.privacy.repository.ConsentRepository
import com.munserv.shared.types.MemberId
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ConsentServiceTest {
    private val now = Instant.parse("2026-01-05T10:00:00Z")
    private val current = requireNotNull(NoticeVersion.parse("2"))
    private val old = requireNotNull(NoticeVersion.parse("1"))
    private val repository: ConsentRepository = mockk()
    private val noticeService: PrivacyNoticeService = mockk { every { currentVersion } returns current }
    private val service = ConsentService(repository, noticeService, Clock.fixed(now, ZoneOffset.UTC))

    @Test
    fun `should accept the version when it is the current one`() {
        service.check(current) shouldBe true
    }

    @Test
    fun `should refuse the version when it is not the current one`() {
        service.check(old) shouldBe false
    }

    @Test
    fun `should save the consent with the time of the clock when recording`() {
        val memberId = MemberId.generate()
        val saved = slot<Consent>()
        every { repository.save(capture(saved)) } answers { saved.captured }

        val consent = service.record(memberId, current, NoticeLanguage.ZU)

        consent.memberId shouldBe memberId
        consent.noticeVersion shouldBe current
        consent.noticeLanguage shouldBe NoticeLanguage.ZU
        consent.acceptedAt shouldBe now
        verify(exactly = 1) { repository.save(consent) }
    }
}
