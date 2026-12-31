package com.munserv.issues.api

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.auth.service.JwtService
import com.munserv.photos.service.PhotoStorageService
import com.munserv.photos.service.UploadResult
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.support.SeedPodGrantLock
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.repository.SupportGrantRepository
import com.ninjasquad.springmockk.MockkBean
import io.kotest.matchers.shouldBe
import io.mockk.every
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.multipart
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.UUID
import javax.imageio.ImageIO

/**
 * An admin acts on an issue, its verifications and its photos only inside their own sector or ward.
 * Not @Transactional on purpose: the service transaction must commit so PostgreSQL runs the foreign key checks.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class IssueSectorScopeAccessTest {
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

    @MockkBean
    private lateinit var storageService: PhotoStorageService

    private val memberId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    private val sectorOne = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val sectorTwo = UUID.fromString("550e8400-e29b-41d4-a716-446655440002")
    private val wardOne = UUID.fromString("550e8400-e29b-41d4-a716-446655440030")
    private val otherWard = UUID.fromString("550e8400-e29b-41d4-a716-4466554404f1")
    private val testPodId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")
    private val podChiefId = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031")

    private val sectorAdmin = "550e8400-e29b-41d4-a716-446655440020"
    private val sectorChief = "550e8400-e29b-41d4-a716-446655440021"
    private val wardAdmin = "550e8400-e29b-41d4-a716-446655440034"
    private val wardChief = "550e8400-e29b-41d4-a716-446655440033"
    private val podAdmin = "550e8400-e29b-41d4-a716-446655440032"

    private val createdIssues = mutableListOf<UUID>()
    private var createdGrantId: SupportGrantId? = null

    private val calls: Map<String, (UUID, String) -> ResultActionsDsl> =
        mapOf(
            "PATCH state" to ::patchState,
            "request-verification" to ::requestVerification,
            "override-state" to ::overrideState,
            "upload photo" to ::uploadPhoto,
            "delete photo" to ::deletePhoto,
        )

    @BeforeEach
    fun stubStorage() {
        every { storageService.store(any(), any()) } returns UploadResult.Success("u", "t")
        every { storageService.delete(any()) } returns true
    }

    @AfterEach
    fun cleanUp() {
        createdIssues.forEach { id ->
            jdbc.update("DELETE FROM messages WHERE related_entity_id = ?", id)
            jdbc.update("DELETE FROM issue_photos WHERE issue_id = ?", id)
            jdbc.update("DELETE FROM issue_verifications WHERE issue_id = ?", id)
            jdbc.update("DELETE FROM issue_state_history WHERE issue_id = ?", id)
            jdbc.update("DELETE FROM issues WHERE id = ?", id)
        }
        createdIssues.clear()
        jdbc.update("UPDATE sectors SET ward_id = NULL WHERE id IN (?, ?)", sectorOne, sectorTwo)
        jdbc.update("DELETE FROM wards WHERE id = ?", otherWard)
        SeedPodGrantLock.revokeIfActive(supportGrantRepository, createdGrantId)
        createdGrantId = null
    }

    private fun token(id: String) = jwtService.generateAccessToken(MemberId(UUID.fromString(id)), "admin")

    private fun grantToken(): String {
        val grant =
            supportGrantRepository.save(
                SupportGrant.create(
                    id = SupportGrantId.generate(),
                    podId = testPodId,
                    grantedRole = AdminRole.SECTOR_CHIEF,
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

    private fun putSectorInWard(
        sectorId: UUID,
        wardId: UUID,
    ) {
        jdbc.update("UPDATE sectors SET ward_id = ? WHERE id = ?", wardId, sectorId)
    }

    private fun insertOtherWard() {
        jdbc.update(
            "INSERT INTO wards (id, pod_id, name) VALUES (?, ?, 'Scope Test Ward')",
            otherWard,
            testPodId.value,
        )
    }

    /** Creates the issue in sector one over HTTP, moves it with SQL, and gives it a photo row. */
    private fun issueIn(sectorId: UUID): UUID {
        val body =
            objectMapper.writeValueAsString(
                CreateIssueRequest(
                    type = "pothole",
                    sectorId = sectorOne.toString(),
                    latitude = -26.1350,
                    longitude = 27.9800,
                    description = "Test issue for sector scope",
                ),
            )
        val memberToken = jwtService.generateAccessToken(MemberId(memberId), "member")
        val result =
            mockMvc
                .post("/api/v1/issues") {
                    header("Authorization", "Bearer $memberToken")
                    contentType = MediaType.APPLICATION_JSON
                    content = body
                }.andExpect { status { isCreated() } }
                .andReturn()
        val id = UUID.fromString(objectMapper.readTree(result.response.contentAsString).get("id").asString())
        createdIssues.add(id)
        jdbc.update("UPDATE issues SET sector_id = ? WHERE id = ?", sectorId, id)
        jdbc.update(
            "INSERT INTO issue_photos (id, issue_id, file_name, thumbnail_file_name, sort_order) VALUES (?, ?, 'u', 't', 0)",
            UUID.randomUUID(),
            id,
        )
        return id
    }

    private fun patchState(
        issueId: UUID,
        token: String,
    ): ResultActionsDsl =
        mockMvc.patch("/api/v1/issues/$issueId/state") {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content = """{"state":"confirmed"}"""
        }

    private fun requestVerification(
        issueId: UUID,
        token: String,
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/issues/$issueId/request-verification") {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content = """{"type":"existence"}"""
        }

    private fun overrideState(
        issueId: UUID,
        token: String,
    ): ResultActionsDsl =
        mockMvc.post("/api/v1/issues/$issueId/override-state") {
            header("Authorization", "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content = """{"state":"confirmed"}"""
        }

    private fun uploadPhoto(
        issueId: UUID,
        token: String,
    ): ResultActionsDsl {
        val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB), "png", it) }
        return mockMvc.multipart("/api/v1/issues/$issueId/photos") {
            file(MockMultipartFile("file", "t.png", MediaType.IMAGE_PNG_VALUE, png.toByteArray()))
            header("Authorization", "Bearer $token")
        }
    }

    private fun deletePhoto(
        issueId: UUID,
        token: String,
    ): ResultActionsDsl {
        val photoId = jdbc.queryForObject("SELECT id FROM issue_photos WHERE issue_id = ? LIMIT 1", UUID::class.java, issueId)
        return mockMvc.delete("/api/v1/photos/$photoId") {
            header("Authorization", "Bearer $token")
        }
    }

    private fun snapshot(issueId: UUID): List<Any?> =
        listOf(
            jdbc.queryForObject("SELECT state::text FROM issues WHERE id = ?", String::class.java, issueId),
            jdbc.queryForList(
                "SELECT id, state::text AS state, changed_by FROM issue_state_history WHERE issue_id = ? ORDER BY id",
                issueId,
            ),
            jdbc.queryForList("SELECT id, status::text AS status FROM issue_verifications WHERE issue_id = ? ORDER BY id", issueId),
            jdbc.queryForList("SELECT id FROM messages WHERE related_entity_id = ? ORDER BY id", issueId),
            jdbc.queryForList("SELECT id FROM issue_photos WHERE issue_id = ? ORDER BY id", issueId),
        )

    private fun assertAllRefused(
        callerId: String,
        sectorId: UUID,
    ) {
        calls.forEach { (_, call) ->
            val issueId = issueIn(sectorId)
            val before = snapshot(issueId)

            call(issueId, token(callerId)).andExpect {
                status { isForbidden() }
                jsonPath("$.error.code") { value("FORBIDDEN") }
            }

            snapshot(issueId) shouldBe before
        }
    }

    private fun assertAllAllowed(
        token: String,
        sectorId: UUID,
        allowed: Map<String, (UUID, String) -> ResultActionsDsl> = calls,
    ) {
        allowed.forEach { (_, call) ->
            call(issueIn(sectorId), token).andExpect { status { is2xxSuccessful() } }
        }
    }

    @Test
    fun `should answer 403 and change nothing when a sector admin acts on an issue in another sector`() {
        assertAllRefused(sectorAdmin, sectorTwo)
        assertAllRefused(sectorChief, sectorTwo)
    }

    @Test
    fun `should answer 403 and change nothing when a ward role acts on a sector outside the ward`() {
        listOf(wardAdmin, wardChief).forEach { caller ->
            assertAllRefused(caller, sectorTwo)
        }

        insertOtherWard()
        putSectorInWard(sectorTwo, otherWard)
        listOf(wardAdmin, wardChief).forEach { caller ->
            assertAllRefused(caller, sectorTwo)
        }
    }

    @Test
    fun `should answer 2xx when a sector role acts in its own sector`() {
        // override-state needs a sector chief.
        assertAllAllowed(token(sectorAdmin), sectorOne, calls - "override-state")
        assertAllAllowed(token(sectorChief), sectorOne)
    }

    @Test
    fun `should answer 2xx when a ward role acts on a sector in the ward`() {
        putSectorInWard(sectorOne, wardOne)

        assertAllAllowed(token(wardAdmin), sectorOne)
        assertAllAllowed(token(wardChief), sectorOne)
    }

    @Test
    fun `should answer 2xx in every sector when the caller is a pod role or a support grant`() {
        assertAllAllowed(token(podAdmin), sectorTwo)
        assertAllAllowed(token("550e8400-e29b-41d4-a716-446655440031"), sectorTwo)
        assertAllAllowed(grantToken(), sectorTwo)
    }
}
