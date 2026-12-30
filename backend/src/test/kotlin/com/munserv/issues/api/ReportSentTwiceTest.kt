package com.munserv.issues.api

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.MemberId
import com.munserv.support.SeedPodGrantLock
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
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
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Not @Transactional on purpose: each call must commit so that the next one, or one at the same moment, sees it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class ReportSentTwiceTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private val memberId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val sectorId = "550e8400-e29b-41d4-a716-446655440001"
    private val createdIssues = mutableListOf<UUID>()
    private val createdMembers = mutableListOf<UUID>()

    @AfterEach
    fun cleanUp() {
        createdIssues.forEach { jdbc.update("DELETE FROM issues WHERE id = ?", it) }
        createdIssues.clear()
        createdMembers.forEach { jdbc.update("DELETE FROM members WHERE id = ?", it) }
        createdMembers.clear()
    }

    private fun newReportId(): UUID = UUID.randomUUID().also { createdIssues.add(it) }

    private fun tokenOf(id: UUID) = jwtService.generateAccessToken(MemberId(id), "member")

    private fun otherMember(): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO members (id, sector_id, email, email_hash, must_change_password, phone, first_name, surname, " +
                "address, registration_location, status) VALUES (?, ?::uuid, ?, ?, false, '+27821234599', 'Other', 'Member', " +
                "'1 Test Street', ST_SetSRID(ST_MakePoint(27.98, -26.135), 4326)::geography, 'active')",
            id,
            sectorId,
            "$id@example.com",
            "hash-$id",
        )
        createdMembers.add(id)
        return id
    }

    private fun send(
        id: String?,
        token: String = tokenOf(memberId),
        type: String = "pothole",
        description: String = "First description",
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/issues") {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content =
                objectMapper.writeValueAsString(
                    listOfNotNull(
                        id?.let { "id" to it },
                        "type" to type,
                        "sectorId" to sectorId,
                        "latitude" to -26.1350,
                        "longitude" to 27.9800,
                        "description" to description,
                    ).toMap(),
                )
        }

    private fun ResultActionsDsl.status(): Int = andReturn().response.status

    private fun ResultActionsDsl.body(): JsonNode = objectMapper.readTree(andReturn().response.contentAsString)

    private fun rowCounts(): Pair<Int, Int> = count("SELECT count(*) FROM issues") to count("SELECT count(*) FROM issue_state_history")

    private fun count(sql: String): Int = requireNotNull(jdbc.queryForObject(sql, Int::class.java))

    private fun Pair<Int, Int>.plusOne(): Pair<Int, Int> = first + 1 to second + 1

    private fun issueRow(id: UUID): Map<String, Any?> =
        jdbc.queryForMap(
            "SELECT reporter_id, type::text AS type, description, heat, report_count, updated_at FROM issues WHERE id = ?",
            id,
        )

    @Test
    fun `should answer 201 with the given id when the id is new`() {
        val id = newReportId()
        val before = rowCounts()

        val result = send(id.toString())

        result.status() shouldBe 201
        result.body().get("id").asString() shouldBe id.toString()
        rowCounts() shouldBe before.plusOne()
    }

    @Test
    fun `should answer 200 with the first issue when the same member sends the id again`() {
        val id = newReportId()
        val before = rowCounts()
        send(id.toString()).status() shouldBe 201
        jdbc.update(
            "INSERT INTO issue_photos (issue_id, file_name, thumbnail_file_name) VALUES (?, 'sent.jpg', 'sent-thumb.jpg')",
            id,
        )
        val first = issueRow(id)

        val result = send(id.toString(), type = "water_leak", description = "Changed description")

        result.status() shouldBe 200
        val body = result.body()
        body.get("id").asString() shouldBe id.toString()
        body.get("type").asString() shouldBe "pothole"
        body.get("description").asString() shouldBe "First description"
        body.get("photoUrls").size() shouldBe 1
        body.get("stateHistory").size() shouldBe 1
        issueRow(id) shouldBe first
        rowCounts() shouldBe before.plusOne()
    }

    @Test
    fun `should make one issue when the same id arrives twice at the same moment`() {
        val id = newReportId()
        val before = rowCounts()
        val token = tokenOf(memberId)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        val calls =
            List(2) {
                executor.submit<Int> {
                    start.await()
                    send(id.toString(), token).status()
                }
            }
        start.countDown()
        val statuses = calls.map { it.get(30, TimeUnit.SECONDS) }
        executor.shutdown()

        statuses shouldContainExactlyInAnyOrder listOf(200, 201)
        rowCounts() shouldBe before.plusOne()
    }

    @Test
    fun `should answer 409 without the issue when the id belongs to another member`() {
        val id = newReportId()
        send(id.toString()).status() shouldBe 201
        val first = issueRow(id)
        val before = rowCounts()

        val result = send(id.toString(), tokenOf(otherMember()), type = "water_leak")

        result.status() shouldBe 409
        val body = result.body()
        body.propertyNames().toList() shouldBe listOf("error")
        body.get("error").get("code").asString() shouldBe "CONFLICT"
        body.get("error").get("message").asString() shouldBe "This report id is already in use"
        issueRow(id) shouldBe first
        rowCounts() shouldBe before
    }

    @Test
    fun `should answer 400 and create nothing when the id is not a UUID`() {
        val before = rowCounts()

        val result = send("abc")

        result.status() shouldBe 400
        result
            .body()
            .get("error")
            .get("code")
            .asString() shouldBe "VALIDATION_ERROR"
        rowCounts() shouldBe before
    }

    @Test
    fun `should answer 201 with an id of its own when the report has none`() {
        val before = rowCounts()

        val result = send(null)

        result.status() shouldBe 201
        createdIssues.add(UUID.fromString(result.body().get("id").asString()))
        rowCounts() shouldBe before.plusOne()
    }
}
