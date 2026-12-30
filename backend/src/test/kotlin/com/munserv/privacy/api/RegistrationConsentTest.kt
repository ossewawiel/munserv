package com.munserv.privacy.api

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Email
import com.munserv.privacy.service.PrivacyNoticeService
import com.munserv.shared.config.TestEmailConfig
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test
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
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
class RegistrationConsentTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var notices: PrivacyNoticeService

    private val currentVersion get() = notices.currentVersion.value

    @Test
    fun `should store the consent with the member when the current version is sent`() {
        val email = newEmail()
        val before = Instant.now().truncatedTo(ChronoUnit.SECONDS)

        register(email, "noticeVersion" to currentVersion, "noticeLanguage" to "zu")
            .andExpect { status { isCreated() } }

        val consent = consentsOf(requireNotNull(memberIdOf(email))).also { it shouldHaveSize 1 }.single()
        consent["notice_version"] shouldBe currentVersion
        consent["notice_language"] shouldBe "zu"
        val acceptedAt = (consent["accepted_at"] as Timestamp).toInstant()
        (acceptedAt >= before && acceptedAt <= Instant.now()) shouldBe true
    }

    @Test
    fun `should store neither member nor consent when the version is outdated`() {
        val email = newEmail()
        val consentsBefore = consentCount()

        register(email, "noticeVersion" to "0", "noticeLanguage" to "en")
            .andExpect {
                status { isConflict() }
                jsonPath("$.error") { value("notice_outdated") }
                jsonPath("$.message") { value("The privacy notice has changed. Please read it again.") }
            }

        memberIdOf(email) shouldBe null
        consentCount() shouldBe consentsBefore
    }

    @Test
    fun `should answer notice_outdated when the email is already registered and the version is outdated`() {
        val email = newEmail()
        register(email).andExpect { status { isCreated() } }

        register(email, "noticeVersion" to "0", "noticeLanguage" to "en")
            .andExpect {
                status { isConflict() }
                jsonPath("$.error") { value("notice_outdated") }
            }
    }

    @ParameterizedTest
    @ValueSource(strings = ["not a version", ""])
    fun `should answer notice_outdated when the version cannot be a version`(version: String) {
        val email = newEmail()

        register(email, "noticeVersion" to version, "noticeLanguage" to "en")
            .andExpect {
                status { isConflict() }
                jsonPath("$.error") { value("notice_outdated") }
            }

        memberIdOf(email) shouldBe null
    }

    @ParameterizedTest
    @ValueSource(strings = ["noticeVersion", "noticeLanguage"])
    fun `should refuse the request when only one notice field is sent`(field: String) {
        val email = newEmail()
        val value = if (field == "noticeVersion") currentVersion else "en"

        register(email, field to value).andExpect { status { isBadRequest() } }

        memberIdOf(email) shouldBe null
    }

    @Test
    fun `should refuse the request when the language is unknown`() {
        val email = newEmail()

        register(email, "noticeVersion" to currentVersion, "noticeLanguage" to "fr")
            .andExpect { status { isBadRequest() } }

        memberIdOf(email) shouldBe null
    }

    @Test
    fun `should register without a consent when no notice field is sent`() {
        val email = newEmail()

        register(email).andExpect { status { isCreated() } }

        val memberId = memberIdOf(email)
        memberId shouldNotBe null
        consentsOf(requireNotNull(memberId)).shouldBeEmpty()
    }

    @Test
    fun `should delete the consent when the registration is rejected`() {
        val email = newEmail()
        register(email, "noticeVersion" to currentVersion, "noticeLanguage" to "af")
            .andExpect { status { isCreated() } }
        val memberId = requireNotNull(memberIdOf(email))

        mockMvc
            .delete("/api/v1/admin/members/$memberId") { header("Authorization", "Bearer ${adminToken()}") }
            .andExpect { status { isNoContent() } }

        memberIdOf(email) shouldBe null
        consentsOf(memberId).shouldBeEmpty()
    }

    private fun newEmail() = "consent-${UUID.randomUUID()}@example.com"

    private fun register(
        email: String,
        vararg notice: Pair<String, String>,
    ): ResultActionsDsl {
        val body =
            mapOf(
                "email" to email,
                "firstName" to "Consent",
                "surname" to "Check",
                "phone" to "+27820001122",
                "address" to "1 Test Street",
                "latitude" to -26.13,
                "longitude" to 27.98,
                "sectorId" to "550e8400-e29b-41d4-a716-446655440001",
            ) + notice
        return mockMvc.post("/api/v1/auth/register/web") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(body)
        }
    }

    private fun memberIdOf(email: String): UUID? =
        jdbc
            .queryForList("SELECT id FROM members WHERE email_hash = ?", UUID::class.java, Email.fromString(email).hash())
            .firstOrNull()

    private fun consentsOf(memberId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList("SELECT notice_version, notice_language, accepted_at FROM consents WHERE member_id = ?", memberId)

    private fun consentCount(): Int? = jdbc.queryForObject("SELECT COUNT(*) FROM consents", Int::class.java)

    private fun adminToken(): String {
        val response =
            mockMvc
                .post("/api/v1/auth/admin/login") {
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(mapOf("email" to "admin@ward42.example.com", "password" to "admin123"))
                }.andReturn()
                .response.contentAsString
        return objectMapper
            .readTree(response)
            .get("tokens")
            .get("accessToken")
            .asText()
    }
}
