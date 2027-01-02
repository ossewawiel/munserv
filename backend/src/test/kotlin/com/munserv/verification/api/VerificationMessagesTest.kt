package com.munserv.verification.api

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.issues.api.CreateIssueRequest
import com.munserv.shared.types.MemberId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Not @Transactional on purpose: the service transactions must commit, and two of them must be able to meet.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class VerificationMessagesTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    private val sectorId = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val reporterId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val adminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440020")
    private val chiefId = UUID.fromString("550e8400-e29b-41d4-a716-446655440021")

    private val answererId = UUID.randomUUID()
    private val otherId = UUID.randomUUID()
    private val createdIssues = mutableListOf<UUID>()

    private fun memberToken(id: UUID) = jwtService.generateAccessToken(MemberId(id), "member")

    private fun adminToken(id: UUID) = jwtService.generateAccessToken(MemberId(id), "admin")

    @BeforeEach
    fun addGroundAdmins() {
        listOf(answererId, otherId).forEach { id ->
            jdbc.update(
                "INSERT INTO members (id, sector_id, email, email_hash, must_change_password, phone, first_name, surname, " +
                    "address, registration_location, status, is_ground_admin, ground_admin_status, ground_admin_since) " +
                    "VALUES (?, ?, ?, ?, false, '+27821234567', 'Check', 'Admin', '1 Test Street', " +
                    "ST_SetSRID(ST_MakePoint(27.98, -26.13), 4326)::geography, 'active', true, 'active', now())",
                id,
                sectorId,
                "$id@example.com",
                "hash-$id",
            )
        }
    }

    @AfterEach
    fun cleanUp() {
        listOf(answererId, otherId).forEach { jdbc.update("DELETE FROM messages WHERE recipient_id = ?", it) }
        createdIssues.forEach {
            jdbc.update("DELETE FROM messages WHERE related_entity_id = ?", it)
            jdbc.update("DELETE FROM issue_verifications WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issue_state_history WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issues WHERE id = ?", it)
        }
        createdIssues.clear()
        listOf(answererId, otherId).forEach { jdbc.update("DELETE FROM members WHERE id = ?", it) }
    }

    @ParameterizedTest
    @CsvSource(
        "existence, confirmed",
        "existence, not_found",
        "existence, cannot_verify",
        "fix, confirmed",
        "fix, not_fixed",
        "fix, cannot_verify",
    )
    fun `should close the answerer's message with the outcome and dismiss the others`(
        type: String,
        result: String,
    ) {
        val (issueId, verificationId) = issueAwaiting(type)

        answer(issueId, verificationId, result).andExpect { status { isOk() } }

        messageAbout(answererId, issueId).let {
            it.get("status").asString() shouldBe "actioned"
            it.get("actionResult").asString() shouldBe result
        }
        messageAbout(otherId, issueId).let {
            it.get("status").asString() shouldBe "dismissed"
            it.hasNonNull("actionResult") shouldBe false
        }
    }

    @Test
    fun `should lower the unread count of a ground admin who did not answer`() {
        val (issueId, verificationId) = issueAwaiting("existence")
        unreadCount(otherId) shouldBe 1

        answer(issueId, verificationId, "confirmed").andExpect { status { isOk() } }

        unreadCount(otherId) shouldBe 0
    }

    @Test
    fun `should change no message when the answer is refused`() {
        val (issueId, verificationId) = issueAwaiting("existence")
        val before = messageRows(issueId)

        answer(issueId, verificationId, "confirmed", reporterId).andExpect { status { isForbidden() } }
        messageRows(issueId) shouldBe before

        answer(issueId, verificationId, "confirmed").andExpect { status { isOk() } }
        val answered = messageRows(issueId)
        answer(issueId, verificationId, "not_found", otherId).andExpect { status { isConflict() } }
        messageRows(issueId) shouldBe answered
    }

    @Test
    fun `should leave the message of another verification open`() {
        val (issueId, _) = issueAwaiting("existence")
        // The issue moves on without an override, so the first verification stays pending
        listOf("confirmed", "in_progress", "fixed").forEach { moveTo(issueId, it) }
        val fixVerificationId = requestVerification(issueId, "fix")

        answer(issueId, fixVerificationId, "confirmed").andExpect { status { isOk() } }

        messageAbout(answererId, issueId, "verify_new_issue").get("status").asString() shouldBe "unread"
        messageAbout(otherId, issueId, "verify_new_issue").get("status").asString() shouldBe "unread"
        messageAbout(answererId, issueId, "verify_fix").get("status").asString() shouldBe "actioned"
    }

    @Test
    fun `should dismiss the messages when the verification expires through an override`() {
        val (issueId, _) = issueAwaiting("existence")

        override(issueId).andExpect { status { isOk() } }

        listOf(answererId, otherId).forEach {
            messageAbout(it, issueId).get("status").asString() shouldBe "dismissed"
        }
    }

    @Test
    fun `should dismiss the messages when the verification expires through a revocation`() {
        val (issueId, _) = issueAwaiting("existence", assignTo = answererId)

        revoke(answererId).andExpect { status { isOk() } }

        messageAbout(answererId, issueId).get("status").asString() shouldBe "dismissed"
    }

    @ParameterizedTest
    @CsvSource("existence, confirm", "existence, cannot_verify", "fix, confirm", "fix, cannot_verify")
    fun `should answer 400 and change nothing when a check is answered on its message`(
        type: String,
        action: String,
    ) {
        val (issueId, verificationId) = issueAwaiting(type)
        val messageId = messageAbout(answererId, issueId).get("id").asString()
        val before = messageRows(issueId) to verificationRow(verificationId)

        mockMvc
            .post("/api/v1/messages/$messageId/action") {
                header("Authorization", "Bearer ${memberToken(answererId)}")
                contentType = MediaType.APPLICATION_JSON
                content = """{"action":"$action"}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.error.code") { value("VALIDATION_ERROR") }
            }

        (messageRows(issueId) to verificationRow(verificationId)) shouldBe before
    }

    @ParameterizedTest
    @ValueSource(strings = ["revoke", "override"])
    fun `should keep an accepted answer when the verification expires at that moment`(expiry: String) {
        val (issueId, verificationId) = issueAwaiting("existence", assignTo = answererId)

        val response =
            whileRowIsHeld(verificationId, { completeByHand(verificationId) }) {
                if (expiry == "revoke") revoke(answererId) else override(issueId)
            }

        response shouldBe 200
        verificationRow(verificationId)["status"] shouldBe "completed"
    }

    @Test
    fun `should refuse an answer when the verification expires at that moment`() {
        val (issueId, verificationId) = issueAwaiting("existence")
        val expire = { jdbc.update("UPDATE issue_verifications SET status = 'expired' WHERE id = ?::uuid", verificationId) }

        val response = whileRowIsHeld(verificationId, { expire() }) { answer(issueId, verificationId, "confirmed") }

        response shouldBe 409
        verificationRow(verificationId)["status"] shouldBe "expired"
        stateOf(issueId) shouldBe "reported"
    }

    @Test
    fun `should accept one of two answers at the same moment`() {
        val (issueId, verificationId) = issueAwaiting("existence")

        val response =
            whileRowIsHeld(verificationId, { completeByHand(verificationId) }) {
                answer(issueId, verificationId, "not_found", otherId)
            }

        response shouldBe 409
        verificationRow(verificationId)["result"] shouldBe "confirmed"
        stateOf(issueId) shouldBe "reported"
    }

    /** Runs [call] in another thread while this one holds the row, writes [write] and commits. Returns the HTTP status. */
    private fun whileRowIsHeld(
        verificationId: String,
        write: () -> Unit,
        call: () -> ResultActionsDsl,
    ): Int {
        val pending =
            TransactionTemplate(transactionManager).execute {
                jdbc.queryForList("SELECT id FROM issue_verifications WHERE id = ?::uuid FOR UPDATE", verificationId)
                val started = CompletableFuture.supplyAsync { call().andReturn().response.status }
                Thread.sleep(LOCK_WAIT_MILLIS)
                started.isDone shouldBe false
                write()
                started
            }
        return requireNotNull(pending).get(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    private fun completeByHand(verificationId: String) {
        jdbc.update(
            "UPDATE issue_verifications SET status = 'completed', result = 'confirmed', verified_by = ?, " +
                "responded_at = now() WHERE id = ?::uuid",
            answererId,
            verificationId,
        )
    }

    private fun createFreshIssue(): UUID {
        val request =
            CreateIssueRequest(
                type = "pothole",
                sectorId = sectorId.toString(),
                latitude = -26.1350,
                longitude = 27.9800,
                description = "Test issue for verification messages",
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

    private fun moveTo(
        issueId: UUID,
        state: String,
    ) {
        mockMvc
            .patch("/api/v1/issues/$issueId/state") {
                header("Authorization", "Bearer ${adminToken(adminId)}")
                contentType = MediaType.APPLICATION_JSON
                content = """{"state":"$state"}"""
            }.andExpect { status { isOk() } }
    }

    private fun requestVerification(
        issueId: UUID,
        type: String,
        assignTo: UUID? = null,
    ): String {
        val assignment = assignTo?.let { ""","assignTo":"$it"""" } ?: ""
        val response =
            mockMvc
                .post("/api/v1/issues/$issueId/request-verification") {
                    header("Authorization", "Bearer ${adminToken(adminId)}")
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"type":"$type"$assignment}"""
                }.andExpect { status { isOk() } }
                .andReturn()
                .response
        return objectMapper.readTree(response.contentAsString).get("id").asString()
    }

    /** A fresh issue in the state the verification type asks for, with a pending verification on it. */
    private fun issueAwaiting(
        type: String,
        assignTo: UUID? = null,
    ): Pair<UUID, String> {
        val issueId = createFreshIssue()
        if (type == "fix") {
            listOf("confirmed", "in_progress", "fixed").forEach { moveTo(issueId, it) }
        }
        return issueId to requestVerification(issueId, type, assignTo)
    }

    private fun answer(
        issueId: UUID,
        verificationId: String,
        result: String,
        memberId: UUID = answererId,
    ): ResultActionsDsl {
        val reason = if (result == "cannot_verify") ""","reason":"busy"""" else ""
        return mockMvc.post("/api/v1/issues/$issueId/verify") {
            header("Authorization", "Bearer ${memberToken(memberId)}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"verificationId":"$verificationId","result":"$result"$reason}"""
        }
    }

    private fun override(issueId: UUID): ResultActionsDsl =
        mockMvc.post("/api/v1/issues/$issueId/override-state") {
            header("Authorization", "Bearer ${adminToken(chiefId)}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"state":"confirmed"}"""
        }

    private fun revoke(memberId: UUID): ResultActionsDsl =
        mockMvc.post("/api/v1/members/$memberId/ground-admin/revoke") {
            header("Authorization", "Bearer ${adminToken(adminId)}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"reason":"Moved away"}"""
        }

    private fun inbox(memberId: UUID): JsonNode {
        val response =
            mockMvc
                .get("/api/v1/messages") { header("Authorization", "Bearer ${memberToken(memberId)}") }
                .andExpect { status { isOk() } }
                .andReturn()
                .response
        return objectMapper.readTree(response.contentAsString)
    }

    private fun unreadCount(memberId: UUID): Int = inbox(memberId).get("unreadCount").asInt()

    private fun messageAbout(
        memberId: UUID,
        issueId: UUID,
        type: String? = null,
    ): JsonNode =
        inbox(memberId).get("items").values().single {
            it.path("relatedEntityId").asString("") == issueId.toString() &&
                (type == null || it.get("type").asString() == type)
        }

    private fun messageRows(issueId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList(
            "SELECT id, status::text AS status, action_result, read_at, actioned_at FROM messages " +
                "WHERE related_entity_id = ? ORDER BY id",
            issueId,
        )

    private fun verificationRow(verificationId: String): Map<String, Any?> =
        jdbc.queryForMap("SELECT status, result, verified_by FROM issue_verifications WHERE id = ?::uuid", verificationId)

    private fun stateOf(issueId: UUID): String? =
        jdbc.queryForObject("SELECT state::text FROM issues WHERE id = ?", String::class.java, issueId)

    private companion object {
        const val LOCK_WAIT_MILLIS = 1_000L
        const val CALL_TIMEOUT_SECONDS = 20L
    }
}
