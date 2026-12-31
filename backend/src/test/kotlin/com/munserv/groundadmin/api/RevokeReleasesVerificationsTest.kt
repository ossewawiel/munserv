package com.munserv.groundadmin.api

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Member
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import java.time.Instant
import java.util.UUID

/** Not @Transactional on purpose: the revoke must commit before the next request reads the verifications. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class RevokeReleasesVerificationsTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var memberRepository: MemberRepository

    private val sectorUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val plainMemberId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val sectorAdminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440020")

    private val targets = mutableListOf<UUID>()
    private val createdIssues = mutableListOf<UUID>()
    private lateinit var startedAt: Instant

    @BeforeEach
    fun markStart() {
        startedAt = Instant.now()
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM messages WHERE created_at >= ?", java.sql.Timestamp.from(startedAt))
        createdIssues.forEach {
            jdbc.update("DELETE FROM issue_verifications WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issue_state_history WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issue_photos WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issues WHERE id = ?", it)
        }
        createdIssues.clear()
        targets.forEach { id ->
            jdbc.update("DELETE FROM messages WHERE recipient_id = ?", id)
            memberRepository.delete(MemberId(id))
        }
        targets.clear()
    }

    private fun memberToken(id: UUID) = jwtService.generateAccessToken(MemberId(id), "member")

    private fun adminToken() = jwtService.generateAccessToken(MemberId(sectorAdminId), "admin")

    private fun newGroundAdmin(): UUID {
        val id = UUID.randomUUID()
        memberRepository.save(
            Member(
                id = MemberId(id),
                sectorId = SectorId(sectorUuid),
                email = "ga-revoke-$id@test.example.com",
                emailHash = "hash-$id",
                passwordHash = null,
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Target",
                surname = "Member",
                address = "1 Test Street",
                registrationLocation = GeoPoint(27.9833, -26.1367),
            ),
        )
        targets.add(id)
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active'::ground_admin_status, " +
                "ground_admin_since = now() WHERE id = ?",
            id,
        )
        return id
    }

    private fun post(
        path: String,
        token: String,
        body: String,
    ): ResultActionsDsl =
        mockMvc.post(path) {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content = body
        }

    private fun newIssue(): UUID {
        val created =
            post(
                "/api/v1/issues",
                memberToken(plainMemberId),
                """{"type":"pothole","sectorId":"$sectorUuid","latitude":-26.1350,"longitude":27.9800,"description":"verify me"}""",
            ).andExpect { status { isCreated() } }
                .andReturn()
        val issueId = UUID.fromString(objectMapper.readTree(created.response.contentAsString).get("id").asString())
        createdIssues.add(issueId)
        return issueId
    }

    private fun requestVerification(
        issueId: UUID,
        assignTo: UUID? = null,
    ): ResultActionsDsl {
        val assignee = assignTo?.let { ""","assignTo":"$it"""" }.orEmpty()
        return post("/api/v1/issues/$issueId/request-verification", adminToken(), """{"type":"existence"$assignee}""")
    }

    private fun issueAssignedTo(assignTo: UUID?): UUID {
        val issueId = newIssue()
        requestVerification(issueId, assignTo).andExpect { status { isOk() } }
        return issueId
    }

    private fun revoke(
        memberId: UUID,
        token: String,
    ): ResultActionsDsl = post("/api/v1/members/$memberId/ground-admin/revoke", token, """{"reason":"moved away"}""")

    private fun verificationRows(issueId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList("SELECT * FROM issue_verifications WHERE issue_id = ? ORDER BY id", issueId)

    private fun statusesOf(issueId: UUID): List<String> = verificationRows(issueId).map { it.getValue("status").toString() }.sorted()

    private fun memberRow(id: UUID): Map<String, Any?> =
        jdbc.queryForMap(
            "SELECT is_ground_admin, ground_admin_status::text AS s, ground_admin_since, updated_at FROM members WHERE id = ?",
            id,
        )

    @Test
    fun `should expire the member's assigned verifications and accept a new request when the role is revoked`() {
        val target = newGroundAdmin()
        val issues = listOf(issueAssignedTo(target), issueAssignedTo(target))

        revoke(target, adminToken()).andExpect { status { isOk() } }

        issues.forEach {
            requestVerification(it).andExpect { status { isOk() } }
            statusesOf(it) shouldBe listOf("expired", "pending")
        }
    }

    @Test
    fun `should leave other verifications pending when a ground admin is revoked`() {
        val target = newGroundAdmin()
        val other = newGroundAdmin()
        val unassigned = issueAssignedTo(null)
        val assignedToOther = issueAssignedTo(other)
        val completed = issueAssignedTo(target)
        val verificationId = verificationRows(completed).single().getValue("id")
        post(
            "/api/v1/issues/$completed/verify",
            memberToken(target),
            """{"verificationId":"$verificationId","result":"confirmed"}""",
        ).andExpect { status { isOk() } }

        revoke(target, adminToken()).andExpect { status { isOk() } }

        statusesOf(unassigned) shouldBe listOf("pending")
        statusesOf(assignedToOther) shouldBe listOf("pending")
        statusesOf(completed) shouldBe listOf("completed")
    }

    @Test
    fun `should leave the verification pending when the revoke is refused`() {
        val target = newGroundAdmin()
        val issueId = issueAssignedTo(target)
        val before = memberRow(target) to verificationRows(issueId)

        revoke(target, memberToken(plainMemberId)).andExpect { status { isForbidden() } }

        (memberRow(target) to verificationRows(issueId)) shouldBe before
        statusesOf(issueId) shouldBe listOf("pending")
    }
}
