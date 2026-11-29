package com.munserv.wards.repository

import com.munserv.shared.types.PodId
import com.munserv.wards.domain.Ward

/**
 * Read access to the wards of a pod.
 */
interface WardRepository {
    /**
     * The pod's wards, ordered by name; empty for a pod without wards.
     */
    fun findByPodId(podId: PodId): List<Ward>
}
