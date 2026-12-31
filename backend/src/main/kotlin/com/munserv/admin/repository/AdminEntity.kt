package com.munserv.admin.repository

import com.munserv.admin.domain.Admin
import com.munserv.admin.domain.AdminRole
import com.munserv.admin.domain.OnboardingStatus
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.PodId
import com.munserv.shared.types.SectorId
import com.munserv.shared.types.WardId
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.ColumnTransformer
import org.hibernate.annotations.DynamicUpdate
import java.time.Instant
import java.util.UUID

/**
 * JPA entity for admins table.
 * Admins manage at different organizational levels: sector, ward, or pod.
 */
@Entity
@Table(name = "admins")
// Stops a save from writing back old values, such as an empty deleted_at, over a change made since the load (#784)
@DynamicUpdate
class AdminEntity(
    @Id
    val id: UUID,
    @Column(name = "pod_id")
    val podId: UUID? = null,
    @Column(name = "ward_id")
    val wardId: UUID? = null,
    @Column(name = "sector_id")
    val sectorId: UUID? = null,
    @Column(nullable = false, length = 255)
    val email: String,
    @Column(name = "password_hash", nullable = false, length = 255)
    val passwordHash: String,
    @Column(name = "display_name", nullable = false, length = 100)
    val displayName: String,
    @Column(name = "known_as", length = 50)
    val knownAs: String? = null,
    @Column(name = "contact_phone", length = 20)
    val contactPhone: String? = null,
    @Column(name = "address", length = 255)
    val address: String? = null,
    @Column(nullable = false, columnDefinition = "admin_role")
    @ColumnTransformer(write = "?::admin_role")
    val role: String,
    @Column(name = "onboarding_status", columnDefinition = "onboarding_status")
    @ColumnTransformer(write = "?::onboarding_status")
    val onboardingStatus: String = OnboardingStatus.ACTIVE.toDbValue(),
    @Column(name = "temporary_password_hash", length = 255)
    val temporaryPasswordHash: String? = null,
    @Column(name = "onboarding_completed_at")
    val onboardingCompletedAt: Instant? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,
    @Column(name = "updated_at", nullable = false)
    val updatedAt: Instant,
    @Column(name = "deleted_at")
    val deletedAt: Instant? = null,
) {
    /**
     * Convert JPA entity to domain model.
     */
    fun toDomain(): Admin =
        Admin(
            id = AdminId(id),
            podId = podId?.let { PodId(it) },
            wardId = wardId?.let { WardId(it) },
            sectorId = sectorId?.let { SectorId(it) },
            email = email,
            displayName = displayName,
            knownAs = knownAs,
            contactPhone = contactPhone,
            address = address,
            role = AdminRole.fromDbValue(role),
            onboardingStatus = OnboardingStatus.fromDbValue(onboardingStatus),
            onboardingCompletedAt = onboardingCompletedAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
        )

    companion object {
        /**
         * Convert domain model to JPA entity.
         */
        fun fromDomain(
            admin: Admin,
            passwordHash: String,
            temporaryPasswordHash: String? = null,
        ): AdminEntity =
            AdminEntity(
                id = admin.id.value,
                podId = admin.podId?.value,
                wardId = admin.wardId?.value,
                sectorId = admin.sectorId?.value,
                email = admin.email,
                passwordHash = passwordHash,
                displayName = admin.displayName,
                knownAs = admin.knownAs,
                contactPhone = admin.contactPhone,
                address = admin.address,
                role = admin.role.toDbValue(),
                onboardingStatus = admin.onboardingStatus.toDbValue(),
                temporaryPasswordHash = temporaryPasswordHash,
                onboardingCompletedAt = admin.onboardingCompletedAt,
                createdAt = admin.createdAt,
                updatedAt = admin.updatedAt,
                deletedAt = admin.deletedAt,
            )
    }
}
