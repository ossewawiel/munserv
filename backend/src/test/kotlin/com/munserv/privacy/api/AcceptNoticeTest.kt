package com.munserv.privacy.api

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.auth.service.JwtService
import com.munserv.shared.config.TestEmailConfig
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val CURRENT = "placeholder-1"
private const val SECTOR = "550e8400-e29b-41d4-a716-446655440001"
private const val CONSENTS = "/api/v1/members/me/consents"
private const val PARALLEL_CALLS = 4

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class AcceptNoticeTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Test
    fun `should name the version to accept until the member accepts it`() {
        val token = tokenOf(insertMember(), "member")

        profile(token).andExpect { jsonPath("$.noticeToAccept") { value(CURRENT) } }
        accept(token).andExpect {
            status { isNoContent() }
            content { string("") }
        }
        profile(token).andExpect { jsonPath("$.noticeToAccept") { doesNotExist() } }
    }

    @Test
    fun `should store one consent when the member accepts twice`() {
        val member = insertMember()
        val token = tokenOf(member, "member")

        accept(token).andExpect { status { isNoContent() } }
        accept(token, language = "af").andExpect { status { isNoContent() } }

        consentsOf(member) shouldBe 1
    }

    @Test
    fun `should store one consent when the member accepts twice at the same time`() {
        val member = insertMember()
        val token = tokenOf(member, "member")
        val start = CyclicBarrier(PARALLEL_CALLS)
        val pool = Executors.newFixedThreadPool(PARALLEL_CALLS)

        val statuses =
            try {
                List(PARALLEL_CALLS) {
                    pool.submit<Int> {
                        start.await(10, TimeUnit.SECONDS)
                        accept(token).andReturn().response.status
                    }
                }.map { it.get(30, TimeUnit.SECONDS) }
            } finally {
                pool.shutdown()
            }

        statuses shouldBe List(PARALLEL_CALLS) { 204 }
        consentsOf(member) shouldBe 1
    }

    @Test
    fun `should refuse a version that is not the current one`() {
        val member = insertMember()
        val token = tokenOf(member, "member")

        listOf("0", "not a version").forEach { version ->
            accept(token, version = version).andExpect {
                status { isConflict() }
                jsonPath("$.error.code") { value("NOTICE_OUTDATED") }
                jsonPath("$.error.message") { value("The privacy notice has changed. Please read it again.") }
            }
        }

        consentsOf(member) shouldBe 0
    }

    @Test
    fun `should refuse an unknown language`() {
        val member = insertMember()

        accept(tokenOf(member, "member"), language = "fr").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }

        consentsOf(member) shouldBe 0
    }

    @Test
    fun `should refuse an administrator and a support grant`() {
        val before = allConsents()
        val grant = supportGrantRepository.save(newGrant())

        try {
            val administrator = tokenOf(insertMember(), "admin")
            val supportGrant =
                jwtService.generateAccessToken(
                    MemberId(grant.id.value),
                    grant.grantedRole.toDbValue(),
                    JwtService.SCOPE_SUPPORT_GRANT,
                )

            listOf(administrator, supportGrant).forEach { token ->
                accept(token).andExpect {
                    status { isForbidden() }
                    jsonPath("$.error.code") { value("FORBIDDEN") }
                }
            }
        } finally {
            SeedPodGrantLock.revokeIfActive(supportGrantRepository, grant.id)
        }

        allConsents() shouldBe before
    }

    private fun newGrant() =
        SupportGrant.create(
            id = SupportGrantId.generate(),
            podId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000"),
            grantedRole = AdminRole.SECTOR_ADMIN,
            purpose = "Check that support cannot accept the notice",
            grantedBy = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031"),
            grantedAt = Instant.now(),
        )

    @Test
    fun `should refuse a call without a token`() {
        accept(null).andExpect {
            status { isUnauthorized() }
            jsonPath("$.error.code") { value("UNAUTHENTICATED") }
        }
    }

    @Test
    fun `should accept a report from a member without a consent`() {
        val member = insertMember()

        mockMvc
            .post("/api/v1/issues") {
                header("Authorization", "Bearer ${tokenOf(member, "member")}")
                contentType = MediaType.APPLICATION_JSON
                content = """{"type":"pothole","sectorId":"$SECTOR","latitude":-26.13,"longitude":27.98}"""
            }.andExpect { status { isCreated() } }

        consentsOf(member) shouldBe 0
    }

    private fun tokenOf(
        member: MemberId,
        role: String,
    ): String = jwtService.generateAccessToken(member, role)

    private fun profile(token: String): ResultActionsDsl =
        mockMvc
            .get("/api/v1/members/me") { header("Authorization", "Bearer $token") }
            .andExpect { status { isOk() } }

    private fun accept(
        token: String?,
        version: String = CURRENT,
        language: String = "en",
    ): ResultActionsDsl =
        mockMvc.post(CONSENTS) {
            token?.let { header("Authorization", "Bearer $it") }
            contentType = MediaType.APPLICATION_JSON
            content = """{"noticeVersion":"$version","language":"$language"}"""
        }

    private fun consentsOf(member: MemberId): Int =
        requireNotNull(jdbc.queryForObject("SELECT count(*) FROM consents WHERE member_id = ?", Int::class.java, member.value))

    private fun allConsents(): Int = requireNotNull(jdbc.queryForObject("SELECT count(*) FROM consents", Int::class.java))

    private fun insertMember(): MemberId {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO members (id, sector_id, email, email_hash, first_name, surname, address, registration_location, status)
            VALUES (?, '$SECTOR', ?, ?, 'Consent', 'Check', '1 Test Street', ST_GeogFromText('POINT(27.98 -26.13)'), 'active')
            """.trimIndent(),
            id,
            "$id@example.com",
            id.toString(),
        )
        return MemberId(id)
    }
}
