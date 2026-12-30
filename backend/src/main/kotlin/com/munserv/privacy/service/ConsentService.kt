package com.munserv.privacy.service

import com.munserv.privacy.domain.Consent
import com.munserv.privacy.domain.ConsentId
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.privacy.repository.ConsentRepository
import com.munserv.shared.types.MemberId
import org.springframework.stereotype.Service
import java.time.Clock

sealed interface AcceptResult {
    /** The member has a consent for the current version, new or from before. */
    data object Accepted : AcceptResult

    data object Outdated : AcceptResult
}

@Service
class ConsentService(
    private val repository: ConsentRepository,
    private val noticeService: PrivacyNoticeService,
    private val clock: Clock,
) {
    /** A person may only accept the current version: any other means they read an old text. */
    fun check(version: NoticeVersion): Boolean = version == noticeService.currentVersion

    fun record(
        memberId: MemberId,
        version: NoticeVersion,
        language: NoticeLanguage,
    ): Consent = repository.save(newConsent(memberId, version, language))

    fun accept(
        memberId: MemberId,
        version: NoticeVersion,
        language: NoticeLanguage,
    ): AcceptResult {
        if (!check(version)) return AcceptResult.Outdated
        repository.saveIfAbsent(newConsent(memberId, version, language))
        return AcceptResult.Accepted
    }

    /** The current version while the member has no consent for it, else null. */
    fun versionToAccept(memberId: MemberId): NoticeVersion? = noticeService.currentVersion.takeUnless { repository.existsFor(memberId, it) }

    private fun newConsent(
        memberId: MemberId,
        version: NoticeVersion,
        language: NoticeLanguage,
    ) = Consent(
        id = ConsentId.generate(),
        memberId = memberId,
        noticeVersion = version,
        noticeLanguage = language,
        acceptedAt = clock.instant(),
    )
}
