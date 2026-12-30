package com.munserv.auth.api

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.Admin
import com.munserv.admin.domain.AdminRole
import com.munserv.admin.repository.AdminRepository
import com.munserv.auth.domain.Email
import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.domain.Password
import com.munserv.auth.domain.PhoneNumber
import com.munserv.auth.domain.Pin
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.auth.service.TokenPair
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
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** A token of a deleted member or administrator is refused on the next call. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class DeletedAccountTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var adminRepository: AdminRepository

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val sectorId = "550e8400-e29b-41d4-a716-446655440001"
    private val podId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")
    private val podChiefId = "550e8400-e29b-41d4-a716-446655440031"
    private val secret = "Member456"
    private val pin = "4826"

    private class TestMember(
        val id: MemberId,
        val email: String,
        val phone: String,
        val tokens: TokenPair,
    )

    private fun newMember(status: MemberStatus = MemberStatus.Active): TestMember {
        val id = MemberId.generate()
        val email = "deleted-account-${id.value}@example.com"
        val phone = "+2782${(1_000_000..9_999_999).random()}"
        memberRepository.save(
            Member(
                id = id,
                sectorId = SectorId(UUID.fromString(sectorId)),
                email = email,
                emailHash = requireNotNull(Email.fromStringOrNull(email)).hash(),
                passwordHash = Password.hash(secret),
                mustChangePassword = false,
                phoneHash = PhoneNumber.fromString(phone).hash(),
                pinHash = Pin.fromString(pin).hash(),
                phone = phone,
                firstName = "Test",
                surname = "Member",
                address = "1 Main Street",
                registrationLocation = GeoPoint(-26.135, 27.98),
                status = status,
            ),
        )
        return TestMember(id, email, phone, jwtService.generateTokenPair(id, "member"))
    }

    private fun markDeleted(member: TestMember) {
        jdbcTemplate.update("UPDATE members SET status = 'deleted' WHERE id = ?", member.id.value)
    }

    private fun newSectorAdmin(): Admin {
        val id = AdminId(UUID.randomUUID())
        return adminRepository.save(
            Admin(
                id = id,
                sectorId = SectorId(UUID.fromString(sectorId)),
                email = "deleted-account-${id.value}@example.com",
                displayName = "Leaving Admin",
                role = AdminRole.SECTOR_ADMIN,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            ),
            Password.hash(secret),
        )
    }

    private fun tokensOf(admin: Admin): TokenPair = jwtService.generateTokenPair(MemberId(admin.id.value), "admin")

    private fun deleteAdmin(admin: Admin) {
        val chief = jwtService.generateAccessToken(MemberId(UUID.fromString(podChiefId)), "admin")
        mockMvc
            .delete("/api/v1/pod/administrators/${admin.id.value}") {
                header("Authorization", "Bearer $chief")
            }.andExpect { status { is2xxSuccessful() } }
    }

    private fun getAs(
        token: String,
        url: String,
    ): ResultActionsDsl = mockMvc.get(url) { header("Authorization", "Bearer $token") }

    private fun postJson(
        url: String,
        body: String,
        token: String? = null,
    ): ResultActionsDsl =
        mockMvc.post(url) {
            contentType = MediaType.APPLICATION_JSON
            content = body
            token?.let { header("Authorization", "Bearer $it") }
        }

    private fun createIssue(token: String): ResultActionsDsl =
        postJson(
            "/api/v1/issues",
            """{"type":"pothole","sectorId":"$sectorId","latitude":-26.135,"longitude":27.98}""",
            token,
        )

    private fun refresh(
        refreshToken: String,
        headerToken: String? = null,
    ): ResultActionsDsl = postJson("/api/v1/auth/refresh", """{"refreshToken":"$refreshToken"}""", headerToken)

    private fun ResultActionsDsl.expectAccountDeleted() {
        andExpect {
            status { isUnauthorized() }
            jsonPath("$.error.code") { value("ACCOUNT_DELETED") }
            jsonPath("$.error.message") { value("This account has been deleted") }
        }
    }

    private fun issuesReportedBy(member: TestMember): Int =
        requireNotNull(
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM issues WHERE reporter_id = ?", Int::class.java, member.id.value),
        )

    @Test
    fun `should refuse every call when the member is deleted`() {
        val member = newMember()
        val token = member.tokens.accessToken
        getAs(token, "/api/v1/members/me").andExpect { status { isOk() } }

        markDeleted(member)

        getAs(token, "/api/v1/members/me").expectAccountDeleted()
        getAs(token, "/api/v1/issues").expectAccountDeleted()
        createIssue(token).expectAccountDeleted()
        issuesReportedBy(member) shouldBe 0
    }

    @Test
    fun `should refuse the refresh when the member is deleted`() {
        val member = newMember()
        markDeleted(member)

        refresh(member.tokens.refreshToken).andExpect {
            status { isUnauthorized() }
            jsonPath("$.error") { value("account_deleted") }
            jsonPath("$.message") { value("This account has been deleted") }
            jsonPath("$.accessToken") { doesNotExist() }
        }
    }

    @Test
    @Transactional
    fun `should leave other tokens alone`() {
        val active = newMember()
        val suspended = newMember(MemberStatus.Suspended)
        val admin = newSectorAdmin()
        val grant =
            supportGrantRepository.save(
                SupportGrant.create(
                    id = SupportGrantId.generate(),
                    podId = podId,
                    grantedRole = AdminRole.POD_ADMIN,
                    purpose = "Investigate duplicate issue reports in sector 3",
                    grantedBy = AdminId.fromString(podChiefId),
                    grantedAt = Instant.now(),
                ),
            )
        val grantToken =
            jwtService.generateAccessToken(
                MemberId(grant.id.value),
                grant.grantedRole.toDbValue(),
                JwtService.SCOPE_SUPPORT_GRANT,
            )

        listOf(active.tokens.accessToken, suspended.tokens.accessToken, tokensOf(admin).accessToken, grantToken)
            .forEach { getAs(it, "/api/v1/issues").andExpect { status { isOk() } } }
    }

    @Test
    fun `should answer a login as for an unknown email when the member is deleted`() {
        val member = newMember()
        markDeleted(member)

        fun loginAnswer(email: String): Pair<Int, String> {
            val response =
                postJson("/api/v1/auth/member/login", """{"email":"$email","password":"$secret"}""")
                    .andReturn()
                    .response
            return response.status to response.contentAsString
        }

        loginAnswer(member.email) shouldBe loginAnswer("nobody-${UUID.randomUUID()}@example.com")
    }

    @Test
    fun `should refuse every call when the administrator is deleted`() {
        val admin = newSectorAdmin()
        val tokens = tokensOf(admin)
        val urls =
            listOf(
                "/api/v1/admin/members?sectorId=$sectorId",
                "/api/v1/admin/dashboard?sectorId=$sectorId",
                "/api/v1/admin/reports/heat?sectorId=$sectorId",
                "/api/v1/messages",
                "/api/v1/issues",
            )
        // Only a chief may list administrators, so a sector admin's usual answer there is 403
        val adminsUrl = "/api/v1/admins?sectorId=$sectorId"
        urls.forEach { getAs(tokens.accessToken, it).andExpect { status { isOk() } } }
        getAs(tokens.accessToken, adminsUrl).andExpect { status { isForbidden() } }

        deleteAdmin(admin)

        (urls + adminsUrl).forEach { getAs(tokens.accessToken, it).expectAccountDeleted() }
        refresh(tokens.refreshToken).andExpect {
            status { isUnauthorized() }
            jsonPath("$.error") { value("invalid_token") }
            jsonPath("$.accessToken") { doesNotExist() }
        }
    }

    @Test
    fun `should log in and refresh when the token of a deleted account is in the header`() {
        val deletedAdmin = newSectorAdmin()
        val staleToken = tokensOf(deletedAdmin).accessToken
        deleteAdmin(deletedAdmin)
        val member = newMember()
        val admin = newSectorAdmin()

        listOf(
            "/api/v1/auth/login" to """{"phone":"${member.phone}","pin":"$pin"}""",
            "/api/v1/auth/member/login" to """{"email":"${member.email}","password":"$secret"}""",
            "/api/v1/auth/admin/login" to """{"email":"${admin.email}","password":"$secret"}""",
        ).forEach { (url, body) -> postJson(url, body, staleToken).andExpect { status { isOk() } } }
        refresh(member.tokens.refreshToken, staleToken).andExpect { status { isOk() } }
    }
}
