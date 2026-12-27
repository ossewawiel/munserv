package com.munserv.verification.api

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.issues.api.CreateIssueRequest
import com.munserv.shared.types.MemberId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * Not @Transactional on purpose: the service transaction must commit so PostgreSQL checks the history row.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class VerificationHistoryTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private val groundAdminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val adminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440020")
    private val createdIssues = mutableListOf<UUID>()

    private val adminToken get() = jwtService.generateAccessToken(MemberId(adminId), "admin")

    /** The token of seed member 0010, who is a plain member until [makeGroundAdmin] is called. */
    private val memberToken get() = jwtService.generateAccessToken(MemberId(groundAdminId), "member")

    private fun makeGroundAdmin() {
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active'::ground_admin_status WHERE id = ?",
            groundAdminId,
        )
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM messages WHERE recipient_id = ?", groundAdminId)
        createdIssues.forEach { jdbc.update("DELETE FROM issue_verifications WHERE issue_id = ?", it) }
        createdIssues.clear()
        jdbc.update("UPDATE members SET is_ground_admin = false, ground_admin_status = NULL WHERE id = ?", groundAdminId)
    }

    private fun createFreshIssue(): UUID {
        val request =
            CreateIssueRequest(
                type = "pothole",
                sectorId = "550e8400-e29b-41d4-a716-446655440001",
                latitude = -26.1350,
                longitude = 27.9800,
                description = "Test issue for verification history",
            )
        val response =
            mockMvc
                .post("/api/v1/issues") {
                    header("Authorization", "Bearer $memberToken")
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(request)
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        val id = UUID.fromString(objectMapper.readTree(response.contentAsString).get("id").asString())
        createdIssues.add(id)
        return id
    }

    private fun moveTo(
        issueId: UUID,
        state: String,
    ) {
        mockMvc
            .patch("/api/v1/issues/$issueId/state") {
                header("Authorization", "Bearer $adminToken")
                contentType = MediaType.APPLICATION_JSON
                content = """{"state":"$state"}"""
            }.andExpect { status { isOk() } }
    }

    private fun requestVerification(
        issueId: UUID,
        type: String,
    ): String {
        val response =
            mockMvc
                .post("/api/v1/issues/$issueId/request-verification") {
                    header("Authorization", "Bearer $adminToken")
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"type":"$type"}"""
                }.andExpect { status { isOk() } }
                .andReturn()
                .response
        return objectMapper.readTree(response.contentAsString).get("id").asString()
    }

    /** A fresh issue in the state the verification type asks for, with a pending verification on it. */
    private fun issueAwaiting(type: String): Pair<UUID, String> {
        val issueId = createFreshIssue()
        if (type == "fix") {
            listOf("confirmed", "in_progress", "fixed").forEach { moveTo(issueId, it) }
        }
        return issueId to requestVerification(issueId, type)
    }

    private fun answer(
        issueId: UUID,
        verificationId: String,
        result: String,
    ): ResultActionsDsl {
        val reason = if (result == "cannot_verify") ""","reason":"busy"""" else ""
        return mockMvc.post("/api/v1/issues/$issueId/verify") {
            header("Authorization", "Bearer $memberToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"verificationId":"$verificationId","result":"$result"$reason}"""
        }
    }

    private fun stateOf(issueId: UUID): String? =
        jdbc.queryForObject("SELECT state::text FROM issues WHERE id = ?", String::class.java, issueId)

    private fun historyRows(issueId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList(
            "SELECT state::text AS state, changed_by, changed_by_member_id, changed_by_grant_id " +
                "FROM issue_state_history WHERE issue_id = ? ORDER BY changed_at",
            issueId,
        )

    private fun verificationRows(issueId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList(
            "SELECT id, status::text AS status, responded_at FROM issue_verifications WHERE issue_id = ? ORDER BY id",
            issueId,
        )

    private fun historyOfDetail(issueId: UUID): String {
        val response =
            mockMvc
                .get("/api/v1/issues/$issueId") {
                    header("Authorization", "Bearer $adminToken")
                }.andExpect { status { isOk() } }
                .andReturn()
                .response
        return objectMapper.readTree(response.contentAsString).get("stateHistory").toString()
    }

    @ParameterizedTest
    @CsvSource("existence,confirmed,confirmed", "existence,not_found,rejected", "fix,not_fixed,reopened")
    fun `should write one history row naming the ground admin when an outcome changes the state`(
        type: String,
        result: String,
        newState: String,
    ) {
        makeGroundAdmin()
        val (issueId, verificationId) = issueAwaiting(type)
        val before = historyRows(issueId)

        answer(issueId, verificationId, result).andExpect { status { isOk() } }

        stateOf(issueId) shouldBe newState
        val after = historyRows(issueId)
        after.dropLast(1) shouldBe before
        after.last() shouldBe
            mapOf(
                "state" to newState,
                "changed_by" to null,
                "changed_by_member_id" to groundAdminId,
                "changed_by_grant_id" to null,
            )
        objectMapper.readTree(historyOfDetail(issueId)).size() shouldBe after.size
    }

    @ParameterizedTest
    @CsvSource("existence,cannot_verify", "fix,confirmed")
    fun `should write no history row when the outcome does not change the state`(
        type: String,
        result: String,
    ) {
        makeGroundAdmin()
        val (issueId, verificationId) = issueAwaiting(type)
        val state = stateOf(issueId)
        val history = historyRows(issueId)

        answer(issueId, verificationId, result).andExpect { status { isOk() } }

        stateOf(issueId) shouldBe state
        historyRows(issueId) shouldBe history
    }

    @Test
    fun `should keep the answer and leave the state when the issue has moved on`() {
        makeGroundAdmin()
        val (issueId, verificationId) = issueAwaiting("existence")
        moveTo(issueId, "rejected")
        val history = historyRows(issueId)

        answer(issueId, verificationId, "confirmed").andExpect { status { isOk() } }

        stateOf(issueId) shouldBe "rejected"
        verificationRows(issueId).single()["status"] shouldBe "completed"
        historyRows(issueId) shouldBe history
    }

    @Test
    fun `should write nothing when the answer is refused`() {
        val (issueId, verificationId) = issueAwaiting("existence")
        val untouched = Triple(stateOf(issueId), historyRows(issueId), verificationRows(issueId))

        answer(issueId, verificationId, "confirmed").andExpect { status { isForbidden() } }

        Triple(stateOf(issueId), historyRows(issueId), verificationRows(issueId)) shouldBe untouched

        makeGroundAdmin()
        answer(issueId, verificationId, "cannot_verify").andExpect { status { isOk() } }
        val answered = Triple(stateOf(issueId), historyRows(issueId), verificationRows(issueId))

        answer(issueId, verificationId, "confirmed").andExpect { status { isConflict() } }

        Triple(stateOf(issueId), historyRows(issueId), verificationRows(issueId)) shouldBe answered
    }

    @Test
    fun `should not show the ground admin's id in the issue detail`() {
        makeGroundAdmin()
        val (issueId, verificationId) = issueAwaiting("existence")

        answer(issueId, verificationId, "confirmed").andExpect { status { isOk() } }

        historyOfDetail(issueId) shouldNotContain groundAdminId.toString()
    }
}
