package com.munserv.wards.repository

import com.munserv.shared.types.PodId
import com.munserv.shared.types.WardId
import com.munserv.wards.domain.Ward
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

/**
 * Read-only JPA entity for the wards table. The center and boundary columns are not mapped.
 */
@Entity
@Table(name = "wards")
class WardEntity(
    @Id
    val id: UUID,
    @Column(name = "pod_id", nullable = false)
    val podId: UUID,
    @Column(nullable = false, length = 100)
    val name: String,
) {
    fun toDomain(): Ward =
        Ward(
            id = WardId(id),
            podId = PodId(podId),
            name = name,
        )
}
