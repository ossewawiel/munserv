package com.munserv.privacy.repository

import com.munserv.privacy.domain.Consent
import com.munserv.privacy.domain.ConsentId
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.shared.types.MemberId
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "consents")
class ConsentEntity(
    @Id
    val id: UUID,
    @Column(name = "member_id", nullable = false)
    val memberId: UUID,
    @Column(name = "notice_version", nullable = false)
    val noticeVersion: String,
    @Column(name = "notice_language", nullable = false)
    val noticeLanguage: String,
    @Column(name = "accepted_at", nullable = false)
    val acceptedAt: Instant,
) {
    fun toDomain(): Consent =
        Consent(
            id = ConsentId(id),
            memberId = MemberId(memberId),
            noticeVersion = checkNotNull(NoticeVersion.parse(noticeVersion)) { "Consent $id has a malformed version" },
            noticeLanguage = checkNotNull(NoticeLanguage.fromWire(noticeLanguage)) { "Consent $id has an unknown language" },
            acceptedAt = acceptedAt,
        )

    companion object {
        fun fromDomain(consent: Consent): ConsentEntity =
            ConsentEntity(
                id = consent.id.value,
                memberId = consent.memberId.value,
                noticeVersion = consent.noticeVersion.value,
                noticeLanguage = consent.noticeLanguage.wire,
                acceptedAt = consent.acceptedAt,
            )
    }
}
