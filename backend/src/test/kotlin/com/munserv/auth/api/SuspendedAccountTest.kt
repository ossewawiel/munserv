package com.munserv.auth.api

import com.munserv.TestContainersConfig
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
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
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
import org.springframework.test.web.servlet.post
import java.util.UUID

/** A token of a suspended member is refused for as long as the member is suspended. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
class SuspendedAccountTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val sectorId = "550e8400-e29b-41d4-a716-446655440001"

    private class TestMember(
        val id: MemberId,
        val tokens: TokenPair,
    )

    private fun newMember(): TestMember {
        val id = MemberId.generate()
        val email = "suspended-account-${id.value}@example.com"
        val phone = "+2783${(1_000_000..9_999_999).random()}"
        memberRepository.save(
            Member(
                id = id,
                sectorId = SectorId(UUID.fromString(sectorId)),
                email = email,
                emailHash = requireNotNull(Email.fromStringOrNull(email)).hash(),
                passwordHash = Password.hash("Member456"),
                mustChangePassword = false,
                phoneHash = PhoneNumber.fromString(phone).hash(),
                pinHash = Pin.fromString("4826").hash(),
                phone = phone,
                firstName = "Test",
                surname = "Member",
                address = "1 Main Street",
                registrationLocation = GeoPoint(-26.135, 27.98),
                status = MemberStatus.Active,
            ),
        )
        return TestMember(id, jwtService.generateTokenPair(id, "member"))
    }

    private fun setStatus(
        member: TestMember,
        status: String,
    ) {
        jdbcTemplate.update("UPDATE members SET status = ?::member_status WHERE id = ?", status, member.id.value)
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

    private fun ResultActionsDsl.expectAccountSuspended() {
        andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("ACCOUNT_SUSPENDED") }
            jsonPath("$.error.message") { value("This account is suspended") }
        }
    }

    private fun issuesReportedBy(member: TestMember): Int =
        requireNotNull(
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM issues WHERE reporter_id = ?", Int::class.java, member.id.value),
        )

    @Test
    fun `should refuse every call when the member is suspended`() {
        val member = newMember()
        val token = member.tokens.accessToken
        getAs(token, "/api/v1/members/me").andExpect { status { isOk() } }

        setStatus(member, "suspended")

        getAs(token, "/api/v1/members/me").expectAccountSuspended()
        getAs(token, "/api/v1/issues").expectAccountSuspended()
        createIssue(token).expectAccountSuspended()
        issuesReportedBy(member) shouldBe 0
    }

    @Test
    fun `should refuse the refresh when the member is suspended`() {
        val member = newMember()
        setStatus(member, "suspended")

        refresh(member.tokens.refreshToken, member.tokens.accessToken).andExpect {
            status { isForbidden() }
            jsonPath("$.error") { value("account_suspended") }
            jsonPath("$.message") { value("Your account has been suspended") }
            jsonPath("$.accessToken") { doesNotExist() }
        }
    }

    @Test
    fun `should accept the same tokens when the member is active again`() {
        val member = newMember()
        setStatus(member, "suspended")
        getAs(member.tokens.accessToken, "/api/v1/members/me").expectAccountSuspended()

        setStatus(member, "active")

        getAs(member.tokens.accessToken, "/api/v1/members/me").andExpect { status { isOk() } }
        refresh(member.tokens.refreshToken).andExpect { status { isOk() } }
    }

    @Test
    fun `should leave an administrator token alone when its subject is a suspended member`() {
        val member = newMember()
        setStatus(member, "suspended")
        val adminToken = jwtService.generateAccessToken(member.id, "admin")

        getAs(adminToken, "/api/v1/issues").andExpect { status { isOk() } }
    }
}
