package com.munserv.privacy.repository

import com.munserv.privacy.domain.Consent
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.shared.types.MemberId
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

interface SpringDataConsentRepository : JpaRepository<ConsentEntity, UUID> {
    fun findByMemberId(memberId: UUID): List<ConsentEntity>

    fun existsByMemberIdAndNoticeVersion(
        memberId: UUID,
        noticeVersion: String,
    ): Boolean

    @Transactional
    @Modifying
    @Query(
        value = """
            INSERT INTO consents (id, member_id, notice_version, notice_language, accepted_at)
            VALUES (:id, :memberId, :noticeVersion, :noticeLanguage, :acceptedAt)
            ON CONFLICT (member_id, notice_version) DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertIfAbsent(
        id: UUID,
        memberId: UUID,
        noticeVersion: String,
        noticeLanguage: String,
        acceptedAt: Instant,
    ): Int
}

@Repository
class JpaConsentRepository(
    private val jpa: SpringDataConsentRepository,
) : ConsentRepository {
    override fun save(consent: Consent): Consent = jpa.save(ConsentEntity.fromDomain(consent)).toDomain()

    override fun saveIfAbsent(consent: Consent): Boolean =
        jpa.insertIfAbsent(
            id = consent.id.value,
            memberId = consent.memberId.value,
            noticeVersion = consent.noticeVersion.value,
            noticeLanguage = consent.noticeLanguage.wire,
            acceptedAt = consent.acceptedAt,
        ) == 1

    override fun existsFor(
        memberId: MemberId,
        version: NoticeVersion,
    ): Boolean = jpa.existsByMemberIdAndNoticeVersion(memberId.value, version.value)

    override fun findByMemberId(memberId: MemberId): List<Consent> = jpa.findByMemberId(memberId.value).map { it.toDomain() }
}
