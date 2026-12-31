package com.munserv.privacy.domain

import com.munserv.shared.types.MemberId
import java.time.Instant
import java.util.UUID

@JvmInline
value class ConsentId(
    val value: UUID,
) {
    override fun toString(): String = value.toString()

    companion object {
        fun generate(): ConsentId = ConsentId(UUID.randomUUID())
    }
}

/** The record that a member accepted one version of the privacy notice, in one language, at one time. */
data class Consent(
    val id: ConsentId,
    val memberId: MemberId,
    val noticeVersion: NoticeVersion,
    val noticeLanguage: NoticeLanguage,
    val acceptedAt: Instant,
)

/** The notice a person says they accepted; the two parts never travel alone. */
data class AcceptedNotice(
    val version: NoticeVersion,
    val language: NoticeLanguage,
)
