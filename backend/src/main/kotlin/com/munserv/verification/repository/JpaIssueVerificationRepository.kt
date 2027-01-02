package com.munserv.verification.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.UUID

/** One row of the per-sector pending aggregate: a null assignee means unassigned. */
interface PendingByAssigneeRow {
    val assignedTo: UUID?
    val pending: Long
}

/**
 * Spring Data JPA repository for Issue Verification entities.
 */
@Repository
interface JpaIssueVerificationRepository : JpaRepository<IssueVerificationEntity, UUID> {
    fun findByIssueId(issueId: UUID): List<IssueVerificationEntity>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM IssueVerificationEntity v WHERE v.id = :id")
    fun findByIdForUpdate(id: UUID): IssueVerificationEntity?

    /** Locks the rows, so that one which was answered meanwhile falls out. Serves expiry only. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByIssueIdAndStatus(
        issueId: UUID,
        status: String,
    ): List<IssueVerificationEntity>

    /** Locks the rows, so that one which was answered meanwhile falls out. Serves expiry only. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByAssignedToAndStatus(
        assignedTo: UUID,
        status: String,
    ): List<IssueVerificationEntity>

    @Query(
        """
        SELECT v FROM IssueVerificationEntity v
        JOIN com.munserv.issues.repository.IssueEntity i ON i.id = v.issueId
        WHERE i.sectorId = :sectorId
        AND v.status = 'pending'
        AND (v.assignedTo = :memberId OR v.assignedTo IS NULL)
        """,
    )
    fun findPendingForGroundAdmin(
        sectorId: UUID,
        memberId: UUID,
    ): List<IssueVerificationEntity>

    @Query(
        """
        SELECT v.assignedTo AS assignedTo, COUNT(v) AS pending FROM IssueVerificationEntity v
        JOIN com.munserv.issues.repository.IssueEntity i ON i.id = v.issueId
        WHERE i.sectorId = :sectorId
        AND v.status = 'pending'
        GROUP BY v.assignedTo
        """,
    )
    fun countPendingInSectorByAssignee(sectorId: UUID): List<PendingByAssigneeRow>

    @Query(
        """
        SELECT COUNT(v) FROM IssueVerificationEntity v
        WHERE v.verifiedBy = :memberId
        AND v.status = 'completed'
        """,
    )
    fun countCompletedByMember(memberId: UUID): Long

    fun existsByIssueIdAndVerificationTypeAndStatus(
        issueId: UUID,
        verificationType: String,
        status: String,
    ): Boolean
}
