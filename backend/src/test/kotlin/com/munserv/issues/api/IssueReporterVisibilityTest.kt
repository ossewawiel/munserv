package com.munserv.issues.api

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.auth.domain.Member
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.shared.types.SectorId
import com.munserv.support.SeedPodGrantLock
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.repository.SupportGrantRepository
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import java.time.Instant
import java.util.UUID

/**
 * The reporter's id goes to admins and support grants only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class IssueReporterVisibilityTest {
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

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    private val reporterId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val sectorId = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val otherSectorId = UUID.fromString("550e8400-e29b-41d4-a716-446655440002")
    private val podChiefId = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031")
    private val testPodId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")

    private val createdMembers = mutableListOf<UUID>()
    private val createdIssues = mutableListOf<UUID>()
    private var createdGrantId: SupportGrantId? = null

    @AfterEach
    fun cleanUp() {
        createdIssues.forEach {
            jdbc.update("DELETE FROM issue_state_history WHERE issue_id = ?", it)
            jdbc.update("DELETE FROM issues WHERE id = ?", it)
        }
        createdIssues.clear()
        createdMembers.forEach {
            jdbc.update("DELETE FROM messages WHERE recipient_id = ?", it)
            memberRepository.delete(MemberId(it))
        }
        createdMembers.clear()
        SeedPodGrantLock.revokeIfActive(supportGrantRepository, createdGrantId)
        createdGrantId = null
    }

    private fun memberToken(id: UUID) = jwtService.generateAccessToken(MemberId(id), "member")

    private fun adminToken(id: String) = jwtService.generateAccessToken(MemberId(UUID.fromString(id)), "admin")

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

    private fun newMember(sector: UUID): UUID {
        val id = UUID.randomUUID()
        memberRepository.save(
            Member(
                id = MemberId(id),
                sectorId = SectorId(sector),
                email = "reporter-visibility-$id@test.example.com",
                emailHash = "hash-$id",
                passwordHash = null,
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Other",
                surname = "Member",
                address = "1 Test Street",
                registrationLocation = GeoPoint(27.9833, -26.1367),
            ),
        )
        createdMembers.add(id)
        return id
    }

    private fun postIssue(): ResultActionsDsl =
        mockMvc.post("/api/v1/issues") {
            header("Authorization", "Bearer ${memberToken(reporterId)}")
            contentType = MediaType.APPLICATION_JSON
            content =
                objectMapper.writeValueAsString(
                    CreateIssueRequest(
                        type = "pothole",
                        sectorId = sectorId.toString(),
                        latitude = -26.1350,
                        longitude = 27.9800,
                        description = "Test issue for reporter visibility",
                    ),
                )
        }

    private fun idOf(response: String): UUID =
        UUID.fromString(objectMapper.readTree(response).get("id").asString()).also(createdIssues::add)

    private fun createIssue(): UUID =
        idOf(
            postIssue()
                .andExpect { status { isCreated() } }
                .andReturn()
                .response.contentAsString,
        )

    private fun getIssue(
        issueId: UUID,
        token: String,
    ): ResultActionsDsl =
        mockMvc.get("/api/v1/issues/$issueId") {
            header("Authorization", "Bearer $token")
        }

    private fun assertNoReporter(result: ResultActionsDsl) {
        val body =
            result
                .andExpect { jsonPath("$.reporterId") { doesNotExist() } }
                .andReturn()
                .response.contentAsString
        body shouldNotContain reporterId.toString()
    }

    private fun assertReporter(result: ResultActionsDsl) {
        result.andExpect {
            status { isOk() }
            jsonPath("$.reporterId") { value(reporterId.toString()) }
        }
    }

    @Test
    fun `should leave out reporterId when a member reads an issue`() {
        val issueId = createIssue()
        val neighbour = newMember(sectorId)
        val otherSectorMember = newMember(otherSectorId)
        val groundAdmin = newMember(sectorId)
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active'::ground_admin_status, " +
                "ground_admin_since = now() WHERE id = ?",
            groundAdmin,
        )

        listOf(neighbour, otherSectorMember, groundAdmin, reporterId).forEach {
            assertNoReporter(getIssue(issueId, memberToken(it)).andExpect { status { isOk() } })
        }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "550e8400-e29b-41d4-a716-446655440020",
            "550e8400-e29b-41d4-a716-446655440021",
            "550e8400-e29b-41d4-a716-446655440034",
            "550e8400-e29b-41d4-a716-446655440033",
            "550e8400-e29b-41d4-a716-446655440032",
            "550e8400-e29b-41d4-a716-446655440031",
        ],
    )
    fun `should send reporterId when an admin reads an issue`(adminId: String) {
        assertReporter(getIssue(createIssue(), adminToken(adminId)))
    }

    @Test
    fun `should send reporterId when a support grant reads an issue`() {
        assertReporter(getIssue(createIssue(), grantToken()))
    }

    @Test
    fun `should leave out reporterId when a member creates an issue`() {
        val result = postIssue().andExpect { status { isCreated() } }

        idOf(result.andReturn().response.contentAsString)
        assertNoReporter(result)
    }

    @Test
    fun `should send reporterId when an admin changes the state`() {
        val issueId = createIssue()

        assertReporter(
            mockMvc.patch("/api/v1/issues/$issueId/state") {
                header("Authorization", "Bearer ${adminToken(podChiefId.value.toString())}")
                contentType = MediaType.APPLICATION_JSON
                content = """{"state":"confirmed"}"""
            },
        )
    }
}
