package com.munserv.verification.api

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.issues.domain.IssueType
import com.munserv.shared.types.MemberId
import io.kotest.assertions.withClue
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * Not @Transactional on purpose: the service transaction must commit so PostgreSQL sees the INSERT.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class CheckMessageWordsTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private val issueId = UUID.fromString("550e8400-e29b-41d4-a716-446655440103")
    private val groundAdminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val adminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440020")

    private val adminToken get() = jwtService.generateAccessToken(MemberId(adminId), "admin")
    private val groundAdminToken get() = jwtService.generateAccessToken(MemberId(groundAdminId), "member")

    private lateinit var originalIssue: Map<String, Any?>

    @BeforeEach
    fun setUp() {
        originalIssue =
            jdbc.queryForMap("SELECT type::text AS type, state::text AS state FROM issues WHERE id = ?", issueId)
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active'::ground_admin_status WHERE id = ?",
            groundAdminId,
        )
    }

    @AfterEach
    fun cleanUp() {
        deleteCheck()
        setIssue(originalIssue["type"].toString(), originalIssue["state"].toString())
        jdbc.update("UPDATE members SET is_ground_admin = false, ground_admin_status = NULL WHERE id = ?", groundAdminId)
    }

    private fun deleteCheck() {
        jdbc.update("DELETE FROM messages WHERE recipient_id = ?", groundAdminId)
        jdbc.update("DELETE FROM issue_verifications WHERE issue_id = ?", issueId)
    }

    private fun setIssue(
        type: String,
        state: String,
    ) {
        jdbc.update("UPDATE issues SET type = ?::issue_type, state = ?::issue_state WHERE id = ?", type, state, issueId)
    }

    private data class Expected(
        val type: IssueType,
        val inTitle: String,
        val inText: String,
    )

    private val expected =
        listOf(
            Expected(IssueType.POTHOLE, "pothole", "pothole"),
            Expected(IssueType.WATER_LEAK, "water leak", "water leak"),
            Expected(IssueType.SEWAGE_LEAK, "sewage leak", "sewage leak"),
            Expected(IssueType.TRAFFIC_LIGHT, "traffic light", "traffic light"),
            Expected(IssueType.STREET_LIGHT, "street light", "street light"),
            Expected(IssueType.ILLEGAL_DUMPING, "illegal dumping", "illegal dumping"),
            Expected(IssueType.OTHER, "other", "issue"),
        )

    private fun requestCheck(check: String) {
        mockMvc
            .post("/api/v1/issues/$issueId/request-verification") {
                header("Authorization", "Bearer $adminToken")
                contentType = MediaType.APPLICATION_JSON
                content = """{"type":"$check"}"""
            }.andExpect { status { isOk() } }
    }

    private fun assertMessage(
        wireType: String,
        title: String,
        firstSentence: String,
    ) {
        val response =
            mockMvc
                .get("/api/v1/messages") {
                    header("Authorization", "Bearer $groundAdminToken")
                }.andExpect { status { isOk() } }
                .andReturn()
                .response
        val items = objectMapper.readTree(response.contentAsString).get("items")
        items.size() shouldBe 1
        val message = items.get(0)

        withClue(title) {
            message.get("title").asString() shouldBe title
            message.get("body").asString().substringBefore(".") + "." shouldBe firstSentence
            message.get("metadata").get("issueType").asString() shouldBe wireType
        }
    }

    @Test
    fun `should name the type in words when a check is requested`() {
        expected.map { it.type } shouldBe IssueType.entries

        expected.forEach { (type, inTitle, inText) ->
            val wireType = type.toApiString()

            setIssue(wireType, "reported")
            requestCheck("existence")
            assertMessage(wireType, "Verify Issue: $inTitle", "A new $inText has been reported and needs verification.")
            deleteCheck()

            setIssue(wireType, "fixed")
            requestCheck("fix")
            assertMessage(wireType, "Verify Fix: $inTitle", "The $inText has been marked as fixed.")
            deleteCheck()
        }
    }
}
