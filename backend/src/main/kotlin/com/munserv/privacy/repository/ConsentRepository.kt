package com.munserv.privacy.repository

import com.munserv.privacy.domain.Consent
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.shared.types.MemberId

interface ConsentRepository {
    fun save(consent: Consent): Consent

    /** False when the member already has a consent for this version; the first one stays. */
    fun saveIfAbsent(consent: Consent): Boolean

    fun existsFor(
        memberId: MemberId,
        version: NoticeVersion,
    ): Boolean

    fun findByMemberId(memberId: MemberId): List<Consent>
}
