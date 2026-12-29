package com.munserv.ai.service

import com.munserv.ai.config.AiProperties
import com.munserv.ai.domain.AiAccount
import com.munserv.ai.domain.AiKeyState
import com.munserv.ai.domain.AiOffReason
import com.munserv.ai.repository.AiAccountRepository
import com.munserv.ai.repository.AiCallRepository
import com.munserv.pod.service.PodService
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.domain.PrivacyNotice
import com.munserv.privacy.service.PrivacyNoticeService
import com.munserv.shared.types.PodId
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.LocalDate

private const val PROVIDER_NAME = "Anthropic"

/** Whether the helpers may ask. A pause ends by itself or by a new key; off needs the pod chief or the operator. */
sealed interface AiHelpersState {
    val reason: AiOffReason?

    data object On : AiHelpersState {
        override val reason: AiOffReason? = null
    }

    data class Paused(
        override val reason: AiOffReason,
    ) : AiHelpersState

    data class Off(
        override val reason: AiOffReason,
    ) : AiHelpersState

    companion object {
        private val PAUSES = setOf(AiOffReason.KEY_REFUSED, AiOffReason.LIMIT_REACHED)

        /** The state for all the reasons that hold. */
        fun of(holding: Set<AiOffReason>): AiHelpersState {
            val first = holding.minOrNull() ?: return On
            return if (first in PAUSES) Paused(first) else Off(first)
        }
    }
}

/** Reads whether the helpers of a pod are on, paused or off, and what they have spent today. */
@Service
class AiHelpersStateReader(
    private val accounts: AiAccountRepository,
    private val ledger: AiCallRepository,
    private val cipher: KeyCipher,
    private val notices: PrivacyNoticeService,
    private val properties: AiProperties,
    private val podService: PodService,
    private val clock: Clock,
) {
    fun stateOf(podId: PodId): AiHelpersState {
        val account = accounts.find(podId)
        val today = today(podId)
        val holding =
            listOfNotNull(
                when (keyState(account)) {
                    AiKeyState.NONE -> AiOffReason.NO_KEY
                    AiKeyState.UNREADABLE -> AiOffReason.KEY_UNREADABLE
                    AiKeyState.REFUSED -> AiOffReason.KEY_REFUSED
                    AiKeyState.READY -> null
                },
                AiOffReason.PRIVACY_NOTICE.takeUnless { properties.inventedDataOnly || noticeNamesProvider() },
                AiOffReason.LIMIT_REACHED.takeIf { account.limitReached(ledger.spentNanoUsd(podId, today), today) },
            )
        return AiHelpersState.of(holding.toSet())
    }

    fun keyState(account: AiAccount): AiKeyState {
        val key = account.key ?: return AiKeyState.NONE
        return when (cipher.decrypt(key.sealed, account.podId)) {
            is DecryptResult.Decrypted -> if (key.refusedAt == null) AiKeyState.READY else AiKeyState.REFUSED
            is DecryptResult.NoSecret, is DecryptResult.Unreadable -> AiKeyState.UNREADABLE
        }
    }

    /** The calendar day it is in the pod's time zone. */
    fun today(podId: PodId): LocalDate = LocalDate.ofInstant(clock.instant(), podService.timeZone(podId))

    fun spentTodayNanoUsd(podId: PodId): Long = ledger.spentNanoUsd(podId, today(podId))

    private fun noticeNamesProvider(): Boolean = NoticeLanguage.entries.all { namesProvider(notices.current(it)) }

    private fun namesProvider(notice: PrivacyNotice): Boolean =
        (listOf(notice.title) + notice.sections.flatMap { listOf(it.heading, it.text) })
            .any { it.contains(PROVIDER_NAME, ignoreCase = true) }
}
