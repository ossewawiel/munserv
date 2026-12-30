package com.munserv.privacy.repository

import com.munserv.privacy.domain.Consent
import com.munserv.shared.types.MemberId

interface ConsentRepository {
    fun save(consent: Consent): Consent

    fun findByMemberId(memberId: MemberId): List<Consent>
}
