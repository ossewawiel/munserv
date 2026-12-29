package com.munserv.verification.api

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Member
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.issues.api.CreateIssueRequest
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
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
import java.util.UUID

/**
 * Not @Transactional on purpose: the service transaction must commit so PostgreSQL sees the rows.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class VerificationSectorScopeTest {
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
    private val otherSectorUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440002")
    private val reporterId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val adminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440020")
    private val targets = mutableListOf<UUID>()
    private val createdIssues = mutableListOf<UUID>()

    private val adminToken get() = jwtService.generateAccessToken(MemberId(adminId), "admin")

    private fun memberToken(id: UUID) = jwtService.generateAccessToken(MemberId(id), "member")

    @AfterEach
    fun cleanUp() {
        createdIssues.forEach {
            jdbc.update("DELETE FROM messages WHERE related_entity_id = ?", it)
            jdbc.update("DELETE FROM issue_verifications WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issue_state_history WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issues WHERE id = ?", it)
        }
        createdIssues.clear()
        targets.forEach {
            jdbc.update("DELETE FROM messages WHERE recipient_id = ?", it)
            memberRepository.delete(MemberId(it))
        }
        targets.clear()
    }

    private fun newTarget(sector: UUID = sectorUuid): UUID {
        val id = UUID.randomUUID()
        memberRepository.save(
            Member(
                id = MemberId(id),
                sectorId = SectorId(sector),
                email = "verification-scope-$id@test.example.com",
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
        return id
    }

    private fun makeGroundAdmin(
        id: UUID,
        status: String = "active",
    ) {
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = ?::ground_admin_status, " +
                "ground_admin_since = now() WHERE id = ?",
            status,
            id,
        )
    }

    private fun newGroundAdmin(sector: UUID = sectorUuid): UUID = newTarget(sector).also { makeGroundAdmin(it) }

    private fun createFreshIssue(): UUID {
        val request =
            CreateIssueRequest(
                type = "pothole",
                sectorId = sectorUuid.toString(),
                latitude = -26.1350,
                longitude = 27.9800,
                description = "Test issue for verification sector scope",
            )
        val response =
            mockMvc
                .post("/api/v1/issues") {
                    header("Authorization", "Bearer ${memberToken(reporterId)}")
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(request)
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        val id = UUID.fromString(objectMapper.readTree(response.contentAsString).get("id").asString())
        createdIssues.add(id)
        return id
    }

    private fun requestVerification(
        issueId: UUID,
        assignTo: String? = null,
        message: String? = null,
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/issues/$issueId/request-verification") {
            header("Authorization", "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RequestVerificationRequest("existence", assignTo, message))
        }

    private fun requestedVerificationId(issueId: UUID): String {
        val response =
            requestVerification(issueId)
                .andExpect { status { isOk() } }
                .andReturn()
                .response
        return objectMapper.readTree(response.contentAsString).get("id").asString()
    }

    private fun verifyAs(
        groundAdminId: UUID,
        issueId: UUID,
        verificationId: String,
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/issues/$issueId/verify") {
            header("Authorization", "Bearer ${memberToken(groundAdminId)}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"verificationId":"$verificationId","result":"confirmed"}"""
        }

    private fun messageRecipients(issueId: UUID): List<UUID> =
        jdbc.queryForList("SELECT recipient_id FROM messages WHERE related_entity_id = ?", UUID::class.java, issueId).filterNotNull()

    private fun messageBodies(issueId: UUID): List<String> =
        jdbc.queryForList("SELECT body FROM messages WHERE related_entity_id = ?", String::class.java, issueId).filterNotNull()

    private fun snapshot(issueId: UUID) =
        Triple(
            jdbc.queryForList("SELECT status, verified_by, result FROM issue_verifications WHERE issue_id = ?", issueId),
            jdbc.queryForObject("SELECT state::text FROM issues WHERE id = ?", String::class.java, issueId),
            jdbc.queryForObject("SELECT count(*) FROM issue_state_history WHERE issue_id = ?", Int::class.java, issueId),
        )

    private fun assignee(case: String): String =
        when (case) {
            "other_sector" -> newGroundAdmin(otherSectorUuid).toString()
            "plain_member" -> newTarget().toString()
            "on_hold", "inactive" -> newTarget().also { makeGroundAdmin(it, case) }.toString()
            "unknown_id" -> UUID.randomUUID().toString()
            else -> case
        }

    @ParameterizedTest
    @ValueSource(strings = ["other_sector", "plain_member", "on_hold", "inactive", "unknown_id", "not-a-uuid"])
    fun `should answer 400 and create nothing when assignTo is not an active ground admin of the sector`(case: String) {
        val issueId = createFreshIssue()

        requestVerification(issueId, assignTo = assignee(case), message = "Please look").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
            jsonPath("$.error.message") { value("assignTo must be an active ground admin in the issue's sector") }
        }

        snapshot(issueId).first shouldBe emptyList<Map<String, Any>>()
        messageRecipients(issueId) shouldBe emptyList()
    }

    @Test
    fun `should message only the assignee when the assignee is an active ground admin of the sector`() {
        val assigned = newGroundAdmin()
        newGroundAdmin()
        val issueId = createFreshIssue()

        requestVerification(issueId, assignTo = assigned.toString()).andExpect { status { isOk() } }

        messageRecipients(issueId) shouldBe listOf(assigned)
    }

    @Test
    fun `should answer 403 and change nothing when a ground admin of another sector answers`() {
        val outsider = newGroundAdmin(otherSectorUuid)
        val issueId = createFreshIssue()
        val verificationId = requestedVerificationId(issueId)
        val before = snapshot(issueId)

        verifyAs(outsider, issueId, verificationId).andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }

        snapshot(issueId) shouldBe before
    }

    @Test
    fun `should answer 200 when a ground admin of the sector answers`() {
        val groundAdmin = newGroundAdmin()
        val issueId = createFreshIssue()
        val verificationId = requestedVerificationId(issueId)

        verifyAs(groundAdmin, issueId, verificationId).andExpect { status { isOk() } }
    }

    @Test
    fun `should answer 403 and change nothing when an administrator of the area answers`() {
        newGroundAdmin()
        val sectorChiefId = UUID.fromString("550e8400-e29b-41d4-a716-446655440021")
        val podChiefId = UUID.fromString("550e8400-e29b-41d4-a716-446655440031")

        listOf(adminId, sectorChiefId, podChiefId).forEach { administratorId ->
            val issueId = createFreshIssue()
            val verificationId = requestedVerificationId(issueId)
            val before = snapshot(issueId)

            mockMvc
                .post("/api/v1/issues/$issueId/verify") {
                    header("Authorization", "Bearer ${jwtService.generateAccessToken(MemberId(administratorId), "admin")}")
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"verificationId":"$verificationId","result":"confirmed"}"""
                }.andExpect {
                    status { isForbidden() }
                    jsonPath("$.error.message") { value("Not an active Ground Admin") }
                }

            snapshot(issueId) shouldBe before
            before.first.single()["status"].toString() shouldBe "pending"
        }
    }

    @Test
    fun `should answer 403 and change nothing when a plain member answers`() {
        newGroundAdmin()
        val plainMember = newTarget()
        val issueId = createFreshIssue()
        val verificationId = requestedVerificationId(issueId)
        val before = snapshot(issueId)

        verifyAs(plainMember, issueId, verificationId).andExpect {
            status { isForbidden() }
            jsonPath("$.error.message") { value("Not an active Ground Admin") }
        }

        snapshot(issueId) shouldBe before
    }

    @Test
    fun `should answer 404 when the verification does not exist`() {
        val groundAdmin = newGroundAdmin()
        val issueId = createFreshIssue()

        verifyAs(groundAdmin, issueId, UUID.randomUUID().toString()).andExpect {
            status { isNotFound() }
            jsonPath("$.error.message") { value("Verification not found") }
        }
    }

    @Test
    fun `should put the admin's text in every message when the request is unassigned`() {
        newGroundAdmin()
        newGroundAdmin()
        val issueId = createFreshIssue()

        requestVerification(issueId, message = "The gate code is 1234").andExpect { status { isOk() } }

        val bodies = messageBodies(issueId)
        (bodies.size >= 2) shouldBe true
        bodies.forEach { it shouldEndWith "\n\nMessage from your administrator: The gate code is 1234" }
    }

    @Test
    fun `should put the admin's text in the message when the request is assigned`() {
        val assigned = newGroundAdmin()
        val issueId = createFreshIssue()

        requestVerification(issueId, assignTo = assigned.toString(), message = "The gate code is 1234")
            .andExpect { status { isOk() } }

        val bodies = messageBodies(issueId)
        bodies.size shouldBe 1
        bodies.single() shouldEndWith "\n\nMessage from your administrator: The gate code is 1234"
    }
}
