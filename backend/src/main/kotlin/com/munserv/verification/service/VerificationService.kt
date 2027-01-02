package com.munserv.verification.service

import com.munserv.auth.repository.MemberRepository
import com.munserv.issues.domain.Issue
import com.munserv.issues.domain.IssueId
import com.munserv.issues.domain.IssueState
import com.munserv.issues.repository.IssueRepository
import com.munserv.issues.service.IssueResult
import com.munserv.issues.service.IssueService
import com.munserv.messages.service.MessageFactory
import com.munserv.messages.service.MessageService
import com.munserv.sectors.service.SectorSettingsResult
import com.munserv.sectors.service.SectorSettingsService
import com.munserv.shared.enums.GroundAdminStatus
import com.munserv.shared.enums.VerificationMode
import com.munserv.shared.security.AdminActor
import com.munserv.shared.security.SectorScopeService
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import com.munserv.verification.api.IssueVerificationResponse
import com.munserv.verification.api.PendingVerificationResponse
import com.munserv.verification.api.PendingVerificationsResponse
import com.munserv.verification.api.RequestVerificationRequest
import com.munserv.verification.api.SubmitVerificationRequest
import com.munserv.verification.api.VerificationHistoryResponse
import com.munserv.verification.domain.IssueVerification
import com.munserv.verification.domain.IssueVerificationId
import com.munserv.verification.domain.SectorPendingCounts
import com.munserv.verification.domain.VerificationOutcome
import com.munserv.verification.domain.VerificationStatus
import com.munserv.verification.domain.VerificationType
import com.munserv.verification.repository.IssueVerificationRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Service for managing the issue verification workflow.
 *
 * Handles:
 * - Requesting verifications (admin or automatic)
 * - Submitting verification results (Ground Admins)
 * - Issue state changes based on verification results
 * - Admin overrides
 */
@Service
class VerificationService(
    private val verificationRepository: IssueVerificationRepository,
    private val issueRepository: IssueRepository,
    private val memberRepository: MemberRepository,
    private val sectorSettingsService: SectorSettingsService,
    private val messageService: MessageService,
    private val sectorScopeService: SectorScopeService,
    private val issueService: IssueService,
) {
    private companion object {
        const val OUTSIDE_AREA = "Issue is outside your area"
        const val OUTSIDE_SECTOR = "This issue is outside your sector"
        const val ASSIGNEE_NOT_ELIGIBLE = "assignTo must be an active ground admin in the issue's sector"
    }

    /** Pending verification counts in the sector, unassigned and per assignee, in one query. */
    fun pendingCountsForSector(sectorId: SectorId): SectorPendingCounts = verificationRepository.countPendingInSector(sectorId)

    /** Verifications the member answered (completed with them as verifier). */
    fun countCompletedBy(memberId: MemberId): Long = verificationRepository.countCompletedByMember(memberId)

    /** Expires the pending verifications assigned to a member who no longer holds the Ground Admin role. */
    @Transactional
    fun expireAssignedTo(memberId: MemberId) {
        expireAll(verificationRepository.findByAssignedToAndStatus(memberId, VerificationStatus.PENDING))
    }

    /**
     * Request verification from Ground Admins (manual admin trigger).
     */
    @Transactional
    fun requestVerification(
        issueId: IssueId,
        request: RequestVerificationRequest,
        actor: AdminActor,
    ): VerificationResult {
        val errors = request.validate()
        if (errors.isNotEmpty()) {
            return VerificationResult.ValidationError(errors)
        }

        val issue =
            issueRepository.findById(issueId)
                ?: return VerificationResult.NotFound("Issue not found")

        if (!sectorScopeService.mayActIn(actor, issue.sectorId)) {
            return VerificationResult.Forbidden(OUTSIDE_AREA)
        }

        val validationError = validateStateForVerification(issue, request.toVerificationType())
        if (validationError != null) {
            return validationError
        }

        val assignTo = request.assignTo?.let { activeGroundAdminOf(issue.sectorId, it) }
        if (request.assignTo != null && assignTo == null) {
            return VerificationResult.ValidationError(listOf(ASSIGNEE_NOT_ELIGIBLE))
        }

        if (verificationRepository.existsByIssueIdAndVerificationTypeAndStatus(
                issueId,
                request.toVerificationType(),
                VerificationStatus.PENDING,
            )
        ) {
            return VerificationResult.Conflict("Pending verification already exists")
        }

        val verification =
            when (request.toVerificationType()) {
                VerificationType.EXISTENCE -> IssueVerification.createExistenceVerification(issueId, assignTo)
                VerificationType.FIX -> IssueVerification.createFixVerification(issueId, assignTo)
            }
        val saved = verificationRepository.save(verification)

        sendVerificationMessages(issue, saved, assignTo, adminMessage = request.message)

        return VerificationResult.Success(IssueVerificationResponse.from(saved))
    }

    /**
     * Automatically trigger verification based on sector settings.
     * Called when issue state changes.
     */
    @Transactional
    fun triggerAutoVerification(
        issue: Issue,
        verificationType: VerificationType,
    ) {
        val settingsResult = sectorSettingsService.getSettings(issue.sectorId)
        if (settingsResult !is SectorSettingsResult.Success) return

        val settings = settingsResult.settings
        val mode =
            if (verificationType == VerificationType.EXISTENCE) {
                settings.newIssueVerificationMode
            } else {
                settings.fixVerificationMode
            }

        val verification =
            when (verificationType) {
                VerificationType.EXISTENCE -> IssueVerification.createExistenceVerification(issue.id)
                VerificationType.FIX -> IssueVerification.createFixVerification(issue.id)
            }
        val saved = verificationRepository.save(verification)

        when (mode) {
            VerificationMode.ALL_NOTIFIED -> {
                notifyAllGroundAdmins(issue, saved)
            }

            VerificationMode.FIRST_COME -> {
                notifyAllGroundAdmins(issue, saved)
            }

            VerificationMode.NEAREST_AUTO -> {
                notifyAllGroundAdmins(issue, saved)
            }

            VerificationMode.ADMIN_ASSIGNS -> {
                // Don't send messages, admin will assign manually
            }
        }
    }

    /**
     * Submit verification result (Ground Admin).
     */
    @Transactional
    fun submitVerification(
        issueId: IssueId,
        request: SubmitVerificationRequest,
        verifiedBy: MemberId,
    ): VerificationResult {
        val errors = request.validate()
        if (errors.isNotEmpty()) {
            return VerificationResult.ValidationError(errors)
        }

        // Both rows are locked, the issue before the verification, so that a second call sees this one
        val lockedIssue = issueRepository.findByIdForUpdate(issueId)
        val verificationId = IssueVerificationId.fromString(request.verificationId)
        val verification =
            verificationRepository.findByIdForUpdate(verificationId)
                ?: return VerificationResult.NotFound("Verification not found")

        if (verification.issueId != issueId) {
            return VerificationResult.NotFound("Verification not found")
        }

        if (!verification.isPending) {
            return VerificationResult.Conflict("Verification already completed")
        }

        val member = memberRepository.findById(verifiedBy)

        if (member == null || !member.isGroundAdmin || member.groundAdminStatus != GroundAdminStatus.ACTIVE) {
            return VerificationResult.Forbidden("Not an active Ground Admin")
        }

        val issue = lockedIssue ?: return VerificationResult.NotFound("Issue not found")

        if (member.sectorId != issue.sectorId) {
            return VerificationResult.Forbidden(OUTSIDE_SECTOR)
        }

        if (verification.assignedTo != null && verification.assignedTo != verifiedBy) {
            return VerificationResult.Forbidden("This verification is assigned to another Ground Admin")
        }

        val completed =
            verification.complete(
                verifiedBy = verifiedBy,
                outcome = request.toOutcome(),
                reason = request.toReason(),
                note = request.note,
                photoId = request.photoId?.let { java.util.UUID.fromString(it) },
            )
        verificationRepository.save(completed)

        updateIssueState(completed, verifiedBy)
        messageService.closeVerificationMessages(completed)

        return VerificationResult.Success(IssueVerificationResponse.from(completed, member.fullName))
    }

    /**
     * Get verification history for an issue.
     */
    fun getVerificationHistory(issueId: IssueId): VerificationHistoryResponse {
        val verifications = verificationRepository.findByIssueId(issueId)
        val items =
            verifications.map { v ->
                val verifierName =
                    v.verifiedBy?.let {
                        memberRepository.findById(it)?.fullName
                    }
                IssueVerificationResponse.from(v, verifierName)
            }
        return VerificationHistoryResponse(items = items)
    }

    /**
     * True when the member is an active Ground Admin with a pending verification on the issue
     * (assigned to them, or unassigned in their sector).
     */
    fun mayVerify(
        issueId: IssueId,
        memberId: MemberId,
    ): Boolean {
        val member = memberRepository.findById(memberId) ?: return false
        if (!member.isGroundAdmin || member.groundAdminStatus != GroundAdminStatus.ACTIVE) return false
        return verificationRepository
            .findPendingForGroundAdmin(member.sectorId, memberId)
            .any { it.issueId == issueId }
    }

    /**
     * Get pending verifications for a Ground Admin.
     */
    fun getPendingVerifications(memberId: MemberId): VerificationResult {
        val member =
            memberRepository.findById(memberId)
                ?: return VerificationResult.NotFound("Member not found")

        if (!member.isCurrentGroundAdmin) {
            return VerificationResult.Success(PendingVerificationsResponse(items = emptyList()))
        }

        val verifications =
            verificationRepository.findPendingForGroundAdmin(
                member.sectorId,
                memberId,
            )

        val items =
            verifications.mapNotNull { v ->
                val issue = issueRepository.findById(v.issueId) ?: return@mapNotNull null
                PendingVerificationResponse(
                    verificationId = v.id.toString(),
                    issueId = v.issueId.toString(),
                    issueType = issue.type.toApiString(),
                    issueDescription = issue.description,
                    verificationType = v.verificationType.toDbValue(),
                    latitude = issue.location.latitude,
                    longitude = issue.location.longitude,
                    requestedAt = v.requestedAt,
                    distance = null,
                )
            }

        return VerificationResult.Success(PendingVerificationsResponse(items = items))
    }

    // ==================== Admin Override ====================

    /**
     * An admin moves an issue without waiting for a Ground Admin. The issue service checks the area and the legal
     * transition and writes the history; pending verifications expire only when it accepts the move.
     */
    @Transactional
    fun adminOverrideState(
        issueId: IssueId,
        newState: IssueState,
        actor: AdminActor,
    ): VerificationResult =
        when (val result = issueService.updateState(issueId, newState, actor)) {
            is IssueResult.Success -> {
                expirePendingVerifications(issueId)
                VerificationResult.Success(Unit)
            }

            is IssueResult.NotFound -> {
                VerificationResult.NotFound("Issue not found")
            }

            is IssueResult.InvalidTransition -> {
                VerificationResult.InvalidTransition(result.from, result.to)
            }

            is IssueResult.Unauthorized -> {
                VerificationResult.Forbidden(result.reason)
            }

            is IssueResult.ValidationError -> {
                VerificationResult.ValidationError(result.errors)
            }

            // Exhaustive handling - these should never occur for updateState()
            is IssueResult.AlreadyReported,
            is IssueResult.IdTaken,
            -> {
                throw IllegalStateException("Unexpected result type: ${result::class.simpleName}")
            }
        }

    private fun expirePendingVerifications(issueId: IssueId) {
        expireAll(verificationRepository.findByIssueIdAndStatus(issueId, VerificationStatus.PENDING))
    }

    private fun expireAll(verifications: List<IssueVerification>) {
        val expired = verifications.map { it.expire() }
        verificationRepository.saveAll(expired)
        expired.forEach { messageService.closeVerificationMessages(it) }
    }

    // ==================== Private Helpers ====================

    private fun validateStateForVerification(
        issue: Issue,
        type: VerificationType,
    ): VerificationResult? =
        when (type) {
            VerificationType.EXISTENCE -> {
                if (issue.state != IssueState.Reported) {
                    VerificationResult.ValidationError(listOf("Issue must be in REPORTED state for existence verification"))
                } else {
                    null
                }
            }

            VerificationType.FIX -> {
                if (issue.state != IssueState.Fixed) {
                    VerificationResult.ValidationError(listOf("Issue must be in FIXED state for fix verification"))
                } else {
                    null
                }
            }
        }

    /** The member behind [assignTo] when they can answer for the sector; null for any other value. */
    private fun activeGroundAdminOf(
        sectorId: SectorId,
        assignTo: String,
    ): MemberId? {
        val id = runCatching { MemberId.fromString(assignTo) }.getOrNull() ?: return null
        val member = memberRepository.findById(id) ?: return null
        val eligible =
            member.sectorId == sectorId &&
                member.isGroundAdmin &&
                member.groundAdminStatus == GroundAdminStatus.ACTIVE
        return id.takeIf { eligible }
    }

    private fun sendVerificationMessages(
        issue: Issue,
        verification: IssueVerification,
        assignTo: MemberId?,
        adminMessage: String?,
    ) {
        if (assignTo != null) {
            val message = createVerificationMessage(issue, verification, assignTo.value, adminMessage)
            messageService.createMessage(message)
        } else {
            notifyAllGroundAdmins(issue, verification, adminMessage)
        }
    }

    private fun notifyAllGroundAdmins(
        issue: Issue,
        verification: IssueVerification,
        adminMessage: String? = null,
    ) {
        val groundAdmins =
            memberRepository.findBySectorIdAndIsGroundAdminAndGroundAdminStatus(
                issue.sectorId,
                true,
                GroundAdminStatus.ACTIVE,
            )

        groundAdmins.forEach { ga ->
            val message = createVerificationMessage(issue, verification, ga.id.value, adminMessage)
            messageService.createMessage(message)
        }
    }

    private fun createVerificationMessage(
        issue: Issue,
        verification: IssueVerification,
        recipientId: java.util.UUID,
        adminMessage: String?,
    ) = if (verification.isExistenceVerification) {
        MessageFactory.verifyNewIssue(
            recipientId = recipientId,
            issueId = issue.id.value,
            issueType = issue.type,
            issueDescription = issue.description,
            verificationId = verification.id.value,
            adminMessage = adminMessage,
        )
    } else {
        MessageFactory.verifyFix(
            recipientId = recipientId,
            issueId = issue.id.value,
            issueType = issue.type,
            verificationId = verification.id.value,
            adminMessage = adminMessage,
        )
    }

    private fun updateIssueState(
        verification: IssueVerification,
        verifiedBy: MemberId,
    ) {
        val newState =
            when {
                verification.isExistenceVerification && verification.outcome == VerificationOutcome.CONFIRMED -> {
                    IssueState.Confirmed
                }

                verification.isExistenceVerification && verification.outcome == VerificationOutcome.NOT_FOUND -> {
                    IssueState.Rejected
                }

                verification.isFixVerification && verification.outcome == VerificationOutcome.NOT_FIXED -> {
                    IssueState.Reopened
                }

                // A confirmed fix stays fixed, and cannot_verify changes nothing.
                else -> {
                    return
                }
            }
        // The answer stays stored when the issue has moved on and the move is no longer legal.
        issueService.applyVerificationOutcome(verification.issueId, newState, verifiedBy)
    }
}
