package com.munserv.privacy.repository

import com.munserv.privacy.domain.Consent
import com.munserv.shared.types.MemberId
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

interface SpringDataConsentRepository : JpaRepository<ConsentEntity, UUID> {
    fun findByMemberId(memberId: UUID): List<ConsentEntity>
}

@Repository
class JpaConsentRepository(
    private val jpa: SpringDataConsentRepository,
) : ConsentRepository {
    override fun save(consent: Consent): Consent = jpa.save(ConsentEntity.fromDomain(consent)).toDomain()

    override fun findByMemberId(memberId: MemberId): List<Consent> = jpa.findByMemberId(memberId.value).map { it.toDomain() }
}
