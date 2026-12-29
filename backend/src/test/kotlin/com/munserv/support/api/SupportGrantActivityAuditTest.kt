package com.munserv.support.api

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.auth.service.JwtService
import com.munserv.bootstrap.config.BootstrapConfig
import com.munserv.issues.api.CreateIssueRequest
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.support.SeedPodGrantLock
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.repository.SupportGrantRepository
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import java.time.Instant
import java.util.UUID

/**
 * Not @Transactional on purpose: the audit rows must be committed by the request itself.
 * Audit rows are never deleted: the log is append-only and every test has its own grant id.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class SupportGrantActivityAuditTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    @Autowired
    private lateinit var bootstrapConfig: BootstrapConfig

    private val memberId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val podChiefId = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031")
    private val testPodId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")

    private val memberToken get() = jwtService.generateAccessToken(MemberId(memberId), "member")
    private var createdGrantId: SupportGrantId? = null

    @AfterEach
    fun cleanUp() {
        SeedPodGrantLock.revokeIfActive(supportGrantRepository, createdGrantId)
        createdGrantId = null
    }

    private fun createFreshIssue(): String {
        val body =
            objectMapper.writeValueAsString(
                CreateIssueRequest(
                    type = "pothole",
                    sectorId = "550e8400-e29b-41d4-a716-446655440001",
                    latitude = -26.1350,
                    longitude = 27.9800,
                    description = "Test issue for support grant activity audit",
                ),
            )
        val result =
            mockMvc
                .post("/api/v1/issues") {
                    header("Authorization", "Bearer $memberToken")
                    contentType = MediaType.APPLICATION_JSON
                    content = body
                }.andExpect { status { isCreated() } }
                .andReturn()
        return objectMapper.readTree(result.response.contentAsString).get("id").asString()
    }

    private fun grantToken(): String {
        val grant =
            supportGrantRepository.save(
                SupportGrant.create(
                    id = SupportGrantId.generate(),
                    podId = testPodId,
                    grantedRole = AdminRole.SECTOR_ADMIN,
                    purpose = "Investigate duplicate issue reports in sector 3",
                    grantedBy = podChiefId,
                    grantedAt = Instant.now(),
                ),
            )
        createdGrantId = grant.id
        return jwtService.generateAccessToken(
            MemberId(grant.id.value),
            grant.grantedRole.toDbValue(),
            JwtService.SCOPE_SUPPORT_GRANT,
        )
    }

    private fun patchState(
        issueId: String,
        token: String,
    ): ResultActionsDsl =
        mockMvc.patch("/api/v1/issues/$issueId/state?note=private") {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content = """{"state":"confirmed"}"""
        }

    private fun activityRows(): List<Map<String, Any?>> =
        jdbc.queryForList(
            "SELECT action::text AS action, actor_type::text AS actor_type, actor_email, pod_id, target_type, " +
                "target_id, details->>'method' AS method, details->>'path' AS path, " +
                "(details->>'status')::int AS status, " +
                "(SELECT count(*) FROM jsonb_object_keys(details::jsonb)) AS detail_keys " +
                "FROM audit_logs WHERE action = 'SUPPORT_ACCESS_ACTIVITY' AND target_id = ?",
            createdGrantId?.value,
        )

    private fun allActivityRowCount(): Int? =
        jdbc.queryForObject(
            "SELECT count(*) FROM audit_logs WHERE action = 'SUPPORT_ACCESS_ACTIVITY'",
            Int::class.java,
        )

    @Test
    fun `should write one audit row with method, path and status when a grant changes an issue`() {
        val issueId = createFreshIssue()
        val token = grantToken()

        patchState(issueId, token).andExpect { status { isOk() } }

        val row = activityRows().single()
        row["action"] shouldBe "SUPPORT_ACCESS_ACTIVITY"
        row["actor_type"] shouldBe "SUPER_USER"
        row["actor_email"] shouldBe (bootstrapConfig.email ?: "unknown")
        row["pod_id"] shouldBe testPodId.value
        row["target_type"] shouldBe "SUPPORT_GRANT"
        row["target_id"] shouldBe requireNotNull(createdGrantId).value
        row["method"] shouldBe "PATCH"
        row["path"] shouldBe "/api/v1/issues/$issueId/state"
        row["status"] shouldBe 200
        row["detail_keys"] shouldBe 3L
    }

    @Test
    fun `should write the row with status 403 when a grant is refused`() {
        val token = grantToken()

        mockMvc
            .post("/api/v1/support-access/grants") {
                header("Authorization", "Bearer $token")
                contentType = MediaType.APPLICATION_JSON
                content = """{"grantedRole":"pod_admin","purpose":"Investigate duplicate issue reports"}"""
            }.andExpect { status { isForbidden() } }

        val row = activityRows().single()
        row["method"] shouldBe "POST"
        row["path"] shouldBe "/api/v1/support-access/grants"
        row["status"] shouldBe 403
    }

    @Test
    fun `should write no row when a grant only reads`() {
        val token = grantToken()

        mockMvc
            .get("/api/v1/issues") { header("Authorization", "Bearer $token") }
            .andExpect { status { isOk() } }

        activityRows() shouldBe emptyList()
    }

    @Test
    fun `should write no row when an ordinary admin changes an issue`() {
        val issueId = createFreshIssue()
        val before = allActivityRowCount()

        patchState(issueId, jwtService.generateAccessToken(MemberId(podChiefId.value), "admin"))
            .andExpect { status { isOk() } }

        allActivityRowCount() shouldBe before
    }

    @Test
    fun `should write no row when the grant is revoked`() {
        val issueId = createFreshIssue()
        val token = grantToken()
        SeedPodGrantLock.revokeIfActive(supportGrantRepository, createdGrantId)

        patchState(issueId, token).andExpect { status { isUnauthorized() } }

        activityRows() shouldBe emptyList()
    }
}
