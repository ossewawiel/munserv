package com.munserv.groundadmin.service

import com.munserv.admin.domain.Admin
import com.munserv.admin.domain.AdminRole
import com.munserv.admin.repository.AdminRepository
import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.repository.MemberRepository
import com.munserv.groundadmin.api.GroundAdminInfoResponse
import com.munserv.groundadmin.api.GroundAdminListResponse
import com.munserv.groundadmin.domain.ApplicationStatus
import com.munserv.groundadmin.domain.ApplicationType
import com.munserv.groundadmin.domain.GroundAdminApplication
import com.munserv.groundadmin.domain.GroundAdminApplicationId
import com.munserv.groundadmin.repository.GroundAdminApplicationRepository
import com.munserv.messages.domain.MessageEntity
import com.munserv.messages.service.MessageService
import com.munserv.sectors.domain.Sector
import com.munserv.sectors.repository.SectorRepository
import com.munserv.shared.enums.GroundAdminStatus
import com.munserv.shared.enums.MessageType
import com.munserv.shared.security.AdminActor
import com.munserv.shared.security.SectorScopeService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.shared.types.SectorId
import com.munserv.verification.domain.SectorPendingCounts
import com.munserv.verification.service.VerificationService
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.Runs
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant

class GroundAdminServiceTest {
    private lateinit var applicationRepository: GroundAdminApplicationRepository
    private lateinit var memberRepository: MemberRepository
    private lateinit var adminRepository: AdminRepository
    private lateinit var sectorRepository: SectorRepository
    private lateinit var messageService: MessageService
    private lateinit var verificationService: VerificationService
    private lateinit var service: GroundAdminService

    private val sectorId = SectorId.generate()
    private val memberId = MemberId.generate()
    private val adminId = MemberId.generate()
    private val actor = AdminActor.Administrator(AdminId(adminId.value))
    private lateinit var sectorScopeService: SectorScopeService

    @BeforeEach
    fun setup() {
        clearAllMocks()
        applicationRepository = mockk(relaxed = true)
        memberRepository = mockk(relaxed = true)
        adminRepository = mockk(relaxed = true)
        sectorRepository = mockk(relaxed = true)
        messageService = mockk(relaxed = true)
        verificationService = mockk()
        every { verificationService.pendingCountsForSector(any()) } returns SectorPendingCounts.NONE
        every { verificationService.countCompletedBy(any()) } returns 0L
        every { verificationService.expireAssignedTo(any()) } just Runs
        sectorScopeService = mockk()
        every { sectorScopeService.mayActIn(any(), any()) } returns true
        service =
            GroundAdminService(
                sectorScopeService = sectorScopeService,
                applicationRepository = applicationRepository,
                memberRepository = memberRepository,
                adminRepository = adminRepository,
                sectorRepository = sectorRepository,
                messageService = messageService,
                verificationService = verificationService,
            )
    }

    private fun createTestMember(
        id: MemberId = memberId,
        sectorId: SectorId = this.sectorId,
        isGroundAdmin: Boolean = false,
        groundAdminStatus: GroundAdminStatus? = null,
    ): Member =
        Member(
            id = id,
            sectorId = sectorId,
            email = "test@example.com",
            emailHash = "testhash",
            passwordHash = "pwhash",
            mustChangePassword = false,
            phoneHash = null,
            pinHash = null,
            phone = "+27821234567",
            firstName = "Test",
            surname = "Member",
            address = "123 Test Street",
            registrationLocation = GeoPoint(27.9833, -26.1367),
            status = MemberStatus.Active,
            createdAt = Instant.now(),
            updatedAt = Instant.now(),
            isGroundAdmin = isGroundAdmin,
            groundAdminStatus = groundAdminStatus,
            groundAdminSince = if (isGroundAdmin) Instant.now() else null,
            groundAdminResponseRate = if (isGroundAdmin) java.math.BigDecimal("100.00") else null,
        )

    private fun createTestSector(id: SectorId = sectorId): Sector =
        Sector(
            id = id,
            podId = PodId.generate(),
            name = "Test Sector",
            center = GeoPoint(27.9833, -26.1367),
        )

    private fun createTestAdmin(
        id: MemberId = adminId,
        sectorId: SectorId = this.sectorId,
    ): Admin =
        Admin(
            id = AdminId(id.value),
            sectorId = sectorId,
            email = "admin@example.com",
            displayName = "Test Admin",
            role = AdminRole.SECTOR_ADMIN,
            createdAt = Instant.now(),
            updatedAt = Instant.now(),
        )

    private fun createTestApplication(
        id: GroundAdminApplicationId = GroundAdminApplicationId.generate(),
        memberId: MemberId = this.memberId,
        type: ApplicationType = ApplicationType.APPLICATION,
        status: ApplicationStatus = ApplicationStatus.PENDING,
        invitedBy: MemberId? = null,
    ): GroundAdminApplication =
        GroundAdminApplication(
            id = id,
            memberId = memberId,
            sectorId = sectorId,
            type = type,
            invitedBy = invitedBy,
            status = status,
            createdAt = Instant.now(),
            updatedAt = Instant.now(),
        )

    @Nested
    inner class Apply {
        @Test
        fun `should create application and return Success`() {
            val member = createTestMember()

            every { memberRepository.findByIdForUpdate(memberId) } returns member
            every { applicationRepository.findPendingForMemberInSector(memberId, sectorId) } returns null
            every { applicationRepository.save(any()) } answers { firstArg() }
            every { adminRepository.findBySectorId(sectorId) } returns emptyList()

            val result = service.apply(memberId)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { applicationRepository.save(any()) }
        }

        @Test
        fun `should return NotFound when member not found`() {
            every { memberRepository.findByIdForUpdate(memberId) } returns null

            val result = service.apply(memberId)

            result.shouldBeInstanceOf<GroundAdminResult.NotFound>()
        }

        @Test
        fun `should return Conflict when already a ground admin`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)

            every { memberRepository.findByIdForUpdate(memberId) } returns member

            val result = service.apply(memberId)

            result.shouldBeInstanceOf<GroundAdminResult.Conflict>()
        }

        @Test
        fun `should return Conflict when pending application exists`() {
            val member = createTestMember()
            val existingApplication = createTestApplication()

            every { memberRepository.findByIdForUpdate(memberId) } returns member
            every { applicationRepository.findPendingForMemberInSector(memberId, sectorId) } returns existingApplication

            val result = service.apply(memberId)

            result.shouldBeInstanceOf<GroundAdminResult.Conflict>()
        }

        @Test
        fun `should notify sector admins when application created`() {
            val member = createTestMember()
            val messageSlot = slot<MessageEntity>()

            every { memberRepository.findByIdForUpdate(memberId) } returns member
            every { applicationRepository.findPendingForMemberInSector(memberId, sectorId) } returns null
            every { applicationRepository.save(any()) } answers { firstArg() }
            every { adminRepository.findBySectorId(sectorId) } returns listOf(createTestAdmin())
            every { messageService.createMessage(capture(messageSlot)) } answers { firstArg() }

            service.apply(memberId)

            messageSlot.captured.recipientId shouldBe adminId.value
            messageSlot.captured.recipientType shouldBe "admin"
        }
    }

    @Nested
    inner class MemberNotActive {
        private val notActive =
            listOf(MemberStatus.PendingApproval, MemberStatus.Suspended, MemberStatus.Deleted)

        private fun assertRefusedAndNothingStored(call: () -> GroundAdminResult) {
            notActive.forEach { status ->
                every { memberRepository.findByIdForUpdate(memberId) } returns createTestMember().copy(status = status)

                call() shouldBe GroundAdminResult.Conflict("Member is not active")
            }
            verify(exactly = 0) { applicationRepository.save(any()) }
            verify(exactly = 0) { messageService.createMessage(any()) }
        }

        @Test
        fun `should return Conflict and store nothing when applying while not active`() =
            assertRefusedAndNothingStored { service.apply(memberId) }

        @Test
        fun `should return Conflict and store nothing when inviting a member who is not active`() =
            assertRefusedAndNothingStored { service.invite(actor, memberId, null) }
    }

    @Nested
    inner class AcceptInvitation {
        @BeforeEach
        fun lockedMember() {
            every { memberRepository.findByIdForUpdate(memberId) } returns createTestMember()
        }

        @Test
        fun `should accept invitation and promote member`() {
            val applicationId = GroundAdminApplicationId.generate()
            val invitation =
                createTestApplication(
                    id = applicationId,
                    type = ApplicationType.INVITATION,
                    invitedBy = adminId,
                )

            every { applicationRepository.findById(applicationId) } returns invitation
            every { applicationRepository.save(any()) } answers { firstArg() }
            every { memberRepository.save(any()) } answers { firstArg() }

            val result = service.acceptInvitation(memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { memberRepository.save(match { it.isGroundAdmin }) }
        }

        @Test
        fun `should return NotFound when application not found`() {
            val applicationId = GroundAdminApplicationId.generate()

            every { applicationRepository.findById(applicationId) } returns null

            val result = service.acceptInvitation(memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.NotFound>()
        }

        @Test
        fun `should return NotFound when application belongs to different member`() {
            val applicationId = GroundAdminApplicationId.generate()
            val otherMemberId = MemberId.generate()
            val invitation =
                createTestApplication(
                    id = applicationId,
                    memberId = otherMemberId,
                    type = ApplicationType.INVITATION,
                )

            every { applicationRepository.findById(applicationId) } returns invitation

            val result = service.acceptInvitation(memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.NotFound>()
        }

        @Test
        fun `should return ValidationError when not an invitation`() {
            val applicationId = GroundAdminApplicationId.generate()
            // Not an invitation - it's an application
            val application =
                createTestApplication(
                    id = applicationId,
                    type = ApplicationType.APPLICATION,
                )

            every { applicationRepository.findById(applicationId) } returns application

            val result = service.acceptInvitation(memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.ValidationError>()
        }

        @Test
        fun `should return Conflict when invitation not pending`() {
            val applicationId = GroundAdminApplicationId.generate()
            // Already processed invitation
            val invitation =
                createTestApplication(
                    id = applicationId,
                    type = ApplicationType.INVITATION,
                    status = ApplicationStatus.ACCEPTED,
                )

            every { applicationRepository.findById(applicationId) } returns invitation

            val result = service.acceptInvitation(memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.Conflict>()
        }

        @Test
        fun `should notify inviter with acceptance message when invitation accepted`() {
            val applicationId = GroundAdminApplicationId.generate()
            val invitation =
                createTestApplication(
                    id = applicationId,
                    type = ApplicationType.INVITATION,
                    invitedBy = adminId,
                )
            val messageSlot = slot<MessageEntity>()

            every { applicationRepository.findById(applicationId) } returns invitation
            every { applicationRepository.save(any()) } answers { firstArg() }
            every { memberRepository.save(any()) } answers { firstArg() }
            every { messageService.createMessage(capture(messageSlot)) } answers { firstArg() }

            val result = service.acceptInvitation(memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()

            verify { messageService.createMessage(any()) }

            with(messageSlot.captured) {
                type shouldBe MessageType.GROUND_ADMIN_INVITATION_ACCEPTED
                recipientId shouldBe adminId.value
                recipientType shouldBe "admin"
                senderId shouldBe memberId.value
                senderType shouldBe "member"
                relatedEntityId shouldBe memberId.value
                relatedEntityType shouldBe "member"
                actionType shouldBe "view"
            }
        }
    }

    @Nested
    inner class DeclineInvitation {
        @Test
        fun `should decline invitation and notify inviter`() {
            val applicationId = GroundAdminApplicationId.generate()
            val invitation =
                createTestApplication(
                    id = applicationId,
                    type = ApplicationType.INVITATION,
                    invitedBy = adminId,
                )
            val member = createTestMember()

            every { applicationRepository.findById(applicationId) } returns invitation
            every { memberRepository.findById(memberId) } returns member
            every { applicationRepository.save(any()) } answers { firstArg() }
            val messageSlot = slot<MessageEntity>()
            every { messageService.createMessage(capture(messageSlot)) } answers { firstArg() }

            val result = service.declineInvitation(memberId, applicationId, "Not interested")

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            messageSlot.captured.recipientId shouldBe adminId.value
            messageSlot.captured.recipientType shouldBe "admin"
        }
    }

    @Nested
    inner class Invite {
        @Test
        fun `should create invitation and send message to member`() {
            val admin = createTestAdmin()
            val member = createTestMember()
            val sector = createTestSector()

            every { adminRepository.findById(AdminId(adminId.value)) } returns admin
            every { memberRepository.findByIdForUpdate(memberId) } returns member
            every { sectorRepository.findById(sectorId) } returns sector
            every { applicationRepository.findPendingForMemberInSector(memberId, sectorId) } returns null
            every { applicationRepository.save(any()) } answers { firstArg() }

            val result = service.invite(actor, memberId, "Welcome!")

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { messageService.createMessage(any()) }
        }

        @Test
        fun `should return Conflict when member already ground admin`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)

            every { memberRepository.findByIdForUpdate(memberId) } returns member

            val result = service.invite(actor, memberId, null)

            result.shouldBeInstanceOf<GroundAdminResult.Conflict>()
        }
    }

    @Nested
    inner class OutsideArea {
        private val applicationId = GroundAdminApplicationId.generate()

        @BeforeEach
        fun refuse() {
            every { sectorScopeService.mayActIn(actor, sectorId) } returns false
        }

        private fun givenMember() {
            // Not a ground admin: a refused caller must not learn that
            every { memberRepository.findById(memberId) } returns createTestMember()
            every { memberRepository.findByIdForUpdate(memberId) } returns createTestMember()
        }

        private fun givenApplication(type: ApplicationType) {
            every { applicationRepository.findById(applicationId) } returns createTestApplication(id = applicationId, type = type)
        }

        private fun assertRefused(result: GroundAdminResult) {
            result shouldBe GroundAdminResult.Forbidden("Member is outside your area")
            verify(exactly = 0) { applicationRepository.save(any()) }
            verify(exactly = 0) { memberRepository.save(any()) }
            verify(exactly = 0) { messageService.createMessage(any()) }
        }

        @Test
        fun `should return Forbidden when inviting a member outside the area`() {
            givenMember()

            assertRefused(service.invite(actor, memberId, null))
        }

        @Test
        fun `should return Forbidden when revoking an invitation outside the area`() {
            givenApplication(ApplicationType.INVITATION)

            assertRefused(service.revokeInvitation(actor, memberId, applicationId))
        }

        @Test
        fun `should return Forbidden when approving an application outside the area`() {
            givenApplication(ApplicationType.APPLICATION)
            every { memberRepository.findByIdForUpdate(memberId) } returns createTestMember()

            assertRefused(service.approveApplication(actor, memberId, applicationId))
        }

        @Test
        fun `should return Forbidden when declining an application outside the area`() {
            givenApplication(ApplicationType.APPLICATION)

            assertRefused(service.declineApplication(actor, memberId, applicationId, "reason"))
        }

        @Test
        fun `should return Forbidden when revoking a member outside the area`() {
            givenMember()

            assertRefused(service.revoke(actor, memberId, "reason"))
        }

        @Test
        fun `should return Forbidden when updating the status of a member outside the area`() {
            givenMember()

            assertRefused(service.updateStatus(actor, memberId, GroundAdminStatus.ON_HOLD))
        }

        @Test
        fun `should return Forbidden and read no members when listing a sector outside the area`() {
            val result = service.listGroundAdmins(actor, sectorId)

            result shouldBe GroundAdminResult.Forbidden("Sector is outside your area")
            verify(exactly = 0) { memberRepository.findBySectorIdAndIsGroundAdmin(any(), any()) }
        }
    }

    @Nested
    inner class ApproveApplication {
        @BeforeEach
        fun lockedMember() {
            every { memberRepository.findByIdForUpdate(memberId) } returns createTestMember()
        }

        @Test
        fun `should approve application and promote member`() {
            val applicationId = GroundAdminApplicationId.generate()
            val application = createTestApplication(id = applicationId)

            every { applicationRepository.findById(applicationId) } returns application
            every { applicationRepository.save(any()) } answers { firstArg() }
            every { memberRepository.save(any()) } answers { firstArg() }

            val result = service.approveApplication(actor, memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { memberRepository.save(match { it.isGroundAdmin }) }
            verify { messageService.createMessage(any()) }
        }

        @Test
        fun `should return NotFound when application not found`() {
            val applicationId = GroundAdminApplicationId.generate()

            every { applicationRepository.findById(applicationId) } returns null

            val result = service.approveApplication(actor, memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.NotFound>()
        }

        @Test
        fun `should return NotFound when application memberId mismatch`() {
            val applicationId = GroundAdminApplicationId.generate()
            val otherMemberId = MemberId.generate()
            val application = createTestApplication(id = applicationId, memberId = otherMemberId)

            every { applicationRepository.findById(applicationId) } returns application

            val result = service.approveApplication(actor, memberId, applicationId)

            result.shouldBeInstanceOf<GroundAdminResult.NotFound>()
        }
    }

    @Nested
    inner class DeclineApplication {
        @Test
        fun `should decline application and notify member`() {
            val applicationId = GroundAdminApplicationId.generate()
            val application = createTestApplication(id = applicationId)

            every { applicationRepository.findById(applicationId) } returns application
            every { applicationRepository.save(any()) } answers { firstArg() }

            val result = service.declineApplication(actor, memberId, applicationId, "Insufficient activity")

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { messageService.createMessage(any()) }
        }
    }

    @Nested
    inner class Revoke {
        @Test
        fun `should revoke ground admin status and notify member`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)

            every { memberRepository.findById(memberId) } returns member
            every { memberRepository.save(any()) } answers { firstArg() }

            val result = service.revoke(actor, memberId, "Performance issues")

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { memberRepository.save(match { it.groundAdminStatus == GroundAdminStatus.INACTIVE && !it.isCurrentGroundAdmin }) }
            verify { messageService.createMessage(any()) }
            verify { verificationService.expireAssignedTo(memberId) }
        }

        @Test
        fun `should return Conflict when member not a ground admin`() {
            val member = createTestMember(isGroundAdmin = false)

            every { memberRepository.findById(memberId) } returns member

            val result = service.revoke(actor, memberId, "reason")

            result.shouldBeInstanceOf<GroundAdminResult.Conflict>()
            verify(exactly = 0) { verificationService.expireAssignedTo(any()) }
        }
    }

    @Nested
    inner class UpdateStatus {
        @Test
        fun `should update status to ON_HOLD`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)

            every { memberRepository.findByIdForUpdate(memberId) } returns member
            every { memberRepository.save(any()) } answers { firstArg() }

            val result = service.updateStatus(actor, memberId, GroundAdminStatus.ON_HOLD)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { memberRepository.save(match { it.groundAdminStatus == GroundAdminStatus.ON_HOLD }) }
        }

        @Test
        fun `should update status to ACTIVE`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ON_HOLD)

            every { memberRepository.findByIdForUpdate(memberId) } returns member
            every { memberRepository.save(any()) } answers { firstArg() }

            val result = service.updateStatus(actor, memberId, GroundAdminStatus.ACTIVE)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            verify { memberRepository.save(match { it.groundAdminStatus == GroundAdminStatus.ACTIVE }) }
        }

        @Test
        fun `should return ValidationError and not save when status set to INACTIVE`() {
            val result = service.updateStatus(actor, memberId, GroundAdminStatus.INACTIVE)

            result.shouldBeInstanceOf<GroundAdminResult.ValidationError>()
            verify(exactly = 0) { memberRepository.save(any()) }
        }

        @Test
        fun `should return Conflict when member not a ground admin`() {
            val member = createTestMember(isGroundAdmin = false)

            every { memberRepository.findByIdForUpdate(memberId) } returns member

            val result = service.updateStatus(actor, memberId, GroundAdminStatus.ON_HOLD)

            result.shouldBeInstanceOf<GroundAdminResult.Conflict>()
        }
    }

    @Nested
    inner class RequestStepDown {
        @Test
        fun `should notify sector admins`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            val messageSlot = slot<MessageEntity>()

            every { memberRepository.findById(memberId) } returns member
            every { adminRepository.findBySectorId(sectorId) } returns listOf(createTestAdmin())
            every { messageService.createMessage(capture(messageSlot)) } answers { firstArg() }

            val result = service.requestStepDown(memberId, "Personal reasons")

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            messageSlot.captured.recipientId shouldBe adminId.value
            messageSlot.captured.recipientType shouldBe "admin"
        }

        @Test
        fun `should return Conflict when not a ground admin`() {
            val member = createTestMember(isGroundAdmin = false)

            every { memberRepository.findById(memberId) } returns member

            val result = service.requestStepDown(memberId, null)

            result.shouldBeInstanceOf<GroundAdminResult.Conflict>()
        }
    }

    @Nested
    inner class ApproveStepDown {
        private fun givenMember(member: Member?) {
            every { memberRepository.findById(memberId) } returns member
            every { memberRepository.save(any()) } answers { firstArg() }
        }

        private fun assertEndsRole(status: GroundAdminStatus) {
            givenMember(createTestMember(isGroundAdmin = true, groundAdminStatus = status))

            val result = service.approveStepDown(actor, memberId, Instant.now())

            result shouldBe GroundAdminResult.Success(mapOf("status" to "inactive"))
            verify {
                memberRepository.save(
                    match { it.isGroundAdmin && it.groundAdminStatus == GroundAdminStatus.INACTIVE && it.groundAdminSince != null },
                )
            }
            verify(exactly = 0) { messageService.createMessage(any()) }
            verify { verificationService.expireAssignedTo(memberId) }
        }

        @Test
        fun `should end the role of an active ground admin without a message`() = assertEndsRole(GroundAdminStatus.ACTIVE)

        @Test
        fun `should end the role of a ground admin on hold`() = assertEndsRole(GroundAdminStatus.ON_HOLD)

        @Test
        fun `should return NotFound and save nothing when the member does not exist`() {
            givenMember(null)

            val result = service.approveStepDown(actor, memberId, Instant.now())

            result shouldBe GroundAdminResult.NotFound("Member not found")
            verify(exactly = 0) { memberRepository.save(any()) }
        }

        @Test
        fun `should return Conflict and save nothing when the role has ended`() {
            givenMember(createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.INACTIVE))

            val result = service.approveStepDown(actor, memberId, Instant.now())

            result shouldBe GroundAdminResult.Conflict("Member is not a Ground Admin")
            verify(exactly = 0) { memberRepository.save(any()) }
        }

        @Test
        fun `should return Conflict and save nothing when the request is from an earlier term`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            givenMember(member)

            val result = service.approveStepDown(actor, memberId, requireNotNull(member.groundAdminSince).minusSeconds(1))

            result shouldBe GroundAdminResult.Conflict("Step-down request is from an earlier term")
            verify(exactly = 0) { memberRepository.save(any()) }
        }

        @Test
        fun `should return Forbidden and save nothing when the sector is outside the admin's area`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            givenMember(member)
            every { sectorScopeService.mayActIn(actor, member.sectorId) } returns false

            val result = service.approveStepDown(actor, memberId, Instant.now())

            result.shouldBeInstanceOf<GroundAdminResult.Forbidden>()
            verify(exactly = 0) { memberRepository.save(any()) }
        }
    }

    @Nested
    inner class ListGroundAdmins {
        private fun listed(status: GroundAdminStatus? = null): GroundAdminListResponse =
            (service.listGroundAdmins(actor, sectorId, status) as GroundAdminResult.Success)
                .data
                .shouldBeInstanceOf<GroundAdminListResponse>()

        @Test
        fun `should return list of ground admins in sector`() {
            val ga1 = createTestMember(id = MemberId.generate(), isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            val ga2 = createTestMember(id = MemberId.generate(), isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)

            every { memberRepository.findBySectorIdAndIsGroundAdmin(sectorId, true) } returns listOf(ga1, ga2)

            val result = listed()

            result.items.size shouldBe 2
            result.total shouldBe 2
        }

        @Test
        fun `should filter by status when provided`() {
            val ga = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ON_HOLD)

            every {
                memberRepository.findBySectorIdAndIsGroundAdminAndGroundAdminStatus(
                    sectorId,
                    true,
                    GroundAdminStatus.ON_HOLD,
                )
            } returns listOf(ga)

            val result = listed(GroundAdminStatus.ON_HOLD)

            result.items.size shouldBe 1
        }

        @Test
        fun `should add unassigned sector verifications to each pending count when listing ground admins`() {
            val ga1 = createTestMember(id = MemberId.generate(), isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            val ga2 = createTestMember(id = MemberId.generate(), isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            every { memberRepository.findBySectorIdAndIsGroundAdmin(sectorId, true) } returns listOf(ga1, ga2)
            every { verificationService.pendingCountsForSector(sectorId) } returns
                SectorPendingCounts(unassigned = 2, byAssignee = mapOf(ga1.id to 3L))

            val result = listed()

            result.items.map { it.memberId to it.pendingVerifications } shouldBe
                listOf(ga1.id.toString() to 5, ga2.id.toString() to 2)
        }

        @Test
        fun `should report zero pending when listed ground admin is inactive`() {
            val active = createTestMember(id = MemberId.generate(), isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            val ended = createTestMember(id = MemberId.generate(), isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.INACTIVE)
            every { memberRepository.findBySectorIdAndIsGroundAdmin(sectorId, true) } returns listOf(active, ended)
            every { verificationService.pendingCountsForSector(sectorId) } returns
                SectorPendingCounts(unassigned = 2, byAssignee = mapOf(ended.id to 4L))

            val result = listed()

            result.items.map { it.memberId to it.pendingVerifications } shouldBe
                listOf(active.id.toString() to 2, ended.id.toString() to 0)
        }

        @Test
        fun `should read sector pending counts once when listing several ground admins`() {
            val admins =
                List(3) { createTestMember(id = MemberId.generate(), isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE) }
            every { memberRepository.findBySectorIdAndIsGroundAdmin(sectorId, true) } returns admins
            every { verificationService.pendingCountsForSector(sectorId) } returns
                SectorPendingCounts(unassigned = 1, byAssignee = emptyMap())

            val result = listed()

            result.items.map { it.pendingVerifications } shouldBe listOf(1, 1, 1)
            verify(exactly = 1) { verificationService.pendingCountsForSector(sectorId) }
        }
    }

    @Nested
    inner class GetMyGroundAdminInfo {
        @Test
        fun `should return null for non-ground-admin`() {
            val member = createTestMember(isGroundAdmin = false)

            every { memberRepository.findById(memberId) } returns member

            val result = service.getMyGroundAdminInfo(memberId)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
            (result as GroundAdminResult.Success).data shouldBe null
        }

        @Test
        fun `should return info for ground admin`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)

            every { memberRepository.findById(memberId) } returns member

            val result = service.getMyGroundAdminInfo(memberId)

            result.shouldBeInstanceOf<GroundAdminResult.Success>()
        }

        @Test
        fun `should return real pending and total counts when member is a ground admin`() {
            val member = createTestMember(isGroundAdmin = true, groundAdminStatus = GroundAdminStatus.ACTIVE)
            every { memberRepository.findById(memberId) } returns member
            every { verificationService.pendingCountsForSector(sectorId) } returns
                SectorPendingCounts(unassigned = 2, byAssignee = mapOf(memberId to 1L))
            every { verificationService.countCompletedBy(memberId) } returns 7L

            val result = service.getMyGroundAdminInfo(memberId)

            val info = (result as GroundAdminResult.Success).data.shouldBeInstanceOf<GroundAdminInfoResponse>()
            info.pendingVerifications shouldBe 3
            info.totalVerifications shouldBe 7
        }
    }
}
