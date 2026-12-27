package com.munserv.admin.api

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.auth.domain.Email
import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.shared.config.TestEmailConfig
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.shared.types.SectorId
import com.munserv.support.SeedPodGrantLock
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.repository.SupportGrantRepository
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.clearMocks
import io.mockk.confirmVerified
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
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.util.UUID

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class MemberAndSettingsSectorScopeTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    @Autowired
    private lateinit var mailSender: JavaMailSender

    private val ownSector = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val otherSector = UUID.fromString("550e8400-e29b-41d4-a716-446655440002")
    private val unknownSector = UUID.fromString("550e8400-e29b-41d4-a716-446655449999")
    private val wardId = UUID.fromString("550e8400-e29b-41d4-a716-446655440030")

    private val sectorAdmin = "550e8400-e29b-41d4-a716-446655440020"
    private val sectorChief = "550e8400-e29b-41d4-a716-446655440021"
    private val podChief = "550e8400-e29b-41d4-a716-446655440031"
    private val podAdmin = "550e8400-e29b-41d4-a716-446655440032"
    private val wardChief = "550e8400-e29b-41d4-a716-446655440033"
    private val wardAdmin = "550e8400-e29b-41d4-a716-446655440034"

    private val createdMembers = mutableListOf<MemberId>()
    private val originalSettings = mutableMapOf<UUID, List<Map<String, Any?>>>()
    private var createdGrantId: SupportGrantId? = null

    @BeforeEach
    fun rememberSettings() {
        listOf(ownSector, otherSector).forEach { sector ->
            originalSettings[sector] = jdbc.queryForList("SELECT * FROM sector_settings WHERE sector_id = ?", sector)
        }
    }

    @AfterEach
    fun cleanUp() {
        createdMembers.forEach { jdbc.update("DELETE FROM members WHERE id = ?", it.value) }
        createdMembers.clear()
        jdbc.update("UPDATE sectors SET ward_id = NULL WHERE id = ?", ownSector)
        originalSettings.forEach { (sector, rows) -> restoreSettings(sector, rows.singleOrNull()) }
        SeedPodGrantLock.revokeIfActive(supportGrantRepository, createdGrantId)
        createdGrantId = null
    }

    private fun restoreSettings(
        sector: UUID,
        row: Map<String, Any?>?,
    ) {
        if (row == null) {
            jdbc.update("DELETE FROM sector_settings WHERE sector_id = ?", sector)
        } else {
            jdbc.update(
                "UPDATE sector_settings SET minimum_ground_admins = ?, updated_at = ? WHERE sector_id = ?",
                row["minimum_ground_admins"],
                row["updated_at"],
                sector,
            )
        }
    }

    private fun pendingMember(sector: UUID): MemberId {
        val email = Email.fromString("scope-${UUID.randomUUID()}@example.com")
        val member =
            Member(
                id = MemberId.generate(),
                sectorId = SectorId(sector),
                email = email.value,
                emailHash = email.hash(),
                passwordHash = null,
                mustChangePassword = true,
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Scope",
                surname = "Candidate",
                address = "1 Scope Street",
                registrationLocation = GeoPoint(-26.1350, 27.9800),
                status = MemberStatus.PendingApproval,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            )
        return memberRepository.save(member).id.also(createdMembers::add)
    }

    private fun adminToken(id: String) = jwtService.generateAccessToken(MemberId(UUID.fromString(id)), "admin")

    private fun grantToken(): String {
        val grant =
            supportGrantRepository.save(
                SupportGrant.create(
                    id = SupportGrantId.generate(),
                    podId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000"),
                    grantedRole = AdminRole.SECTOR_CHIEF,
                    purpose = "Check the sector settings of this pod",
                    grantedBy = AdminId.fromString(podChief),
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

    private fun listMembers(
        token: String,
        sector: UUID,
    ) = mockMvc.get("/api/v1/admin/members?sectorId=$sector") { header("Authorization", "Bearer $token") }

    private fun pendingCount(
        token: String,
        sector: UUID,
    ) = mockMvc.get("/api/v1/admin/members/pending-count?sectorId=$sector") { header("Authorization", "Bearer $token") }

    private fun approve(
        token: String,
        member: MemberId,
    ) = mockMvc.post("/api/v1/admin/members/${member.value}/approve") { header("Authorization", "Bearer $token") }

    private fun reject(
        token: String,
        member: MemberId,
    ) = mockMvc.delete("/api/v1/admin/members/${member.value}") { header("Authorization", "Bearer $token") }

    private fun getSettings(
        token: String,
        sector: UUID,
    ) = mockMvc.get("/api/v1/sectors/$sector/settings") { header("Authorization", "Bearer $token") }

    private fun patchSettings(
        token: String,
        sector: UUID,
    ) = mockMvc.patch("/api/v1/sectors/$sector/settings") {
        header("Authorization", "Bearer $token")
        contentType = MediaType.APPLICATION_JSON
        content = """{"minimumGroundAdmins": 9}"""
    }

    private fun memberRow(member: MemberId) =
        jdbc.queryForList("SELECT m::text FROM members m WHERE id = ?", String::class.java, member.value)

    private fun settingsRow(sector: UUID) =
        jdbc.queryForList("SELECT s::text FROM sector_settings s WHERE sector_id = ?", String::class.java, sector)

    private fun assertForbidden(
        message: String,
        call: ResultActionsDsl,
    ) {
        val body =
            call
                .andExpect {
                    status { isForbidden() }
                    jsonPath("$.error.code") { value("FORBIDDEN") }
                    jsonPath("$.error.message") { value(message) }
                }.andReturn()
                .response.contentAsString
        body shouldNotContain "Candidate"
        body shouldNotContain "+27821234567"
    }

    private fun assertMemberCallsRefused(
        token: String,
        sector: UUID,
    ) {
        val member = pendingMember(sector)
        val before = memberRow(member)
        clearMocks(mailSender)

        assertForbidden(SECTOR_MESSAGE, listMembers(token, sector))
        assertForbidden(SECTOR_MESSAGE, pendingCount(token, sector))
        assertForbidden(MEMBER_MESSAGE, approve(token, member))
        assertForbidden(MEMBER_MESSAGE, reject(token, member))

        memberRow(member) shouldBe before
        confirmVerified(mailSender)
    }

    private fun assertSettingsCallsRefused(
        token: String,
        sector: UUID,
    ) {
        val before = settingsRow(sector)

        assertForbidden(SECTOR_MESSAGE, getSettings(token, sector))
        assertForbidden(SECTOR_MESSAGE, patchSettings(token, sector))

        settingsRow(sector) shouldBe before
    }

    private fun assertMemberCallsAllowed(
        token: String,
        sector: UUID,
    ) {
        listMembers(token, sector).andExpect { status { isOk() } }
        pendingCount(token, sector).andExpect { status { isOk() } }
        approve(token, pendingMember(sector)).andExpect { status { isOk() } }
        reject(token, pendingMember(sector)).andExpect { status { isNoContent() } }
    }

    private fun assertSettingsCallsAllowed(
        token: String,
        sector: UUID,
    ) {
        getSettings(token, sector).andExpect { status { isOk() } }
        patchSettings(token, sector).andExpect { status { isOk() } }
    }

    @Test
    fun `should answer 403 and change nothing when a sector role acts on another sector`() {
        assertMemberCallsRefused(adminToken(sectorAdmin), otherSector)
        assertSettingsCallsRefused(adminToken(sectorChief), otherSector)
        assertForbidden(
            SECTOR_MESSAGE,
            mockMvc.get("/api/v1/admin/members?sectorId=$otherSector&status=bogus") {
                header("Authorization", "Bearer ${adminToken(sectorAdmin)}")
            },
        )
    }

    @Test
    fun `should answer 403 and change nothing when a ward role acts outside the ward`() {
        listOf(wardAdmin, wardChief).forEach {
            assertMemberCallsRefused(adminToken(it), ownSector)
            assertSettingsCallsRefused(adminToken(it), ownSector)
        }
    }

    @Test
    fun `should keep today's answers when the sector is in the caller's area`() {
        assertMemberCallsAllowed(adminToken(sectorAdmin), ownSector)
        assertMemberCallsAllowed(adminToken(sectorChief), ownSector)
        assertSettingsCallsAllowed(adminToken(sectorChief), ownSector)
        getSettings(adminToken(sectorAdmin), ownSector).andExpect { status { isForbidden() } }
        patchSettings(adminToken(sectorAdmin), ownSector).andExpect { status { isForbidden() } }

        jdbc.update("UPDATE sectors SET ward_id = ? WHERE id = ?", wardId, ownSector)
        listOf(wardAdmin, wardChief).forEach {
            assertMemberCallsAllowed(adminToken(it), ownSector)
            assertSettingsCallsAllowed(adminToken(it), ownSector)
        }

        listOf(podAdmin, podChief).forEach {
            assertMemberCallsAllowed(adminToken(it), otherSector)
            assertSettingsCallsAllowed(adminToken(it), otherSector)
        }
    }

    @Test
    fun `should answer 404 to a pod role and 403 to a sector chief when the sector does not exist`() {
        getSettings(adminToken(podChief), unknownSector).andExpect { status { isNotFound() } }
        patchSettings(adminToken(podChief), unknownSector).andExpect { status { isNotFound() } }
        assertSettingsCallsRefused(adminToken(sectorChief), unknownSector)
        approve(adminToken(sectorChief), MemberId.generate()).andExpect { status { isNotFound() } }
        reject(adminToken(sectorChief), MemberId.generate()).andExpect { status { isNotFound() } }
    }

    @Test
    fun `should answer 200 on settings in every sector when the caller is a support grant`() {
        val token = grantToken()

        assertSettingsCallsAllowed(token, ownSector)
        assertSettingsCallsAllowed(token, otherSector)
    }

    private companion object {
        const val SECTOR_MESSAGE = "Sector is outside your area"
        const val MEMBER_MESSAGE = "Member is outside your area"
    }
}
