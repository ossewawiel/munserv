package com.munserv.wards.repository

import com.munserv.shared.types.PodId
import com.munserv.wards.domain.Ward
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

/**
 * Spring Data JPA repository interface for direct database access.
 */
interface WardJpaRepository : JpaRepository<WardEntity, UUID> {
    fun findByPodIdOrderByNameAsc(podId: UUID): List<WardEntity>
}

/**
 * Implementation of WardRepository using Spring Data JPA.
 */
@Repository
class JpaWardRepository(
    private val jpaRepository: WardJpaRepository,
) : WardRepository {
    override fun findByPodId(podId: PodId): List<Ward> = jpaRepository.findByPodIdOrderByNameAsc(podId.value).map { it.toDomain() }
}
