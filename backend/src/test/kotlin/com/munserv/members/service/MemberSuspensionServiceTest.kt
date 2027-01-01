package com.munserv.members.service

import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.repository.MemberRepository
import com.munserv.groundadmin.repository.GroundAdminApplicationRepository
import com.munserv.groundadmin.service.GroundAdminResult
import com.munserv.groundadmin.service.GroundAdminService
import com.munserv.shared.email.EmailService
import com.munserv.shared.security.AdminActor
import com.munserv.shared.security.SectorScopeService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.Called
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class MemberSuspensionServiceTest {
    private val memberRepository: MemberRepository = mockk()
    private val sectorScopeService: SectorScopeService = mockk()
    private val emailService: EmailService = mockk(relaxed = true)
    private val groundAdminService: GroundAdminService = mockk()
    private val applicationRepository: GroundAdminApplicationRepository = mockk()
    private val service =
        MemberSuspensionService(memberRepository, sectorScopeService, emailService, groundAdminService, applicationRepository)

    private val actor = AdminActor.Administrator(AdminId.generate())
    private val memberId = MemberId.generate()

    @BeforeEach
    fun setUp() {
        every { sectorScopeService.mayActIn(any(), any()) } returns true
        every { memberRepository.saveAndFlush(any()) } answers { firstArg() }
        every { applicationRepository.findPendingForMemberInSector(any(), any()) } returns null
    }

    @Test
    fun `should not revoke anything when a plain member is suspended`() {
        given(MemberStatus.Active)

        service.suspend(actor, memberId, "Reason")

        verify { groundAdminService wasNot Called }
    }

    @Test
    fun `should save the status on the member as the revocation left it`() {
        val before = given(MemberStatus.Active).promoteToGroundAdmin()
        val revoked = before.demoteFromGroundAdmin()
        every { memberRepository.findByIdForUpdate(memberId) } returns before
        every { groundAdminService.revoke(actor, memberId, any()) } returns GroundAdminResult.Success()
        every { memberRepository.findById(memberId) } returns revoked

        service.suspend(actor, memberId, "Reason")

        verify {
            memberRepository.saveAndFlush(
                match { it.status == MemberStatus.Suspended && it.groundAdminStatus == revoked.groundAdminStatus },
            )
        }
        verify { emailService.sendSuspendedEmail(before.email, before.fullName, "Reason", true) }
    }

    @Test
    fun `should answer MemberNotFound on both when the member is unknown`() {
        every { memberRepository.findByIdForUpdate(memberId) } returns null

        service.suspend(actor, memberId, "Reason") shouldBe SuspensionResult.MemberNotFound
        service.reinstate(actor, memberId) shouldBe SuspensionResult.MemberNotFound
        assertNothingDone()
    }

    @Test
    fun `should check the area before the status and the reason`() {
        given(MemberStatus.Deleted)
        every { sectorScopeService.mayActIn(any(), any()) } returns false

        service.suspend(actor, memberId, "").shouldBeInstanceOf<SuspensionResult.Forbidden>()
        service.reinstate(actor, memberId).shouldBeInstanceOf<SuspensionResult.Forbidden>()
        assertNothingDone()
    }

    @Test
    fun `should check the status before the reason`() {
        given(MemberStatus.Suspended)

        service.suspend(actor, memberId, "") shouldBe SuspensionResult.InvalidStatus("suspended", "active")
        assertNothingDone()
    }

    @Test
    fun `should answer InvalidStatus when reinstating a member who is not suspended`() {
        given(MemberStatus.PendingApproval)

        service.reinstate(actor, memberId) shouldBe SuspensionResult.InvalidStatus("pending_approval", "suspended")
        assertNothingDone()
    }

    @Test
    fun `should answer ValidationError when the reason is blank or longer than 500 characters`() {
        given(MemberStatus.Active)

        listOf("", "  ", "a".repeat(501)).forEach {
            service.suspend(actor, memberId, it).shouldBeInstanceOf<SuspensionResult.ValidationError>()
        }
        assertNothingDone()
    }

    @Test
    fun `should save the suspended member before sending the email with the reason`() {
        val member = given(MemberStatus.Active)

        val result = service.suspend(actor, memberId, "a".repeat(500))

        result.shouldBeInstanceOf<SuspensionResult.Success>().member.status shouldBe MemberStatus.Suspended
        verifyOrder {
            memberRepository.saveAndFlush(match { it.status == MemberStatus.Suspended })
            emailService.sendSuspendedEmail(member.email, member.fullName, "a".repeat(500), false)
        }
    }

    @Test
    fun `should save the reinstated member before sending the email`() {
        val member = given(MemberStatus.Suspended)

        val result = service.reinstate(actor, memberId)

        result.shouldBeInstanceOf<SuspensionResult.Success>().member.status shouldBe MemberStatus.Active
        verifyOrder {
            memberRepository.saveAndFlush(match { it.status == MemberStatus.Active })
            emailService.sendReinstatedEmail(member.email, member.fullName)
        }
    }

    private fun assertNothingDone() {
        verify(exactly = 0) { memberRepository.saveAndFlush(any()) }
        verify { emailService wasNot Called }
    }

    private fun given(status: MemberStatus): Member {
        val member =
            Member(
                id = memberId,
                sectorId = SectorId.generate(),
                email = "thandi@example.com",
                emailHash = "hash",
                passwordHash = null,
                mustChangePassword = false,
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Thandi",
                surname = "Nkosi",
                address = "1 Test Street",
                registrationLocation = GeoPoint(-26.13, 27.98),
                status = status,
                createdAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH,
            )
        every { memberRepository.findByIdForUpdate(memberId) } returns member
        return member
    }
}
