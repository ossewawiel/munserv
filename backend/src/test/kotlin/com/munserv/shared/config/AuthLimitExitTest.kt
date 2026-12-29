package com.munserv.shared.config

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.PhoneNumber
import com.munserv.auth.service.OtpService
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.ints.shouldBePositive
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import tools.jackson.databind.ObjectMapper
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger

private const val REQUESTS_PER_ADDRESS = 4
private const val FAILURES_PER_ACCOUNT = 3
private const val AUTH = "/api/v1/auth"

/** Proves the second half of exit M1-2 of specs/requirements/v1.md, with small limits. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
@TestPropertySource(
    properties = [
        "munserv.auth-limit.requests-per-address=$REQUESTS_PER_ADDRESS",
        "munserv.auth-limit.failures-per-account=$FAILURES_PER_ACCOUNT",
    ],
)
class AuthLimitExitTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var otpService: OtpService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private data class Operation(
        val method: HttpMethod,
        val path: String,
    )

    /** Shared by all tests: the filter keeps its counts between them, so no address may come back. */
    private companion object {
        val addresses = AtomicInteger()
    }

    private fun newAddress() = "10.1.2.${addresses.incrementAndGet()}"

    private fun call(
        operation: Operation,
        body: String?,
        address: String,
    ): MockHttpServletResponse =
        mockMvc
            .request(operation.method, operation.path) {
                body?.let {
                    contentType = MediaType.APPLICATION_JSON
                    content = it
                }
                with { request -> request.apply { remoteAddr = address } }
            }.andReturn()
            .response

    /** Each call comes from a new address, so that only the limit of the account can stop it. */
    private fun post(
        route: String,
        body: String,
    ): MockHttpServletResponse = call(Operation(HttpMethod.POST, "$AUTH$route"), body, newAddress())

    private fun authOperationsOfTheContract(): List<Operation> {
        val contract = objectMapper.readTree(Path.of("..", "specs", "contracts", "openapi.json").toFile())
        return contract
            .get("paths")
            .properties()
            .filter { (path, _) -> path.startsWith("$AUTH/") }
            .flatMap { (path, item) ->
                item
                    .properties()
                    .map { (key, _) -> HttpMethod.valueOf(key.uppercase()) }
                    .filter { it in HttpMethod.values() }
                    .map { Operation(it, path) }
            }
    }

    private fun MockHttpServletResponse.shouldBeTooManyRequests() {
        status shouldBe 429
        getHeader("Retry-After").shouldNotBeNull().toInt().shouldBePositive()
        objectMapper
            .readTree(contentAsString)
            .at("/error/code")
            .asString() shouldBe "TOO_MANY_REQUESTS"
    }

    private fun assertRightAnswerIsRefusedPastTheLimit(
        route: String,
        right: String,
        wrong: String,
    ) {
        val tries = List(FAILURES_PER_ACCOUNT) { post(route, wrong).status }

        tries shouldBe List(FAILURES_PER_ACCOUNT) { 401 }
        post(route, right).shouldBeTooManyRequests()
    }

    @Test
    fun `should answer 429 on every auth operation of the contract past the limit of one address`() {
        val operations = authOperationsOfTheContract()
        operations.map { it.path } shouldContainAll listOf("$AUTH/login", "$AUTH/admin/login", "$AUTH/verify-otp")

        assertSoftly {
            operations.forEach { operation ->
                withClue(operation) {
                    val address = newAddress()
                    val body = "{}".takeIf { operation.method != HttpMethod.GET }

                    val allowed = List(REQUESTS_PER_ADDRESS) { call(operation, body, address).status }

                    // 404 and 405 would mean that no such operation was called.
                    allowed.shouldNotContainAnyOf(429, 404, 405)
                    call(operation, body, address).shouldBeTooManyRequests()
                }
            }
        }
    }

    @Test
    fun `should answer 429 to the right password of a member past the limit of the account`() {
        val right = """{"email":"john.doe@example.com","password":"member123"}"""
        post("/member/login", right).status shouldBe 200

        assertRightAnswerIsRefusedPastTheLimit("/member/login", right, right.replace("member123", "wrongpassword"))
    }

    @Test
    fun `should answer 429 to the right PIN of a member past the limit of the account`() {
        val phone = "+27831112233"
        val sectorId = jdbc.queryForObject("SELECT id::text FROM sectors LIMIT 1", String::class.java)
        val member =
            """{"phone":"$phone","pin":"4821","firstName":"Thandi","surname":"Nkosi","address":"1 Main Road",
                "sectorId":"$sectorId","latitude":-26.2,"longitude":28.0}"""
        post("/complete-registration", member).status shouldBe 201
        val right = """{"phone":"$phone","pin":"4821"}"""
        post("/login", right).status shouldBe 200

        assertRightAnswerIsRefusedPastTheLimit("/login", right, right.replace("4821", "0000"))
    }

    @Test
    fun `should answer 429 to the right password of an administrator past the limit of the account`() {
        val right = """{"email":"admin@ward42.example.com","password":"admin123"}"""
        post("/admin/login", right).status shouldBe 200

        assertRightAnswerIsRefusedPastTheLimit("/admin/login", right, right.replace("admin123", "wrongpassword"))
    }

    @Test
    fun `should answer 429 to the right one-time code past the limit of the phone number`() {
        val phone = "+27834445566"

        fun body(code: String) = """{"phone":"$phone","code":"$code"}"""
        post("/verify-otp", body(otpService.generate(PhoneNumber.fromString(phone)))).status shouldBe 200
        val code = otpService.generate(PhoneNumber.fromString(phone))
        val wrongCode = if (code == "000000") "111111" else "000000"

        assertRightAnswerIsRefusedPastTheLimit("/verify-otp", body(code), body(wrongCode))
    }
}
