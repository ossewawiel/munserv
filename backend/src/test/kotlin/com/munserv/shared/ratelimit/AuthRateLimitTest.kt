package com.munserv.shared.ratelimit

import com.munserv.TestContainersConfig
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.net.URI
import java.util.UUID

@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "munserv.auth-limit.requests-per-address=60",
        "munserv.auth-limit.failures-per-account=5",
    ],
)
class AuthRateLimitTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    private val adminLogin = "/api/v1/auth/admin/login"
    private val memberPinLogin = "/api/v1/auth/login"

    private fun newAddress() = "10.${(0..255).random()}.${(0..255).random()}.${(1..254).random()}"

    private fun newEmail() = "limit-${UUID.randomUUID()}@example.com"

    private fun newPhone() = "+2783${(1_000_000..9_999_999).random()}"

    private fun send(
        path: String,
        body: String,
        address: String,
    ): ResultActionsDsl =
        mockMvc.post(URI.create(path)) {
            contentType = MediaType.APPLICATION_JSON
            content = body
            with { request -> request.apply { remoteAddr = address } }
        }

    private fun emailBody(
        email: String,
        password: String = "wrongpassword",
    ) = """{"email":"$email","password":"$password"}"""

    private fun phoneBody(phone: String) = """{"phone":"$phone","pin":"0000"}"""

    private fun failFiveTimes(
        path: String,
        body: String,
        address: String,
    ) = repeat(5) { send(path, body, address).andExpect { status { isUnauthorized() } } }

    @Test
    fun `should answer 429 even with the right password after five failures`() {
        val address = newAddress()
        val email = "admin@ward42.example.com"
        failFiveTimes(adminLogin, emailBody(email), address)

        send(adminLogin, emailBody(email, "admin123"), address).andExpect { status { isTooManyRequests() } }
        send(adminLogin, emailBody("  ${email.uppercase()} ", "admin123"), newAddress())
            .andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `should clear the count after a success and leave other accounts and routes alone`() {
        val address = newAddress()
        val email = "wardadmin@munserv.local"
        repeat(4) { send(adminLogin, emailBody(email), address).andExpect { status { isUnauthorized() } } }
        send(adminLogin, emailBody(email, "wardadmin123"), address).andExpect { status { isOk() } }

        failFiveTimes(adminLogin, emailBody(email), address)
        send(adminLogin, emailBody(email), address).andExpect { status { isTooManyRequests() } }

        send(adminLogin, emailBody("podadmin@munserv.local", "podadmin123"), address).andExpect { status { isOk() } }
        send("/api/v1/auth/member/login", emailBody(email), address).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `should answer 429 to the 61st request of one address in a minute`() {
        val address = newAddress()
        repeat(60) { send(adminLogin, emailBody(newEmail()), address).andExpect { status { isUnauthorized() } } }

        send(adminLogin, emailBody(newEmail()), address).andExpect { status { isTooManyRequests() } }
        send(adminLogin, emailBody(newEmail()), newAddress()).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `should answer the standard body and a Retry-After header with the 429`() {
        val address = newAddress()
        val body = emailBody(newEmail())
        failFiveTimes(adminLogin, body, address)

        val response =
            send(adminLogin, body, address)
                .andExpect {
                    status { isTooManyRequests() }
                    jsonPath("$.error.code") { value("TOO_MANY_REQUESTS") }
                    jsonPath("$.error.message") { value("Too many tries. Wait a few minutes and try again.") }
                    jsonPath("$.error.details.retryAfterSeconds") { isNumber() }
                    header { exists("Retry-After") }
                }.andReturn()
                .response
        val retryAfter = requireNotNull(response.getHeader("Retry-After"))
        assert(retryAfter.toInt() in 1..900)
        assert(response.contentAsString.contains("\"retryAfterSeconds\":$retryAfter"))
    }

    @Test
    fun `should count a phone number with and without plus as one account`() {
        val address = newAddress()
        val phone = newPhone()
        failFiveTimes(memberPinLogin, phoneBody(phone), address)

        send(memberPinLogin, phoneBody(phone.removePrefix("+")), address).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `should not limit routes outside the auth routes`() {
        val address = newAddress()

        repeat(70) {
            mockMvc
                .get("/api/v1/sectors") { with { request -> request.apply { remoteAddr = address } } }
                .andExpect { status { isOk() } }
        }
    }

    @Test
    fun `should keep the phone limit when an unused email field is added`() {
        val address = newAddress()
        val phone = newPhone()
        failFiveTimes(memberPinLogin, phoneBody(phone), address)

        send(memberPinLogin, """{"email":"${newEmail()}","phone":"$phone","pin":"0000"}""", address)
            .andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `should keep the limit when the path is percent-encoded`() {
        val address = newAddress()
        val body = emailBody(newEmail())
        failFiveTimes(adminLogin, body, address)

        send("/api/v1/%61uth/admin/%6Cogin", body, address).andExpect { status { isTooManyRequests() } }
    }

    private fun sendAs(
        path: String,
        type: String,
        body: ByteArray,
        address: String,
    ): ResultActionsDsl =
        mockMvc.post(path) {
            header("Content-Type", type)
            content = body
            with { request -> request.apply { remoteAddr = address } }
        }

    @Test
    fun `should not check the password of a body that only the controller can read`() {
        val address = newAddress()
        val start = """{"email":"${newEmail()}","password":"wrongpassword","x":""""
        val body = start.toByteArray() + 0xFF.toByte() + "\"}".toByteArray()

        repeat(6) {
            sendAs(adminLogin, "application/json;charset=ISO-8859-1", body, address)
                .andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun `should answer 400 to a body that is not JSON`() {
        send(adminLogin, "email: ${newEmail()}\npassword: wrongpassword", newAddress()).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }
    }

    @Test
    fun `should answer 400 to a charset other than UTF-8`() {
        val body = emailBody(newEmail()).toByteArray()

        sendAs(adminLogin, "application/json;charset=ISO-8859-1", body, newAddress()).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }
    }

    @Test
    fun `should let an empty body pass`() {
        mockMvc
            .post("/api/v1/auth/logout") { with { request -> request.apply { remoteAddr = newAddress() } } }
            .andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `should answer 400 to an auth body over 8 KB`() {
        send(adminLogin, emailBody(newEmail(), "x".repeat(9000)), newAddress()).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }
    }
}
