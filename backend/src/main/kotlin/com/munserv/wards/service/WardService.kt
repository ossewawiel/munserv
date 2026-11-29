package com.munserv.wards.service

import com.munserv.shared.types.PodId
import com.munserv.wards.domain.Ward
import com.munserv.wards.repository.WardRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Service layer for ward reads.
 */
@Service
class WardService(
    private val wardRepository: WardRepository,
) {
    /**
     * The pod's wards, ordered by name; empty for a pod without wards.
     */
    @Transactional(readOnly = true)
    fun listForPod(podId: PodId): List<Ward> = wardRepository.findByPodId(podId)
}
