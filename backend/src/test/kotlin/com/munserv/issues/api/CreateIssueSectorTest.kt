package com.munserv.issues.api

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.MemberId
import com.munserv.support.SeedPodGrantLock
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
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
 * Not @Transactional on purpose: the service transaction must commit so PostgreSQL runs the foreign key check.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class CreateIssueSectorTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private val memberId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val adminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440020")
    private val ownSectorId = "550e8400-e29b-41d4-a716-446655440001"
    private val otherSectorId = "550e8400-e29b-41d4-a716-446655440002"
    private val createdIssues = mutableListOf<UUID>()

    @AfterEach
    fun cleanUp() {
        createdIssues.forEach { jdbc.update("DELETE FROM issues WHERE id = ?", it) }
        createdIssues.clear()
    }

    private fun report(
        token: String,
        sectorId: String,
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/issues") {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content =
                objectMapper.writeValueAsString(
                    CreateIssueRequest(
                        type = "pothole",
                        sectorId = sectorId,
                        latitude = -26.1350,
                        longitude = 27.9800,
                        description = "Test issue for the reporter's sector",
                    ),
                )
        }

    private fun rowCounts(): Pair<Int?, Int?> =
        jdbc.queryForObject("SELECT count(*) FROM issues", Int::class.java) to
            jdbc.queryForObject("SELECT count(*) FROM issue_state_history", Int::class.java)

    private fun assertRefusedAndNothingCreated(
        token: String,
        sectorId: String,
    ) {
        val before = rowCounts()

        report(token, sectorId).andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
            jsonPath("$.error.message") { value("You can only report issues in your own sector") }
        }

        rowCounts() shouldBe before
    }

    @Test
    fun `should answer 403 and create nothing when a member reports in another sector`() {
        val token = jwtService.generateAccessToken(MemberId(memberId), "member")

        assertRefusedAndNothingCreated(token, otherSectorId)
    }

    @Test
    fun `should answer 403 and create nothing when the caller has no member row`() {
        val token = jwtService.generateAccessToken(MemberId(adminId), "admin")

        assertRefusedAndNothingCreated(token, ownSectorId)
    }

    @Test
    fun `should answer 201 when a member reports in their own sector`() {
        val token = jwtService.generateAccessToken(MemberId(memberId), "member")

        val result =
            report(token, ownSectorId)
                .andExpect { status { isCreated() } }
                .andReturn()

        createdIssues.add(
            UUID.fromString(objectMapper.readTree(result.response.contentAsString).get("id").asString()),
        )
    }
}
