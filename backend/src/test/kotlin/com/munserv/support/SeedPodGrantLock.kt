package com.munserv.support

import com.munserv.support.domain.SupportGrantId
import com.munserv.support.domain.SupportGrantStatus
import com.munserv.support.repository.SupportGrantRepository
import java.time.Instant

/**
 * `uq_support_grants_one_active_per_pod` allows one active grant, and `uq_pods_single_pod` refuses a second pod.
 * So every Spring test class that saves or reads the seed pod's active grant holds [KEY] as a JUnit resource lock.
 */
object SeedPodGrantLock {
    const val KEY = "support_grants.seed_pod_active"

    fun revokeIfActive(
        repository: SupportGrantRepository,
        id: SupportGrantId?,
    ) {
        val grant = id?.let { repository.findById(it) } ?: return
        if (grant.status.canTransitionTo(SupportGrantStatus.REVOKED)) {
            repository.save(grant.revoked(Instant.now(), null))
        }
    }
}
