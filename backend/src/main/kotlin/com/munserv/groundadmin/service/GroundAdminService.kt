package com.munserv.groundadmin.service

import com.munserv.admin.repository.AdminRepository
import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.repository.MemberRepository
import com.munserv.groundadmin.api.GroundAdminInfoResponse
import com.munserv.groundadmin.api.GroundAdminListResponse
import com.munserv.groundadmin.api.GroundAdminResponse
import com.munserv.groundadmin.domain.GroundAdminApplication
import com.munserv.groundadmin.domain.GroundAdminApplicationId
import com.munserv.groundadmin.repository.GroundAdminApplicationRepository
import com.munserv.messages.domain.MessageEntity
import com.munserv.messages.service.MessageService
import com.munserv.sectors.repository.SectorRepository
import com.munserv.shared.enums.GroundAdminStatus
import com.munserv.shared.enums.MessageType
import com.munserv.shared.security.AdminActor
import com.munserv.shared.security.SectorScopeService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import com.munserv.verification.domain.SectorPendingCounts
import com.munserv.verification.service.VerificationService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * Service for Ground Admin lifecycle management.
 *
 * Handles:
 * - Member applications to become Ground Admin
 * - Admin invitations to members
 * - Application approval/decline
 * - Invitation acceptance/rejection
 * - Ground Admin status management
 * - Step-down requests
 */
@Service
class GroundAdminService(
    private val applicationRepository: GroundAdminApplicationRepository,
    private val memberRepository: MemberRepository,
    private val adminRepository: AdminRepository,
    private val sectorRepository: SectorRepository,
    private val messageService: MessageService,
    private val verificationService: VerificationService,
    private val sectorScopeService: SectorScopeService,
) {
    companion object {
        private const val ERROR_MEMBER_OUTSIDE_AREA = "Member is outside your area"
        private const val ERROR_SECTOR_OUTSIDE_AREA = "Sector is outside your area"
        private const val ERROR_APPLICATION_NOT_FOUND = "Application not found"
        private const val ERROR_MEMBER_NOT_FOUND = "Member not found"
        private const val ERROR_NOT_GROUND_ADMIN = "Member is not a Ground Admin"
        private const val ERROR_MEMBER_NOT_ACTIVE = "Member is not active"
        private const val SUPPORT_SENDER_NAME = "MunServ support"
        private const val SENDER_TYPE_ADMIN = "admin"
        private const val SENDER_TYPE_SYSTEM = "system"
    }

    // ==================== Member Actions ====================

    /**
     * Member applies to become a Ground Admin.
     */
    @Transactional
    fun apply(memberId: MemberId): GroundAdminResult {
        // Locked before anything else is read, so that a suspension under way is seen
        val member =
            memberRepository.findByIdForUpdate(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        if (member.status != MemberStatus.Active) {
            return GroundAdminResult.Conflict(ERROR_MEMBER_NOT_ACTIVE)
        }

        if (member.isCurrentGroundAdmin) {
            return GroundAdminResult.Conflict("Already a Ground Admin")
        }

        val existing = applicationRepository.findPendingForMemberInSector(memberId, member.sectorId)
        if (existing != null) {
            return GroundAdminResult.Conflict("Already have a pending application")
        }

        val application = GroundAdminApplication.createApplication(memberId, member.sectorId)
        val saved = applicationRepository.save(application)

        // Notify sector admins
        notifySectorAdminsOfApplication(member.sectorId, memberId, member.fullName, saved.id)

        return GroundAdminResult.Success(mapOf("applicationId" to saved.id.toString(), "status" to "pending"))
    }

    /**
     * Member accepts a Ground Admin invitation.
     */
    @Transactional
    fun acceptInvitation(
        memberId: MemberId,
        applicationId: GroundAdminApplicationId,
    ): GroundAdminResult {
        // Locked before the application is read, so that a suspension under way is seen
        val member =
            memberRepository.findByIdForUpdate(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        val application =
            applicationRepository.findById(applicationId)
                ?: return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)

        if (application.memberId != memberId) {
            return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)
        }

        if (!application.isInvitation) {
            return GroundAdminResult.ValidationError(listOf("Not an invitation"))
        }

        if (!application.isPending) {
            return GroundAdminResult.Conflict("Invitation already processed")
        }

        // Accept invitation
        val accepted = application.accept()
        applicationRepository.save(accepted)

        // Promote member
        val promoted = member.promoteToGroundAdmin()
        memberRepository.save(promoted)

        // Notify the inviter
        application.invitedBy?.let { inviterId ->
            val message =
                MessageEntity(
                    type = MessageType.GROUND_ADMIN_INVITATION_ACCEPTED,
                    title = "Ground Admin Invitation Accepted",
                    body = "${member.fullName} has accepted your invitation to become a Ground Admin.",
                    recipientId = inviterId.value,
                    recipientType = "admin",
                    senderId = memberId.value,
                    senderType = "member",
                    relatedEntityId = memberId.value,
                    relatedEntityType = "member",
                    actionType = "view",
                )
            messageService.createMessage(message)
        }

        return GroundAdminResult.Success(mapOf("applicationId" to application.id.toString(), "status" to "accepted"))
    }

    /**
     * Member declines a Ground Admin invitation.
     */
    @Transactional
    fun declineInvitation(
        memberId: MemberId,
        applicationId: GroundAdminApplicationId,
        reason: String?,
    ): GroundAdminResult {
        val application =
            applicationRepository.findById(applicationId)
                ?: return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)

        if (application.memberId != memberId) {
            return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)
        }

        if (!application.isInvitation || !application.isPending) {
            return GroundAdminResult.Conflict("Cannot decline this invitation")
        }

        val rejected = application.reject(reason)
        applicationRepository.save(rejected)

        // Notify the inviter
        application.invitedBy?.let { inviterId ->
            val member = memberRepository.findById(memberId)!!
            val message =
                MessageEntity(
                    type = MessageType.GROUND_ADMIN_INVITATION_DECLINED,
                    title = "Ground Admin Invitation Declined",
                    body = "${member.fullName} has declined your Ground Admin invitation${reason?.let { ": $it" } ?: "."}",
                    recipientId = inviterId.value,
                    recipientType = "admin",
                    senderId = memberId.value,
                    senderType = "member",
                    actionType = "acknowledge",
                )
            messageService.createMessage(message)
        }

        return GroundAdminResult.Success(mapOf("applicationId" to application.id.toString(), "status" to "declined"))
    }

    /**
     * Ground Admin requests to step down.
     */
    @Transactional
    fun requestStepDown(
        memberId: MemberId,
        reason: String?,
    ): GroundAdminResult {
        val member =
            memberRepository.findById(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        if (!member.isCurrentGroundAdmin) {
            return GroundAdminResult.Conflict("Not a Ground Admin")
        }

        // Notify sector admins
        val admins = adminRepository.findBySectorId(member.sectorId)
        admins.forEach { admin ->
            val message =
                MessageEntity(
                    type = MessageType.GROUND_ADMIN_STEPDOWN_REQUEST,
                    title = "Ground Admin Step Down Request",
                    body = "${member.fullName} has requested to step down as Ground Admin${reason?.let { ": $it" } ?: "."}",
                    recipientId = admin.id.value,
                    recipientType = "admin",
                    senderId = memberId.value,
                    senderType = "member",
                    relatedEntityId = memberId.value,
                    relatedEntityType = "member",
                    actionType = "approve_reject",
                )
            messageService.createMessage(message)
        }

        return GroundAdminResult.Success(mapOf("status" to "pending_approval"))
    }

    /**
     * Ends the role after a sector admin approved a step-down request made at [requestedAt].
     */
    @Transactional
    fun approveStepDown(
        actor: AdminActor,
        memberId: MemberId,
        requestedAt: Instant,
    ): GroundAdminResult {
        val member =
            memberRepository.findById(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        if (!sectorScopeService.mayActIn(actor, member.sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_MEMBER_OUTSIDE_AREA)
        }

        if (!member.isCurrentGroundAdmin) {
            return GroundAdminResult.Conflict(ERROR_NOT_GROUND_ADMIN)
        }

        if (member.groundAdminSince?.isAfter(requestedAt) == true) {
            return GroundAdminResult.Conflict("Step-down request is from an earlier term")
        }

        endRole(member)

        return GroundAdminResult.Success(mapOf("status" to GroundAdminStatus.INACTIVE.toApiString()))
    }

    /**
     * Get current member's Ground Admin info.
     */
    fun getMyGroundAdminInfo(memberId: MemberId): GroundAdminResult {
        val member =
            memberRepository.findById(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        if (!member.isCurrentGroundAdmin) {
            return GroundAdminResult.Success(null)
        }

        val info =
            GroundAdminInfoResponse(
                status = member.groundAdminStatus!!,
                since = member.groundAdminSince!!,
                responseRate = member.groundAdminResponseRate?.toDouble() ?: 100.0,
                pendingVerifications = verificationService.pendingCountsForSector(member.sectorId).forGroundAdmin(member.id).toInt(),
                totalVerifications = verificationService.countCompletedBy(member.id).toInt(),
            )

        return GroundAdminResult.Success(info)
    }

    // ==================== Admin Actions ====================

    /**
     * Admin invites a member to become Ground Admin.
     */
    @Transactional
    fun invite(
        actor: AdminActor,
        memberId: MemberId,
        message: String?,
    ): GroundAdminResult {
        // Locked before anything else is read, so that a suspension under way is seen
        val member =
            memberRepository.findByIdForUpdate(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        if (!sectorScopeService.mayActIn(actor, member.sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_MEMBER_OUTSIDE_AREA)
        }

        if (member.status != MemberStatus.Active) {
            return GroundAdminResult.Conflict(ERROR_MEMBER_NOT_ACTIVE)
        }

        if (member.isCurrentGroundAdmin) {
            return GroundAdminResult.Conflict("Member is already a Ground Admin")
        }

        val existing = applicationRepository.findPendingForMemberInSector(memberId, member.sectorId)
        if (existing != null) {
            return GroundAdminResult.Conflict("Member already has a pending application or invitation")
        }

        val adminId = adminIdOf(actor)
        val invitation = GroundAdminApplication.createInvitation(memberId, member.sectorId, adminId)
        val saved = applicationRepository.save(invitation)

        // The name comes from the admins table (not members); a support grant has no admin row
        val inviterName = adminId?.let { adminRepository.findById(AdminId(it.value))?.fullName } ?: SUPPORT_SENDER_NAME

        // Get sector name
        val sector = sectorRepository.findById(member.sectorId)!!

        // Send invitation message
        val invitationMessage =
            MessageEntity(
                type = MessageType.GROUND_ADMIN_INVITATION,
                title = "Ground Admin Invitation",
                body = "$inviterName has invited you to become a Ground Admin for ${sector.name}${message?.let { ": $it" } ?: "."}",
                recipientId = memberId.value,
                recipientType = "member",
                senderId = adminId?.value,
                senderType = senderTypeOf(adminId),
                relatedEntityId = saved.id.value,
                relatedEntityType = "ground_admin_application",
                actionType = "accept_decline",
            )
        messageService.createMessage(invitationMessage)

        return GroundAdminResult.Success(mapOf("applicationId" to saved.id.toString(), "status" to "pending"))
    }

    /**
     * Admin revokes/cancels a pending Ground Admin invitation.
     */
    @Transactional
    fun revokeInvitation(
        actor: AdminActor,
        memberId: MemberId,
        applicationId: GroundAdminApplicationId,
    ): GroundAdminResult {
        val application =
            applicationRepository.findById(applicationId)
                ?: return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)

        if (application.memberId != memberId) {
            return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)
        }

        if (!sectorScopeService.mayActIn(actor, application.sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_MEMBER_OUTSIDE_AREA)
        }

        if (!application.isInvitation) {
            return GroundAdminResult.ValidationError(listOf("Not an invitation"))
        }

        if (!application.isPending) {
            return GroundAdminResult.Conflict("Invitation already processed")
        }

        // Revoke the invitation
        val revoked = application.revokeByAdmin(adminIdOf(actor))
        applicationRepository.save(revoked)

        return GroundAdminResult.Success(mapOf("applicationId" to application.id.toString(), "status" to "revoked"))
    }

    /**
     * Admin approves a Ground Admin application.
     */
    @Transactional
    fun approveApplication(
        actor: AdminActor,
        memberId: MemberId,
        applicationId: GroundAdminApplicationId,
    ): GroundAdminResult {
        // Locked before the application is read, so that a suspension under way is seen
        val member =
            memberRepository.findByIdForUpdate(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        val application =
            applicationRepository.findById(applicationId)
                ?: return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)

        if (application.memberId != memberId) {
            return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)
        }

        if (!sectorScopeService.mayActIn(actor, application.sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_MEMBER_OUTSIDE_AREA)
        }

        if (!application.isApplication || !application.isPending) {
            return GroundAdminResult.Conflict("Cannot approve this application")
        }

        // Approve
        val adminId = adminIdOf(actor)
        val approved = application.approve(adminId)
        applicationRepository.save(approved)

        // Promote member
        val promoted = member.promoteToGroundAdmin()
        memberRepository.save(promoted)

        // Notify member
        val message =
            MessageEntity(
                type = MessageType.GROUND_ADMIN_APPROVED,
                title = "Ground Admin Application Approved",
                body = "Congratulations! Your application to become a Ground Admin has been approved.",
                recipientId = memberId.value,
                recipientType = "member",
                senderId = adminId?.value,
                senderType = senderTypeOf(adminId),
                actionType = "acknowledge",
            )
        messageService.createMessage(message)

        return GroundAdminResult.Success(mapOf("applicationId" to application.id.toString(), "status" to "approved"))
    }

    /**
     * Admin declines a Ground Admin application.
     */
    @Transactional
    fun declineApplication(
        actor: AdminActor,
        memberId: MemberId,
        applicationId: GroundAdminApplicationId,
        reason: String,
    ): GroundAdminResult {
        val application =
            applicationRepository.findById(applicationId)
                ?: return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)

        if (application.memberId != memberId) {
            return GroundAdminResult.NotFound(ERROR_APPLICATION_NOT_FOUND)
        }

        if (!sectorScopeService.mayActIn(actor, application.sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_MEMBER_OUTSIDE_AREA)
        }

        if (!application.isApplication || !application.isPending) {
            return GroundAdminResult.Conflict("Cannot decline this application")
        }

        val adminId = adminIdOf(actor)
        val declined = application.decline(adminId, reason)
        applicationRepository.save(declined)

        // Notify member
        val message =
            MessageEntity(
                type = MessageType.GROUND_ADMIN_DECLINED,
                title = "Ground Admin Application Declined",
                body = "Your application to become a Ground Admin has been declined: $reason",
                recipientId = memberId.value,
                recipientType = "member",
                senderId = adminId?.value,
                senderType = senderTypeOf(adminId),
                actionType = "acknowledge",
            )
        messageService.createMessage(message)

        return GroundAdminResult.Success(mapOf("applicationId" to application.id.toString(), "status" to "declined"))
    }

    /**
     * Admin revokes Ground Admin status.
     */
    @Transactional
    fun revoke(
        actor: AdminActor,
        memberId: MemberId,
        reason: String,
    ): GroundAdminResult {
        val member =
            memberRepository.findById(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        if (!sectorScopeService.mayActIn(actor, member.sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_MEMBER_OUTSIDE_AREA)
        }

        if (!member.isCurrentGroundAdmin) {
            return GroundAdminResult.Conflict(ERROR_NOT_GROUND_ADMIN)
        }

        endRole(member)
        val adminId = adminIdOf(actor)

        // Notify member
        val message =
            MessageEntity(
                type = MessageType.GROUND_ADMIN_REVOCATION,
                title = "Ground Admin Status Revoked",
                body = "Your Ground Admin status has been revoked: $reason",
                recipientId = memberId.value,
                recipientType = "member",
                senderId = adminId?.value,
                senderType = senderTypeOf(adminId),
                actionType = "acknowledge",
            )
        messageService.createMessage(message)

        return GroundAdminResult.Success(mapOf("status" to "revoked"))
    }

    /**
     * Admin updates Ground Admin status.
     */
    @Transactional
    fun updateStatus(
        actor: AdminActor,
        memberId: MemberId,
        status: GroundAdminStatus,
    ): GroundAdminResult {
        if (status == GroundAdminStatus.INACTIVE) {
            return GroundAdminResult.ValidationError(listOf("Use revoke to end the Ground Admin role"))
        }

        // Locked, so that a suspension or a revocation under way is seen
        val member =
            memberRepository.findByIdForUpdate(memberId)
                ?: return GroundAdminResult.NotFound(ERROR_MEMBER_NOT_FOUND)

        if (!sectorScopeService.mayActIn(actor, member.sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_MEMBER_OUTSIDE_AREA)
        }

        if (!member.isCurrentGroundAdmin) {
            return GroundAdminResult.Conflict(ERROR_NOT_GROUND_ADMIN)
        }

        val updated = if (status == GroundAdminStatus.ACTIVE) member.reactivateGroundAdmin() else member.setGroundAdminOnHold()
        memberRepository.save(updated)

        return GroundAdminResult.Success(mapOf("status" to status.toApiString()))
    }

    /**
     * List Ground Admins in sector.
     */
    fun listGroundAdmins(
        actor: AdminActor,
        sectorId: SectorId,
        status: GroundAdminStatus? = null,
    ): GroundAdminResult {
        if (!sectorScopeService.mayActIn(actor, sectorId)) {
            return GroundAdminResult.Forbidden(ERROR_SECTOR_OUTSIDE_AREA)
        }

        val members =
            if (status != null) {
                memberRepository.findBySectorIdAndIsGroundAdminAndGroundAdminStatus(sectorId, true, status)
            } else {
                memberRepository.findBySectorIdAndIsGroundAdmin(sectorId, true)
            }

        val pendingCounts =
            if (members.isEmpty()) SectorPendingCounts.NONE else verificationService.pendingCountsForSector(sectorId)
        val items =
            members.map { member ->
                GroundAdminResponse(
                    id = member.id.toString(),
                    memberId = member.id.toString(),
                    name = member.fullName,
                    status = member.groundAdminStatus!!,
                    since = member.groundAdminSince!!,
                    responseRate = member.groundAdminResponseRate?.toDouble() ?: 100.0,
                    pendingVerifications =
                        if (member.isCurrentGroundAdmin) pendingCounts.forGroundAdmin(member.id).toInt() else 0,
                )
            }

        return GroundAdminResult.Success(
            GroundAdminListResponse(
                items = items,
                total = items.size,
            ),
        )
    }

    // ==================== Helpers ====================

    private fun endRole(member: Member) {
        memberRepository.save(member.demoteFromGroundAdmin())
        verificationService.expireAssignedTo(member.id)
    }

    /** The id for invited_by, processed_by and the sender; a support grant is no admin. */
    private fun adminIdOf(actor: AdminActor): MemberId? =
        when (actor) {
            is AdminActor.Administrator -> MemberId(actor.id.value)
            is AdminActor.SupportGrant -> null
        }

    private fun senderTypeOf(adminId: MemberId?): String = if (adminId == null) SENDER_TYPE_SYSTEM else SENDER_TYPE_ADMIN

    private fun notifySectorAdminsOfApplication(
        sectorId: SectorId,
        applicantId: MemberId,
        applicantName: String,
        applicationId: GroundAdminApplicationId,
    ) {
        val admins = adminRepository.findBySectorId(sectorId)
        admins.forEach { admin ->
            val message =
                MessageEntity(
                    type = MessageType.GROUND_ADMIN_APPLICATION,
                    title = "New Ground Admin Application",
                    body = "$applicantName has applied to become a Ground Admin.",
                    recipientId = admin.id.value,
                    recipientType = "admin",
                    senderId = applicantId.value,
                    senderType = "member",
                    relatedEntityId = applicationId.value,
                    relatedEntityType = "ground_admin_application",
                    actionType = "approve_reject",
                )
            messageService.createMessage(message)
        }
    }
}
