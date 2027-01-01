package com.munserv.members.api

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Member
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.groundadmin.domain.GroundAdminApplication
import com.munserv.groundadmin.repository.GroundAdminApplicationRepository
import com.munserv.shared.config.TestEmailConfig
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.clearMocks
import io.mockk.every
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
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Not @Transactional on purpose: AC4 proves the rollback and AC5 needs two real transactions.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
class SuspendedGroundAdminTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var applicationRepository: GroundAdminApplicationRepository

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var mailSender: JavaMailSender

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    private val sectorUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val plainMemberId = MemberId(UUID.fromString("550e8400-e29b-41d4-a716-446655440010"))
    private val sectorAdminId = MemberId(UUID.fromString("550e8400-e29b-41d4-a716-446655440020"))
    private val suspensionNote = "You are also no longer a ground admin."

    private val createdMembers = mutableListOf<MemberId>()
    private val createdIssues = mutableListOf<UUID>()
    private val sentMail = mutableListOf<SimpleMailMessage>()
    private lateinit var startedAt: Instant

    @BeforeEach
    fun setUp() {
        startedAt = Instant.now()
        sentMail.clear()
        clearMocks(mailSender)
        every { mailSender.send(any<SimpleMailMessage>()) } answers { sentMail.add(firstArg()) }
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM messages WHERE created_at >= ?", Timestamp.from(startedAt))
        createdIssues.forEach {
            jdbc.update("DELETE FROM issue_verifications WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issue_state_history WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issues WHERE id = ?", it)
        }
        createdMembers.forEach { memberRepository.delete(it) }
        createdIssues.clear()
        createdMembers.clear()
    }

    @Test
    fun `should end the role of an active ground admin as a revocation does`() {
        assertSuspensionEndsRoleAsRevocationDoes("active")
    }

    @Test
    fun `should end the role of a ground admin on hold as a revocation does`() {
        assertSuspensionEndsRoleAsRevocationDoes("on_hold")
    }

    @Test
    fun `should say in the email that the person is no longer a ground admin`() {
        val groundAdmin = newGroundAdmin()
        val plain = newMember()

        suspend(groundAdmin).andExpect { status { isNoContent() } }
        suspend(plain).andExpect { status { isNoContent() } }

        suspensionMailTo(groundAdmin) shouldContain suspensionNote
        suspensionMailTo(plain) shouldNotContain suspensionNote
    }

    @Test
    fun `should withdraw the application and the invitation, also after a reinstatement`() {
        val applicant = newMember()
        val invited = newMember()
        val groundAdmin = newGroundAdmin()
        val application = newApplication(applicant)
        val invitation = newInvitation(invited)
        listOf(applicant, invited, groundAdmin).forEach {
            suspend(it).andExpect { status { isNoContent() } }
            reinstate(it).andExpect { status { isNoContent() } }
        }

        approve(applicant, application).andExpect { status { isConflict() } }
        accept(invited, invitation).andExpect { status { isConflict() } }

        listOf(application, invitation).map { applicationStatus(it) } shouldBe listOf("withdrawn", "withdrawn")
        listOf(applicant, invited).forEach { roleOf(it)["is_ground_admin"] shouldBe false }
        roleOf(groundAdmin)["role_status"] shouldBe "inactive"
    }

    @Test
    fun `should change nothing when the email cannot be sent`() {
        val groundAdmin = newGroundAdmin()
        val verified = issueAssignedTo(groundAdmin)
        val applicant = newMember()
        val application = newApplication(applicant)

        fun snapshot() =
            listOf(
                rowOf(groundAdmin),
                rowOf(applicant),
                verificationStatuses(verified),
                applicationStatus(application),
                messagesOf(groundAdmin),
                messagesOf(applicant),
            )
        val before = snapshot()
        every { mailSender.send(any<SimpleMailMessage>()) } throws MailAuthenticationException("refused")

        listOf(groundAdmin, applicant).forEach { suspend(it).andExpect { status { isBadGateway() } } }

        snapshot() shouldBe before
    }

    @Test
    fun `should not promote a member who is suspended while the application is approved`() {
        val member = newMember()
        val application = newApplication(member)

        assertPromotionWaitsForSuspension(member, application) { approve(member, application) }
    }

    @Test
    fun `should not promote a member who is suspended while the invitation is accepted`() {
        val member = newMember()
        val invitation = newInvitation(member)

        assertPromotionWaitsForSuspension(member, invitation) { accept(member, invitation) }
    }

    @Test
    fun `should refuse to invite a suspended member and store and send nothing`() {
        val member = newMember()
        suspend(member).andExpect { status { isNoContent() } }
        val before = storedFor(member)

        invite(member).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("CONFLICT") }
            jsonPath("$.error.message") { value("Member is not active") }
        }

        storedFor(member) shouldBe before
    }

    @Test
    fun `should store nothing when a member applies while a suspension is under way`() {
        val member = newMember()

        assertNothingStoredDuringSuspension(member) { apply(member) }
    }

    @Test
    fun `should store nothing when a member is invited while a suspension is under way`() {
        val member = newMember()

        assertNothingStoredDuringSuspension(member) { invite(member) }
    }

    @Test
    fun `should keep the role inactive when it is set to active while the role is ending`() {
        assertRoleStaysEnded(from = "on_hold", to = "active")
    }

    @Test
    fun `should keep the role inactive when it is set to on hold while the role is ending`() {
        assertRoleStaysEnded(from = "active", to = "on_hold")
    }

    private fun assertSuspensionEndsRoleAsRevocationDoes(roleStatus: String) {
        val suspended = newGroundAdmin()
        val revoked = newGroundAdmin()
        val issues = listOf(suspended, revoked).map { issueAssignedTo(it) }
        listOf(suspended, revoked).forEach {
            setRoleStatus(it, roleStatus)
        }

        suspend(suspended).andExpect { status { isNoContent() } }
        post("/api/v1/members/${revoked.value}/ground-admin/revoke", adminToken(), """{"reason":"moved away"}""")
            .andExpect { status { isOk() } }

        roleOf(suspended) shouldBe roleOf(revoked)
        roleOf(suspended)["role_status"] shouldBe "inactive"
        issues.map { verificationStatuses(it) } shouldBe listOf(listOf("expired"), listOf("expired"))
        val expected = listOf("ground_admin_revocation" to "Ground Admin Status Revoked")
        messagesOf(suspended) shouldBe expected
        messagesOf(revoked) shouldBe expected
    }

    private fun assertPromotionWaitsForSuspension(
        member: MemberId,
        application: GroundAdminApplication,
        promote: () -> ResultActionsDsl,
    ) {
        assertCallWaitsForMember(member, promote) {
            applicationRepository.save(application.withdraw())
            setSuspended(member)
        }

        rowOf(member)["status"] shouldBe "suspended"
        roleOf(member)["is_ground_admin"] shouldBe false
    }

    private fun assertNothingStoredDuringSuspension(
        member: MemberId,
        call: () -> ResultActionsDsl,
    ) {
        val before = storedFor(member)

        assertCallWaitsForMember(member, call) { setSuspended(member) }

        storedFor(member) shouldBe before
    }

    private fun assertRoleStaysEnded(
        from: String,
        to: String,
    ) {
        val groundAdmin = newGroundAdmin()
        setRoleStatus(groundAdmin, from)

        assertCallWaitsForMember(groundAdmin, { updateRole(groundAdmin, to) }) { setRoleStatus(groundAdmin, "inactive") }

        roleOf(groundAdmin)["role_status"] shouldBe "inactive"
    }

    /** Holds the member's row as a suspension does, lets the call run into it, and expects a 409 after the commit. */
    private fun assertCallWaitsForMember(
        member: MemberId,
        call: () -> ResultActionsDsl,
        change: () -> Unit,
    ) {
        val waiting =
            requireNotNull(
                TransactionTemplate(transactionManager).execute {
                    jdbc.queryForList("SELECT id FROM members WHERE id = ? FOR UPDATE", member.value)
                    val running = CompletableFuture.supplyAsync { call() }
                    awaitBlockedTransaction()
                    change()
                    running
                },
            )

        waiting.get(WAIT_SECONDS, TimeUnit.SECONDS).andExpect { status { isConflict() } }
    }

    private fun setSuspended(id: MemberId) {
        jdbc.update("UPDATE members SET status = 'suspended' WHERE id = ?", id.value)
    }

    private fun setRoleStatus(
        id: MemberId,
        roleStatus: String,
    ) {
        jdbc.update("UPDATE members SET ground_admin_status = ?::ground_admin_status WHERE id = ?", roleStatus, id.value)
    }

    /** The applications of the member, and every message: an application notifies the admins. */
    private fun storedFor(id: MemberId): List<Int?> =
        listOf(
            jdbc.queryForObject("SELECT count(*) FROM ground_admin_applications WHERE member_id = ?", Int::class.java, id.value),
            jdbc.queryForObject("SELECT count(*) FROM messages", Int::class.java),
        )

    private fun awaitBlockedTransaction() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Int::class.java) == 0) {
            check(System.nanoTime() < deadline) { "The call never waited for the member's row" }
            TimeUnit.MILLISECONDS.sleep(POLL_MILLIS)
        }
    }

    private fun post(
        path: String,
        token: String,
        body: String = "",
    ): ResultActionsDsl =
        mockMvc.post(path) {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content = body
        }

    private fun adminToken() = jwtService.generateAccessToken(sectorAdminId, "admin")

    private fun memberToken(id: MemberId) = jwtService.generateAccessToken(id, "member")

    private fun suspend(id: MemberId) = post("/api/v1/admin/members/${id.value}/suspend", adminToken(), """{"reason":"Posted insults"}""")

    private fun reinstate(id: MemberId) = post("/api/v1/admin/members/${id.value}/reinstate", adminToken())

    private fun approve(
        id: MemberId,
        application: GroundAdminApplication,
    ) = post("/api/v1/members/${id.value}/ground-admin/approve", adminToken(), """{"applicationId":"${application.id.value}"}""")

    private fun apply(id: MemberId) = post("/api/v1/members/me/ground-admin/apply", memberToken(id))

    private fun invite(id: MemberId) = post("/api/v1/members/${id.value}/ground-admin/invite", adminToken(), """{"message":"Join us"}""")

    private fun updateRole(
        id: MemberId,
        roleStatus: String,
    ): ResultActionsDsl =
        mockMvc.patch("/api/v1/members/${id.value}/ground-admin/status") {
            header("Authorization", "Bearer ${adminToken()}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"status":"$roleStatus"}"""
        }

    private fun accept(
        id: MemberId,
        invitation: GroundAdminApplication,
    ) = post("/api/v1/members/me/ground-admin/accept", memberToken(id), """{"applicationId":"${invitation.id.value}"}""")

    private fun newApplication(id: MemberId) =
        applicationRepository.save(GroundAdminApplication.createApplication(id, SectorId(sectorUuid)))

    private fun newInvitation(id: MemberId) =
        applicationRepository.save(GroundAdminApplication.createInvitation(id, SectorId(sectorUuid), sectorAdminId))

    private fun newMember(): MemberId {
        val id = MemberId.generate()
        memberRepository.save(
            Member(
                id = id,
                sectorId = SectorId(sectorUuid),
                email = emailOf(id),
                emailHash = "hash-${id.value}",
                passwordHash = null,
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Thandi",
                surname = "Nkosi",
                address = "1 Test Street",
                registrationLocation = GeoPoint(-26.13, 27.98),
            ),
        )
        jdbc.update("UPDATE members SET status = 'active' WHERE id = ?", id.value)
        createdMembers.add(id)
        return id
    }

    private fun newGroundAdmin(): MemberId {
        val id = newMember()
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active'::ground_admin_status, " +
                "ground_admin_since = now() WHERE id = ?",
            id.value,
        )
        return id
    }

    private fun issueAssignedTo(assignee: MemberId): UUID {
        val created =
            post(
                "/api/v1/issues",
                memberToken(plainMemberId),
                """{"type":"pothole","sectorId":"$sectorUuid","latitude":-26.1350,"longitude":27.9800,"description":"verify me"}""",
            ).andExpect { status { isCreated() } }
                .andReturn()
        val issueId = UUID.fromString(objectMapper.readTree(created.response.contentAsString).get("id").asString())
        createdIssues.add(issueId)
        post(
            "/api/v1/issues/$issueId/request-verification",
            adminToken(),
            """{"type":"existence","assignTo":"${assignee.value}"}""",
        ).andExpect { status { isOk() } }
        return issueId
    }

    private fun emailOf(id: MemberId) = "suspended-ga-${id.value}@example.com"

    private fun suspensionMailTo(id: MemberId): String =
        requireNotNull(sentMail.single { requireNotNull(it.subject).contains(emailOf(id)) }.text)

    private fun rowOf(id: MemberId): Map<String, Any?> =
        jdbc.queryForMap(
            "SELECT status::text AS status, is_ground_admin, ground_admin_status::text AS role_status, updated_at " +
                "FROM members WHERE id = ?",
            id.value,
        )

    private fun roleOf(id: MemberId): Map<String, Any?> = rowOf(id).filterKeys { it == "is_ground_admin" || it == "role_status" }

    private fun verificationStatuses(issueId: UUID): List<String> =
        jdbc.queryForList("SELECT status::text FROM issue_verifications WHERE issue_id = ?", String::class.java, issueId).filterNotNull()

    private fun applicationStatus(application: GroundAdminApplication): String =
        requireNotNull(applicationRepository.findById(application.id)).status.name.lowercase()

    /** The messages about the role; the request for a verification is not one of them. */
    private fun messagesOf(id: MemberId): List<Pair<String, String>> =
        jdbc
            .queryForList("SELECT type::text AS type, title FROM messages WHERE recipient_id = ?", id.value)
            .map { it.getValue("type").toString() to it.getValue("title").toString() }
            .filter { it.first.startsWith("ground_admin") }

    private companion object {
        const val WAIT_SECONDS = 30L
        const val POLL_MILLIS = 20L
    }
}
