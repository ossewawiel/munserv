package com.munserv.messages.service

import com.munserv.groundadmin.domain.GroundAdminApplicationId
import com.munserv.groundadmin.service.GroundAdminResult
import com.munserv.groundadmin.service.GroundAdminService
import com.munserv.messages.api.MessageActionRequest
import com.munserv.messages.api.MessageListResponse
import com.munserv.messages.api.MessageResponse
import com.munserv.messages.domain.MessageEntity
import com.munserv.messages.domain.MessageRepository
import com.munserv.shared.enums.MessageStatus
import com.munserv.shared.enums.MessageType
import com.munserv.shared.security.AdminActor
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.verification.domain.IssueVerification
import org.springframework.context.annotation.Lazy
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Service for managing messages.
 *
 * Handles message retrieval, status updates, and action processing.
 * Uses sealed Result pattern for error handling.
 */
@Service
class MessageService(
    private val messageRepository: MessageRepository,
    @Lazy private val groundAdminService: GroundAdminService,
) {
    companion object {
        private const val MESSAGE_NOT_FOUND = "Message not found"
        private const val RECIPIENT_TYPE_ADMIN = "admin"
        private val ADMIN_ONLY_TYPES =
            setOf(MessageType.GROUND_ADMIN_APPLICATION, MessageType.GROUND_ADMIN_STEPDOWN_REQUEST)
    }

    /**
     * Retrieves paginated messages for a recipient with optional filtering.
     */
    fun getMessages(
        recipientId: UUID,
        recipientType: String,
        status: MessageStatus? = null,
        type: MessageType? = null,
        page: Int = 1,
        size: Int = 20,
    ): MessageListResponse {
        // Native queries have ORDER BY in SQL, so don't add sort to pageable
        val nativePageable = PageRequest.of(page - 1, size)
        // JPA-derived queries need sort in pageable
        val jpaPageable =
            PageRequest.of(
                page - 1,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt"),
            )

        val messagePage =
            when {
                status != null && type != null -> {
                    messageRepository.findByRecipientIdAndRecipientTypeAndStatusAndType(
                        recipientId,
                        recipientType,
                        status.toApiString(),
                        type.toApiString(),
                        nativePageable,
                    )
                }

                status != null -> {
                    messageRepository.findByRecipientIdAndRecipientTypeAndStatus(
                        recipientId,
                        recipientType,
                        status.toApiString(),
                        nativePageable,
                    )
                }

                type != null -> {
                    messageRepository.findByRecipientIdAndRecipientTypeAndType(
                        recipientId,
                        recipientType,
                        type.toApiString(),
                        nativePageable,
                    )
                }

                else -> {
                    messageRepository.findByRecipientIdAndRecipientType(
                        recipientId,
                        recipientType,
                        jpaPageable,
                    )
                }
            }

        val unreadCount = messageRepository.countUnread(recipientId, recipientType)

        return MessageListResponse(
            items = messagePage.content.map { MessageResponse.from(it) },
            total = messagePage.totalElements,
            page = page,
            unreadCount = unreadCount,
        )
    }

    /**
     * Retrieves a single message by ID, verifying recipient access.
     */
    fun getMessage(
        id: UUID,
        recipientId: UUID,
        recipientType: String,
    ): MessageResult {
        val message =
            messageRepository.findById(id).orElse(null)
                ?: return MessageResult.NotFound(MESSAGE_NOT_FOUND)

        if (message.recipientId != recipientId || message.recipientType != recipientType) {
            return MessageResult.NotFound(MESSAGE_NOT_FOUND)
        }

        return MessageResult.Success(MessageResponse.from(message))
    }

    /**
     * Marks a message as read.
     */
    @Transactional
    fun markAsRead(
        id: UUID,
        recipientId: UUID,
        recipientType: String,
    ): MessageResult {
        val message =
            messageRepository.findById(id).orElse(null)
                ?: return MessageResult.NotFound(MESSAGE_NOT_FOUND)

        if (message.recipientId != recipientId || message.recipientType != recipientType) {
            return MessageResult.NotFound(MESSAGE_NOT_FOUND)
        }

        message.markAsRead()
        val saved = messageRepository.save(message)
        return MessageResult.Success(MessageResponse.from(saved))
    }

    /**
     * Performs an action on a message.
     *
     * Validates that:
     * - Message exists and recipient has access
     * - Message hasn't already been actioned
     * - Action is valid for the message's action type
     *
     * For Ground Admin invitation, application and step-down messages, delegates to
     * GroundAdminService before marking the message as actioned.
     */
    @Transactional
    fun performAction(
        id: UUID,
        recipientId: UUID,
        recipientType: String,
        request: MessageActionRequest,
    ): MessageResult {
        val message =
            messageRepository.findById(id).orElse(null)
                ?: return MessageResult.NotFound(MESSAGE_NOT_FOUND)

        if (message.recipientId != recipientId || message.recipientType != recipientType) {
            return MessageResult.NotFound(MESSAGE_NOT_FOUND)
        }

        if (message.status == MessageStatus.ACTIONED) {
            return MessageResult.Conflict("Message already actioned")
        }

        if (!isValidAction(message.actionType, request.action)) {
            return MessageResult.ValidationError(listOf("Invalid action: ${request.action}"))
        }

        // Members still hold rows of these types from before they went to admins
        if (message.type in ADMIN_ONLY_TYPES && message.recipientType != RECIPIENT_TYPE_ADMIN) {
            return MessageResult.Forbidden("Only an admin can answer this message")
        }

        // Handle Ground Admin invitation actions
        if (message.type == MessageType.GROUND_ADMIN_INVITATION) {
            val applicationId =
                message.relatedEntityId
                    ?: return MessageResult.ValidationError(listOf("Missing application ID"))

            val gaResult =
                when (request.action) {
                    "accept" -> {
                        groundAdminService.acceptInvitation(
                            MemberId(recipientId),
                            GroundAdminApplicationId(applicationId),
                        )
                    }

                    "decline" -> {
                        groundAdminService.declineInvitation(
                            MemberId(recipientId),
                            GroundAdminApplicationId(applicationId),
                            request.note,
                        )
                    }

                    else -> {
                        return MessageResult.ValidationError(listOf("Invalid action for invitation"))
                    }
                }

            gaResult.toFailure()?.let { return it }
        }

        if (message.type == MessageType.GROUND_ADMIN_APPLICATION) {
            decideApplication(message, request).toFailure()?.let { return it }
        }

        if (message.type == MessageType.GROUND_ADMIN_STEPDOWN_REQUEST && request.action == "approve") {
            val memberId =
                message.relatedEntityId
                    ?: return MessageResult.ValidationError(listOf("Missing member ID"))

            groundAdminService
                .approveStepDown(holderOf(message), MemberId(memberId), message.createdAt)
                .toFailure()
                ?.let { return it }
        }

        message.markAsActioned(request.action)
        val saved = messageRepository.save(message)

        return MessageResult.Success(MessageResponse.from(saved))
    }

    /** The application message relates to the application and is sent by the applicant. */
    private fun decideApplication(
        message: MessageEntity,
        request: MessageActionRequest,
    ): GroundAdminResult {
        val applicationId =
            message.relatedEntityId?.let { GroundAdminApplicationId(it) }
                ?: return GroundAdminResult.ValidationError(listOf("Missing application ID"))
        val applicantId =
            message.senderId?.let { MemberId(it) }
                ?: return GroundAdminResult.ValidationError(listOf("Missing applicant ID"))
        val actor = holderOf(message)

        // isValidAction leaves only approve and reject for this type
        if (request.action == "approve") {
            return groundAdminService.approveApplication(actor, applicantId, applicationId)
        }

        val reason =
            request.note?.takeIf { it.isNotBlank() }
                ?: return GroundAdminResult.ValidationError(listOf("A reason is required to reject an application"))
        return groundAdminService.declineApplication(actor, applicantId, applicationId, reason)
    }

    /** The admin who holds the message, as the actor of what the answer does. */
    private fun holderOf(message: MessageEntity): AdminActor = AdminActor.Administrator(AdminId(message.recipientId))

    private fun GroundAdminResult.toFailure(): MessageResult? =
        when (this) {
            is GroundAdminResult.Success -> null
            is GroundAdminResult.NotFound -> MessageResult.NotFound(message)
            is GroundAdminResult.Conflict -> MessageResult.Conflict(message)
            is GroundAdminResult.ValidationError -> MessageResult.ValidationError(errors)
            is GroundAdminResult.Forbidden -> MessageResult.Forbidden(message)
        }

    /**
     * Closes the open messages about a verification that got its answer or expired. The message of the
     * ground admin who answered is actioned with the outcome; every other one is dismissed.
     */
    @Transactional
    fun closeVerificationMessages(verification: IssueVerification) {
        val open = messageRepository.findOpenByVerification(verification.issueId.value, verification.id.value)
        val closed =
            open.map { message ->
                val outcome = verification.outcome.takeIf { message.recipientId == verification.verifiedBy?.value }
                if (outcome == null) message.dismiss() else message.markAsActioned(outcome.toDbValue())
            }
        messageRepository.saveAll(closed)
    }

    /**
     * Creates and saves a new message.
     */
    @Transactional
    fun createMessage(message: MessageEntity): MessageEntity = messageRepository.save(message)

    /**
     * Creates messages for multiple recipients.
     *
     * @param recipientIds List of recipient IDs
     * @param recipientType Type of recipients (member/admin)
     * @param messageBuilder Function to create a message for each recipient
     */
    @Transactional
    fun createMessagesForRecipients(
        recipientIds: List<UUID>,
        recipientType: String,
        messageBuilder: (UUID) -> MessageEntity,
    ): List<MessageEntity> =
        recipientIds.map { recipientId ->
            val message = messageBuilder(recipientId)
            messageRepository.save(message)
        }

    /**
     * Gets the count of unread messages for a recipient.
     */
    fun getUnreadCount(
        recipientId: UUID,
        recipientType: String,
    ): Long = messageRepository.countUnread(recipientId, recipientType)

    /**
     * Validates that an action is allowed for a given action type.
     */
    private fun isValidAction(
        actionType: String?,
        action: String,
    ): Boolean =
        when (actionType) {
            "accept_decline" -> action in listOf("accept", "decline")
            "approve_reject" -> action in listOf("approve", "reject")
            "acknowledge" -> action in listOf("dismiss", "acknowledge")
            "view" -> action in listOf("dismiss")
            else -> false
        }
}
