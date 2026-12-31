package com.munserv.members.api

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Email
import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.domain.Password
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.shared.config.TestEmailConfig
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mail.MailAuthenticationException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Not @Transactional on purpose: AC5 proves that the service transaction rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
class MemberSuspensionTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var mailSender: JavaMailSender

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val sectorId = "550e8400-e29b-41d4-a716-446655440001"
    private val otherSectorId = "550e8400-e29b-41d4-a716-446655440002"
    private val podId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
    private val sectorAdminId = "550e8400-e29b-41d4-a716-446655440020"
    private val password = "Member456"
    private val reason = "Posted insults in three reports"

    private val createdMembers = mutableListOf<UUID>()
    private val createdAdmins = mutableListOf<UUID>()
    private val createdWards = mutableListOf<UUID>()

    @BeforeEach
    fun resetMail() {
        clearMocks(mailSender)
        every { mailSender.send(any<SimpleMailMessage>()) } returns Unit
    }

    @AfterEach
    fun cleanUp() {
        createdMembers.forEach { jdbc.update("DELETE FROM members WHERE id = ?", it) }
        createdAdmins.forEach { jdbc.update("DELETE FROM admins WHERE id = ?", it) }
        createdWards.forEach { jdbc.update("DELETE FROM wards WHERE id = ?", it) }
        createdMembers.clear()
        createdAdmins.clear()
        createdWards.clear()
    }

    @Test
    fun `should suspend an active member and send one email with the reason`() {
        val member = newMember(MemberStatus.Active)
        val sent = slot<SimpleMailMessage>()

        suspend(member.id, adminToken(sectorAdminId)).andExpect { status { isNoContent() } }

        statusOf(member.id) shouldBe "suspended"
        verify(exactly = 1) { mailSender.send(capture(sent)) }
        val text = requireNotNull(sent.captured.text)
        text shouldContain reason
        text shouldContain "You can no longer log in."
        requireNotNull(sent.captured.subject) shouldContain member.email
    }

    @Test
    fun `should reinstate a suspended member who then logs in with the password from before`() {
        val member = newMember(MemberStatus.Suspended)
        login(member).andExpect { status { isForbidden() } }

        reinstate(member.id, adminToken(sectorAdminId)).andExpect { status { isNoContent() } }

        statusOf(member.id) shouldBe "active"
        verify(exactly = 1) { mailSender.send(any<SimpleMailMessage>()) }
        login(member).andExpect { status { isOk() } }
    }

    @Test
    fun `should refuse an administrator of another area and change nothing on both`() {
        val active = newMember(MemberStatus.Active)
        val suspended = newMember(MemberStatus.Suspended)
        val before = listOf(rowOf(active.id), rowOf(suspended.id))
        val outsiders =
            listOf(
                adminToken(insertAdmin("sector_admin", sectorId = UUID.fromString(otherSectorId))),
                adminToken(insertAdmin("ward_admin", wardId = insertWard())),
            )
        // A member is stopped before the controller, so the answer has no error body
        val member = jwtService.generateAccessToken(newMember(MemberStatus.Active).id, "member")

        suspend(active.id, member).andExpect { status { isForbidden() } }
        reinstate(suspended.id, member).andExpect { status { isForbidden() } }
        outsiders.forEach { token ->
            listOf(suspend(active.id, token), reinstate(suspended.id, token)).forEach { answer ->
                answer.andExpect {
                    status { isForbidden() }
                    jsonPath("$.error.code") { value("FORBIDDEN") }
                }
            }
        }
        suspend(active.id, null).andExpect { status { isUnauthorized() } }
        reinstate(suspended.id, null).andExpect { status { isUnauthorized() } }

        listOf(rowOf(active.id), rowOf(suspended.id)) shouldBe before
        verify(exactly = 0) { mailSender.send(any<SimpleMailMessage>()) }
    }

    @Test
    fun `should answer 404 for an unknown member, 409 for a wrong status and 400 for an empty reason`() {
        val token = adminToken(sectorAdminId)
        val active = newMember(MemberStatus.Active)
        val suspended = newMember(MemberStatus.Suspended)
        val pending = newMember(MemberStatus.PendingApproval)

        listOf(suspend(MemberId.generate(), token), reinstate(MemberId.generate(), token)).forEach { answer ->
            answer.andExpect {
                status { isNotFound() }
                jsonPath("$.error.code") { value("NOT_FOUND") }
            }
        }
        listOf(suspend(suspended.id, token), suspend(pending.id, token), reinstate(active.id, token)).forEach { answer ->
            answer.andExpect {
                status { isConflict() }
                jsonPath("$.error.code") { value("CONFLICT") }
            }
        }
        listOf("""{"reason":""}""", """{"reason":"   "}""", """{"reason":"${"a".repeat(501)}"}""", "{}").forEach { body ->
            suspend(active.id, token, body).andExpect {
                status { isBadRequest() }
                jsonPath("$.error.code") { value("VALIDATION_ERROR") }
            }
        }

        statusOf(active.id) shouldBe "active"
        verify(exactly = 0) { mailSender.send(any<SimpleMailMessage>()) }
    }

    @Test
    fun `should answer 502 and change nothing when the email cannot be sent`() {
        val active = newMember(MemberStatus.Active)
        val suspended = newMember(MemberStatus.Suspended)
        val before = listOf(rowOf(active.id), rowOf(suspended.id))
        every { mailSender.send(any<SimpleMailMessage>()) } throws MailAuthenticationException("refused")
        val token = adminToken(sectorAdminId)

        listOf(suspend(active.id, token), reinstate(suspended.id, token)).forEach { answer ->
            answer.andExpect {
                status { isBadGateway() }
                jsonPath("$.error.code") { value("EMAIL_NOT_SENT") }
            }
        }

        listOf(rowOf(active.id), rowOf(suspended.id)) shouldBe before
    }

    @Test
    fun `should leave a member suspended who changes their password at the same moment`() {
        val member = newMember(MemberStatus.Active)
        val memberToken = jwtService.generateAccessToken(member.id, "member")
        val adminToken = adminToken(sectorAdminId)
        val changeStarted = CountDownLatch(1)

        fun changePassword(currentPassword: String) =
            mockMvc.post("/api/v1/auth/change-password") {
                header("Authorization", "Bearer $memberToken")
                contentType = MediaType.APPLICATION_JSON
                content = """{"currentPassword":"$currentPassword","newPassword":"Changed789"}"""
            }
        // The first request on a route is slow to start, which would let the two miss each other
        changePassword("Wrong1234").andExpect { status { isUnauthorized() } }
        suspend(MemberId.generate(), adminToken).andExpect { status { isNotFound() } }

        val change =
            CompletableFuture.runAsync {
                changeStarted.countDown()
                changePassword(password)
            }
        changeStarted.await()
        // Lets the change read the member first. It then hashes for longer than this
        TimeUnit.MILLISECONDS.sleep(HEAD_START_MILLIS)
        suspend(member.id, adminToken).andExpect { status { isNoContent() } }
        change.get(30, TimeUnit.SECONDS)

        statusOf(member.id) shouldBe "suspended"
    }

    private fun suspend(
        memberId: MemberId,
        token: String?,
        body: String = """{"reason":"$reason"}""",
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/admin/members/${memberId.value}/suspend") {
            token?.let { header("Authorization", "Bearer $it") }
            contentType = MediaType.APPLICATION_JSON
            content = body
        }

    private fun reinstate(
        memberId: MemberId,
        token: String?,
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/admin/members/${memberId.value}/reinstate") {
            token?.let { header("Authorization", "Bearer $it") }
        }

    private fun login(member: Member): ResultActionsDsl =
        mockMvc.post("/api/v1/auth/member/login") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"email":"${member.email}","password":"$password"}"""
        }

    private fun adminToken(id: String) = jwtService.generateAccessToken(MemberId(UUID.fromString(id)), "admin")

    private fun adminToken(id: UUID) = jwtService.generateAccessToken(MemberId(id), "admin")

    private fun statusOf(id: MemberId): String? =
        jdbc.queryForObject("SELECT status::text FROM members WHERE id = ?", String::class.java, id.value)

    private fun rowOf(id: MemberId): Map<String, Any?> =
        jdbc.queryForMap("SELECT status::text AS status, password_hash, updated_at FROM members WHERE id = ?", id.value)

    private fun newMember(status: MemberStatus): Member {
        val email = Email.fromString("suspension-${UUID.randomUUID()}@example.com")
        val member =
            memberRepository.save(
                Member(
                    id = MemberId.generate(),
                    sectorId = SectorId(UUID.fromString(sectorId)),
                    email = email.value,
                    emailHash = email.hash(),
                    passwordHash = Password.hash(password),
                    mustChangePassword = false,
                    phoneHash = null,
                    pinHash = null,
                    phone = "+27821234567",
                    firstName = "Thandi",
                    surname = "Nkosi",
                    address = "1 Test Street",
                    registrationLocation = GeoPoint(-26.13, 27.98),
                    status = status,
                    createdAt = Instant.now(),
                    updatedAt = Instant.now(),
                ),
            )
        createdMembers.add(member.id.value)
        return member
    }

    private fun insertWard(): UUID {
        val id = UUID.randomUUID()
        jdbc.update("INSERT INTO wards (id, pod_id, name) VALUES (?, ?, ?)", id, podId, "Ward $id")
        createdWards.add(id)
        return id
    }

    private fun insertAdmin(
        role: String,
        sectorId: UUID? = null,
        wardId: UUID? = null,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO admins (id, sector_id, ward_id, email, password_hash, display_name, role) " +
                "VALUES (?, ?, ?, ?, 'unused', 'Other Admin', ?::admin_role)",
            id,
            sectorId,
            wardId,
            "$id@example.com",
            role,
        )
        createdAdmins.add(id)
        return id
    }

    private companion object {
        const val HEAD_START_MILLIS = 150L
    }
}
