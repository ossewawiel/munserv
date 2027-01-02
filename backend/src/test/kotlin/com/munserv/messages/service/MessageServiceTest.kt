package com.munserv.messages.service

import com.munserv.groundadmin.domain.GroundAdminApplicationId
import com.munserv.groundadmin.service.GroundAdminResult
import com.munserv.groundadmin.service.GroundAdminService
import com.munserv.issues.domain.IssueId
import com.munserv.messages.api.MessageActionRequest
import com.munserv.messages.domain.MessageEntity
import com.munserv.messages.domain.MessageRepository
import com.munserv.shared.enums.MessageStatus
import com.munserv.shared.enums.MessageType
import com.munserv.shared.security.AdminActor
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.verification.domain.IssueVerification
import com.munserv.verification.domain.VerificationOutcome
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import java.time.Instant
import java.util.Optional
import java.util.UUID

class MessageServiceTest {
    private lateinit var repository: MessageRepository
    private lateinit var groundAdminService: GroundAdminService
    private lateinit var service: MessageService

    private val recipientId = UUID.randomUUID()
    private val recipientType = "member"

    @BeforeEach
    fun setup() {
        clearAllMocks()
        repository = mockk()
        groundAdminService = mockk()
        service = MessageService(repository, groundAdminService)
    }

    private fun createTestMessage(
        id: UUID = UUID.randomUUID(),
        status: MessageStatus = MessageStatus.UNREAD,
        actionType: String? = "accept_decline",
        type: MessageType = MessageType.GROUND_ADMIN_INVITATION,
        relatedEntityId: UUID? = null,
        holder: String = recipientType,
        senderId: UUID? = UUID.randomUUID(),
    ) = MessageEntity(
        id = id,
        type = type,
        title = "Test Title",
        body = "Test Body",
        recipientId = recipientId,
        recipientType = holder,
        senderId = senderId,
        senderType = "admin",
        status = status,
        actionType = actionType,
        relatedEntityId = relatedEntityId,
        relatedEntityType = if (type == MessageType.GROUND_ADMIN_INVITATION) "ground_admin_application" else null,
        createdAt = Instant.now(),
    )

    @Nested
    inner class GetMessages {
        @Test
        fun `should return paginated messages with unread count`() {
            val message = createTestMessage()

            every {
                repository.findByRecipientIdAndRecipientType(recipientId, recipientType, any<Pageable>())
            } returns PageImpl(listOf(message))
            every { repository.countUnread(recipientId, recipientType) } returns 1

            val result = service.getMessages(recipientId, recipientType)

            result.items.size shouldBe 1
            result.unreadCount shouldBe 1
            result.page shouldBe 1
        }

        @Test
        fun `should filter by status when provided`() {
            val message = createTestMessage(status = MessageStatus.UNREAD)

            every {
                repository.findByRecipientIdAndRecipientTypeAndStatus(
                    recipientId,
                    recipientType,
                    "unread",
                    any<Pageable>(),
                )
            } returns PageImpl(listOf(message))
            every { repository.countUnread(recipientId, recipientType) } returns 1

            val result =
                service.getMessages(
                    recipientId = recipientId,
                    recipientType = recipientType,
                    status = MessageStatus.UNREAD,
                )

            result.items.size shouldBe 1
            verify {
                repository.findByRecipientIdAndRecipientTypeAndStatus(
                    recipientId,
                    recipientType,
                    "unread",
                    any<Pageable>(),
                )
            }
        }

        @Test
        fun `should filter by type when provided`() {
            val message = createTestMessage()

            every {
                repository.findByRecipientIdAndRecipientTypeAndType(
                    recipientId,
                    recipientType,
                    "ground_admin_invitation",
                    any<Pageable>(),
                )
            } returns PageImpl(listOf(message))
            every { repository.countUnread(recipientId, recipientType) } returns 0

            val result =
                service.getMessages(
                    recipientId = recipientId,
                    recipientType = recipientType,
                    type = MessageType.GROUND_ADMIN_INVITATION,
                )

            result.items.size shouldBe 1
        }

        @Test
        fun `should filter by both status and type when provided`() {
            val message = createTestMessage()

            every {
                repository.findByRecipientIdAndRecipientTypeAndStatusAndType(
                    recipientId,
                    recipientType,
                    "unread",
                    "ground_admin_invitation",
                    any<Pageable>(),
                )
            } returns PageImpl(listOf(message))
            every { repository.countUnread(recipientId, recipientType) } returns 1

            val result =
                service.getMessages(
                    recipientId = recipientId,
                    recipientType = recipientType,
                    status = MessageStatus.UNREAD,
                    type = MessageType.GROUND_ADMIN_INVITATION,
                )

            result.items.size shouldBe 1
        }
    }

    @Nested
    inner class GetMessage {
        @Test
        fun `should return Success when message exists and recipient matches`() {
            val message = createTestMessage()

            every { repository.findById(message.id) } returns Optional.of(message)

            val result = service.getMessage(message.id, recipientId, recipientType)

            val success = result.shouldBeInstanceOf<MessageResult.Success>()
            success.message.id shouldBe message.id.toString()
        }

        @Test
        fun `should return NotFound when message does not exist`() {
            val id = UUID.randomUUID()

            every { repository.findById(id) } returns Optional.empty()

            val result = service.getMessage(id, recipientId, recipientType)

            result.shouldBeInstanceOf<MessageResult.NotFound>()
        }

        @Test
        fun `should return NotFound when recipient does not match`() {
            val message = createTestMessage()
            val wrongRecipientId = UUID.randomUUID()

            every { repository.findById(message.id) } returns Optional.of(message)

            val result = service.getMessage(message.id, wrongRecipientId, recipientType)

            result.shouldBeInstanceOf<MessageResult.NotFound>()
        }

        @Test
        fun `should return NotFound when recipient type does not match`() {
            val message = createTestMessage()

            every { repository.findById(message.id) } returns Optional.of(message)

            val result = service.getMessage(message.id, recipientId, "admin")

            result.shouldBeInstanceOf<MessageResult.NotFound>()
        }
    }

    @Nested
    inner class MarkAsRead {
        @Test
        fun `should return Success when message is marked as read`() {
            val message = createTestMessage(status = MessageStatus.UNREAD)

            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }

            val result = service.markAsRead(message.id, recipientId, recipientType)

            val success = result.shouldBeInstanceOf<MessageResult.Success>()
            success.message.status shouldBe MessageStatus.READ
        }

        @Test
        fun `should return NotFound when message does not exist`() {
            val id = UUID.randomUUID()

            every { repository.findById(id) } returns Optional.empty()

            val result = service.markAsRead(id, recipientId, recipientType)

            result.shouldBeInstanceOf<MessageResult.NotFound>()
        }

        @Test
        fun `should return NotFound when recipient does not match`() {
            val message = createTestMessage()
            val wrongRecipientId = UUID.randomUUID()

            every { repository.findById(message.id) } returns Optional.of(message)

            val result = service.markAsRead(message.id, wrongRecipientId, recipientType)

            result.shouldBeInstanceOf<MessageResult.NotFound>()
        }
    }

    @Nested
    inner class PerformAction {
        @Test
        fun `should mark message as actioned with valid action`() {
            // Use a non-GA invitation message to test basic action flow
            val message =
                createTestMessage(
                    type = MessageType.MONTHLY_REPORT,
                    actionType = "accept_decline",
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("accept"),
                )

            val success = result.shouldBeInstanceOf<MessageResult.Success>()
            success.message.status shouldBe MessageStatus.ACTIONED
            success.message.actionResult shouldBe "accept"
        }

        @Test
        fun `should return NotFound when message does not exist`() {
            val id = UUID.randomUUID()

            every { repository.findById(id) } returns Optional.empty()

            val result =
                service.performAction(
                    id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("accept"),
                )

            result.shouldBeInstanceOf<MessageResult.NotFound>()
        }

        @Test
        fun `should return NotFound when recipient does not match`() {
            val message = createTestMessage()
            val wrongRecipientId = UUID.randomUUID()

            every { repository.findById(message.id) } returns Optional.of(message)

            val result =
                service.performAction(
                    message.id,
                    wrongRecipientId,
                    recipientType,
                    MessageActionRequest("accept"),
                )

            result.shouldBeInstanceOf<MessageResult.NotFound>()
        }

        @Test
        fun `should return Conflict when message already actioned`() {
            val message = createTestMessage(status = MessageStatus.ACTIONED)
            message.markAsActioned("accept")

            every { repository.findById(message.id) } returns Optional.of(message)

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("decline"),
                )

            result.shouldBeInstanceOf<MessageResult.Conflict>()
        }

        @Test
        fun `should return ValidationError for invalid action`() {
            val message = createTestMessage(actionType = "accept_decline")

            every { repository.findById(message.id) } returns Optional.of(message)

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("invalid_action"),
                )

            result.shouldBeInstanceOf<MessageResult.ValidationError>()
        }

        @Test
        fun `should accept 'approve' for approve_reject action type`() {
            // Use GA application type (not invitation) which uses approve_reject
            val message = givenApplication()
            every { groundAdminService.approveApplication(any(), any(), any()) } returns GroundAdminResult.Success()

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    "admin",
                    MessageActionRequest("approve"),
                )

            val success = result.shouldBeInstanceOf<MessageResult.Success>()
            success.message.actionResult shouldBe "approve"
        }

        @Test
        fun `should refuse 'confirm' and 'cannot_verify' on a check`() {
            val message =
                createTestMessage(
                    type = MessageType.VERIFY_NEW_ISSUE,
                    actionType = "confirm_verify",
                )
            every { repository.findById(message.id) } returns Optional.of(message)

            listOf("confirm", "cannot_verify").forEach { action ->
                val result = service.performAction(message.id, recipientId, recipientType, MessageActionRequest(action))

                result.shouldBeInstanceOf<MessageResult.ValidationError>()
            }
            message.status shouldBe MessageStatus.UNREAD
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should accept 'dismiss' for acknowledge action type`() {
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_APPROVED,
                    actionType = "acknowledge",
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("dismiss"),
                )

            result.shouldBeInstanceOf<MessageResult.Success>()
        }

        @Test
        fun `should accept 'dismiss' for view action type`() {
            val message =
                createTestMessage(
                    type = MessageType.MONTHLY_REPORT,
                    actionType = "view",
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("dismiss"),
                )

            result.shouldBeInstanceOf<MessageResult.Success>()
        }

        @Test
        fun `should call GroundAdminService acceptInvitation when accepting GA invitation`() {
            val applicationId = UUID.randomUUID()
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_INVITATION,
                    actionType = "accept_decline",
                    relatedEntityId = applicationId,
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }
            every {
                groundAdminService.acceptInvitation(
                    MemberId(recipientId),
                    GroundAdminApplicationId(applicationId),
                )
            } returns GroundAdminResult.Success(mapOf("status" to "accepted"))

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("accept"),
                )

            val success = result.shouldBeInstanceOf<MessageResult.Success>()
            success.message.status shouldBe MessageStatus.ACTIONED
            success.message.actionResult shouldBe "accept"
            verify {
                groundAdminService.acceptInvitation(
                    MemberId(recipientId),
                    GroundAdminApplicationId(applicationId),
                )
            }
        }

        @Test
        fun `should call GroundAdminService declineInvitation when declining GA invitation`() {
            val applicationId = UUID.randomUUID()
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_INVITATION,
                    actionType = "accept_decline",
                    relatedEntityId = applicationId,
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }
            every {
                groundAdminService.declineInvitation(
                    MemberId(recipientId),
                    GroundAdminApplicationId(applicationId),
                    null,
                )
            } returns GroundAdminResult.Success(mapOf("status" to "declined"))

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("decline"),
                )

            val success = result.shouldBeInstanceOf<MessageResult.Success>()
            success.message.status shouldBe MessageStatus.ACTIONED
            success.message.actionResult shouldBe "decline"
            verify {
                groundAdminService.declineInvitation(
                    MemberId(recipientId),
                    GroundAdminApplicationId(applicationId),
                    null,
                )
            }
        }

        @Test
        fun `should return ValidationError when GA invitation has no relatedEntityId`() {
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_INVITATION,
                    actionType = "accept_decline",
                    relatedEntityId = null,
                )

            every { repository.findById(message.id) } returns Optional.of(message)

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("accept"),
                )

            val error = result.shouldBeInstanceOf<MessageResult.ValidationError>()
            error.errors.first() shouldBe "Missing application ID"
        }

        @Test
        fun `should return NotFound when GroundAdminService returns NotFound`() {
            val applicationId = UUID.randomUUID()
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_INVITATION,
                    actionType = "accept_decline",
                    relatedEntityId = applicationId,
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every {
                groundAdminService.acceptInvitation(
                    MemberId(recipientId),
                    GroundAdminApplicationId(applicationId),
                )
            } returns GroundAdminResult.NotFound("Application not found")

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("accept"),
                )

            val notFound = result.shouldBeInstanceOf<MessageResult.NotFound>()
            notFound.reason shouldBe "Application not found"
        }

        @Test
        fun `should return Conflict when GroundAdminService returns Conflict`() {
            val applicationId = UUID.randomUUID()
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_INVITATION,
                    actionType = "accept_decline",
                    relatedEntityId = applicationId,
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every {
                groundAdminService.acceptInvitation(
                    MemberId(recipientId),
                    GroundAdminApplicationId(applicationId),
                )
            } returns GroundAdminResult.Conflict("Invitation already processed")

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("accept"),
                )

            val conflict = result.shouldBeInstanceOf<MessageResult.Conflict>()
            conflict.reason shouldBe "Invitation already processed"
        }

        @Test
        fun `should not call GroundAdminService for non-GA invitation messages`() {
            val message =
                createTestMessage(
                    type = MessageType.VERIFY_NEW_ISSUE,
                    actionType = "acknowledge",
                )

            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }

            val result =
                service.performAction(
                    message.id,
                    recipientId,
                    recipientType,
                    MessageActionRequest("dismiss"),
                )

            result.shouldBeInstanceOf<MessageResult.Success>()
            verify(exactly = 0) { groundAdminService.acceptInvitation(any(), any()) }
            verify(exactly = 0) { groundAdminService.declineInvitation(any(), any(), any()) }
        }

        private fun givenStepDownRequest(
            relatedEntityId: UUID? = UUID.randomUUID(),
            holder: String = "admin",
        ): MessageEntity {
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_STEPDOWN_REQUEST,
                    actionType = "approve_reject",
                    relatedEntityId = relatedEntityId,
                    holder = holder,
                )
            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }
            return message
        }

        @Test
        fun `should end the role and mark the message when a step-down is approved`() {
            val memberId = UUID.randomUUID()
            val message = givenStepDownRequest(memberId)
            every { groundAdminService.approveStepDown(actor, MemberId(memberId), message.createdAt) } returns
                GroundAdminResult.Success()

            val result = service.performAction(message.id, recipientId, "admin", MessageActionRequest("approve"))

            result.shouldBeInstanceOf<MessageResult.Success>()
            verify { groundAdminService.approveStepDown(actor, MemberId(memberId), message.createdAt) }
            verify { repository.save(match { it.status == MessageStatus.ACTIONED }) }
        }

        @Test
        fun `should leave the message unsaved when ending the role conflicts`() {
            val message = givenStepDownRequest()
            every { groundAdminService.approveStepDown(any(), any(), any()) } returns
                GroundAdminResult.Conflict("Member is not a Ground Admin")

            val result = service.performAction(message.id, recipientId, "admin", MessageActionRequest("approve"))

            result shouldBe MessageResult.Conflict("Member is not a Ground Admin")
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should not end the role when a step-down is rejected`() {
            val message = givenStepDownRequest()

            val result = service.performAction(message.id, recipientId, "admin", MessageActionRequest("reject"))

            result.shouldBeInstanceOf<MessageResult.Success>()
            verify(exactly = 0) { groundAdminService.approveStepDown(any(), any(), any()) }
        }

        @Test
        fun `should leave the message unsaved when the holder may not end the role`() {
            val message = givenStepDownRequest()
            every { groundAdminService.approveStepDown(any(), any(), any()) } returns
                GroundAdminResult.Forbidden("Member is outside your area")

            val result = service.performAction(message.id, recipientId, "admin", MessageActionRequest("approve"))

            result shouldBe MessageResult.Forbidden("Member is outside your area")
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should refuse an approval when the step-down request names no member`() {
            val message = givenStepDownRequest(relatedEntityId = null)

            val result = service.performAction(message.id, recipientId, "admin", MessageActionRequest("approve"))

            result.shouldBeInstanceOf<MessageResult.ValidationError>()
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should return Forbidden when a member holds a step-down request`() {
            val message = givenStepDownRequest(holder = recipientType)

            val result = service.performAction(message.id, recipientId, recipientType, MessageActionRequest("approve"))

            result.shouldBeInstanceOf<MessageResult.Forbidden>()
            verify(exactly = 0) { repository.save(any()) }
        }

        private val actor = AdminActor.Administrator(AdminId(recipientId))

        private fun givenApplication(
            relatedEntityId: UUID? = UUID.randomUUID(),
            senderId: UUID? = UUID.randomUUID(),
            holder: String = "admin",
        ): MessageEntity {
            val message =
                createTestMessage(
                    type = MessageType.GROUND_ADMIN_APPLICATION,
                    actionType = "approve_reject",
                    relatedEntityId = relatedEntityId,
                    senderId = senderId,
                    holder = holder,
                )
            every { repository.findById(message.id) } returns Optional.of(message)
            every { repository.save(any()) } answers { firstArg() }
            return message
        }

        private fun answer(
            message: MessageEntity,
            action: String,
            note: String? = null,
        ) = service.performAction(message.id, recipientId, message.recipientType, MessageActionRequest(action, note))

        @Test
        fun `should approve the application and mark the message when an admin approves`() {
            val applicantId = UUID.randomUUID()
            val applicationId = UUID.randomUUID()
            val message = givenApplication(applicationId, applicantId)
            every { groundAdminService.approveApplication(any(), any(), any()) } returns GroundAdminResult.Success()

            val result = answer(message, "approve")

            result.shouldBeInstanceOf<MessageResult.Success>()
            verify {
                groundAdminService.approveApplication(actor, MemberId(applicantId), GroundAdminApplicationId(applicationId))
            }
            verify { repository.save(match { it.status == MessageStatus.ACTIONED }) }
        }

        @Test
        fun `should decline the application with the note when an admin rejects`() {
            val applicantId = UUID.randomUUID()
            val applicationId = UUID.randomUUID()
            val message = givenApplication(applicationId, applicantId)
            every { groundAdminService.declineApplication(any(), any(), any(), any()) } returns GroundAdminResult.Success()

            val result = answer(message, "reject", "Too few reports")

            result.shouldBeInstanceOf<MessageResult.Success>()
            verify {
                groundAdminService.declineApplication(
                    actor,
                    MemberId(applicantId),
                    GroundAdminApplicationId(applicationId),
                    "Too few reports",
                )
            }
            verify { repository.save(match { it.status == MessageStatus.ACTIONED }) }
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = ["   "])
        fun `should refuse a rejection of an application without a reason`(note: String?) {
            val message = givenApplication()

            val result = answer(message, "reject", note)

            result.shouldBeInstanceOf<MessageResult.ValidationError>()
            verify(exactly = 0) { groundAdminService.declineApplication(any(), any(), any(), any()) }
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should refuse an answer when the application message names no application`() {
            val message = givenApplication(relatedEntityId = null)

            val result = answer(message, "approve")

            result.shouldBeInstanceOf<MessageResult.ValidationError>()
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should refuse an answer when the application message names no applicant`() {
            val message = givenApplication(senderId = null)

            val result = answer(message, "approve")

            result.shouldBeInstanceOf<MessageResult.ValidationError>()
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should leave the message unsaved when the application is already decided`() {
            val message = givenApplication()
            every { groundAdminService.approveApplication(any(), any(), any()) } returns
                GroundAdminResult.Conflict("Cannot approve this application")

            val result = answer(message, "approve")

            result shouldBe MessageResult.Conflict("Cannot approve this application")
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should return Forbidden when the admin's area does not hold the application`() {
            val message = givenApplication()
            every { groundAdminService.declineApplication(any(), any(), any(), any()) } returns
                GroundAdminResult.Forbidden("Member is outside your area")

            val result = answer(message, "reject", "Not mine")

            result shouldBe MessageResult.Forbidden("Member is outside your area")
            verify(exactly = 0) { repository.save(any()) }
        }

        @Test
        fun `should return Forbidden when a member holds an application message`() {
            val message = givenApplication(holder = recipientType)

            val result = answer(message, "approve")

            result.shouldBeInstanceOf<MessageResult.Forbidden>()
            verify(exactly = 0) { repository.save(any()) }
        }
    }

    @Nested
    inner class CloseVerificationMessages {
        private val answerer = MemberId(recipientId)
        private val pending = IssueVerification.createExistenceVerification(IssueId.generate())

        private fun givenOpen(messages: List<MessageEntity>) {
            every { repository.findOpenByVerification(pending.issueId.value, pending.id.value) } returns messages
            every { repository.saveAll(any<List<MessageEntity>>()) } answers { firstArg() }
        }

        private fun message(recipient: UUID) =
            MessageEntity(
                type = MessageType.VERIFY_NEW_ISSUE,
                title = "Verify Issue",
                body = "Please verify",
                recipientId = recipient,
                recipientType = "member",
                actionType = "confirm_verify",
            )

        @Test
        fun `should action the answerer's message with the outcome and dismiss the others`() {
            val own = message(answerer.value)
            val other = message(UUID.randomUUID())
            givenOpen(listOf(own, other))

            service.closeVerificationMessages(pending.complete(answerer, VerificationOutcome.NOT_FOUND))

            own.status shouldBe MessageStatus.ACTIONED
            own.actionResult shouldBe "not_found"
            other.status shouldBe MessageStatus.DISMISSED
            other.actionResult shouldBe null
        }

        @Test
        fun `should dismiss every message when the verification expired`() {
            val messages = listOf(message(answerer.value), message(UUID.randomUUID()))
            givenOpen(messages)

            service.closeVerificationMessages(pending.expire())

            messages.map { it.status }.toSet() shouldBe setOf(MessageStatus.DISMISSED)
        }

        @Test
        fun `should change nothing when no message is open`() {
            givenOpen(emptyList())

            service.closeVerificationMessages(pending.expire())

            verify(exactly = 0) { repository.save(any()) }
            verify(exactly = 0) { repository.saveAll(match<List<MessageEntity>> { it.isNotEmpty() }) }
        }
    }

    @Nested
    inner class CreateMessage {
        @Test
        fun `should save and return message`() {
            val message = createTestMessage()

            every { repository.save(any()) } returns message

            val result = service.createMessage(message)

            result.id shouldBe message.id
            verify { repository.save(message) }
        }
    }

    @Nested
    inner class CreateMessagesForRecipients {
        @Test
        fun `should create message for each recipient`() {
            val recipientIds = listOf(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())

            every { repository.save(any()) } answers { firstArg() }

            val results =
                service.createMessagesForRecipients(
                    recipientIds = recipientIds,
                    recipientType = "member",
                ) { id ->
                    MessageEntity(
                        type = MessageType.VERIFY_NEW_ISSUE,
                        title = "Verify Issue",
                        body = "Please verify",
                        recipientId = id,
                        recipientType = "member",
                    )
                }

            results.size shouldBe 3
            verify(exactly = 3) { repository.save(any()) }
        }
    }

    @Nested
    inner class GetUnreadCount {
        @Test
        fun `should return unread count for recipient`() {
            every { repository.countUnread(recipientId, recipientType) } returns 5

            val result = service.getUnreadCount(recipientId, recipientType)

            result shouldBe 5
        }
    }
}
