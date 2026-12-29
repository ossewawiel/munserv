package com.munserv.ai.api

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxyUtil
import ch.qos.logback.core.read.ListAppender
import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.support.SeedPodGrantLock
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.repository.SupportGrantRepository
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.request
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.util.UUID

private const val TEST_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
private const val POD_ID = "550e8400-e29b-41d4-a716-446655440000"
private const val POD_CHIEF_ID = "550e8400-e29b-41d4-a716-446655440031"
private const val ACCOUNT = "/api/v1/pod/ai"
private const val KEY = "$ACCOUNT/key"
private const val LIMIT = "$ACCOUNT/limit"
private const val KEY_TEST = "$KEY/test"
private const val RARE_PART = "zQrArEtExT7"
private const val RARE_KEY = "sk-ant-$RARE_PART-0000000000-wXyZ"

/** Keeps every log line of every logger, down to TRACE. */
private class LogCapture : AutoCloseable {
    private val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
    private val previous = root.level
    private val appender = ListAppender<ILoggingEvent>().apply { start() }

    init {
        root.level = Level.TRACE
        root.addAppender(appender)
    }

    fun text(): String =
        appender.list.toList().joinToString("\n") { event ->
            event.formattedMessage + event.throwableProxy?.let { ThrowableProxyUtil.asString(it) }.orEmpty()
        }

    override fun close() {
        root.detachAppender(appender)
        root.level = previous
    }
}

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@TestPropertySource(properties = ["munserv.ai.key-secret=$TEST_SECRET", "munserv.ai.invented-data-only=true"])
@ResourceLock(SeedPodGrantLock.KEY)
class AiAccountTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    private fun token(
        id: String,
        role: String = "admin",
    ) = jwtService.generateAccessToken(MemberId(UUID.fromString(id)), role)

    private val podChief get() = token(POD_CHIEF_ID)

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM ai_calls")
        jdbc.update("DELETE FROM ai_accounts")
        jdbc.update("DELETE FROM audit_logs WHERE action::text LIKE 'AI\\_%'")
    }

    private fun call(
        method: HttpMethod,
        path: String,
        body: String? = null,
        token: String = podChief,
    ): ResultActionsDsl =
        mockMvc.request(method, path) {
            header("Authorization", "Bearer $token")
            if (body != null) {
                contentType = MediaType.APPLICATION_JSON
                content = body
            }
        }

    private fun save(key: String = RARE_KEY) = call(HttpMethod.PUT, KEY, """{"key": "$key"}""")

    private fun setLimit(limit: String) = call(HttpMethod.PUT, LIMIT, """{"dailyLimitUsd": $limit}""")

    private fun ResultActionsDsl.body(): String = andReturn().response.contentAsString

    // As text, so that two snapshots compare the bytes and not the arrays
    private fun rows() = jdbc.queryForList("SELECT a::text FROM ai_accounts a", String::class.java)

    private fun auditRows() =
        jdbc.queryForList(
            "SELECT action::text AS action, actor_type, actor_email, details::text AS details " +
                "FROM audit_logs WHERE action::text LIKE 'AI\\_%' ORDER BY created_at",
        )

    @Test
    fun `should let the pod chief save, replace and remove a key and set the limit`() {
        call(HttpMethod.GET, ACCOUNT).andExpect {
            status { isOk() }
            jsonPath("$.key.state") { value("none") }
            jsonPath("$.key.lastFour") { doesNotExist() }
            jsonPath("$.key.savedAt") { doesNotExist() }
            jsonPath("$.canSaveKey") { value(true) }
            jsonPath("$.spentTodayUsd") { value(0.0) }
            jsonPath("$.helpers.on") { value(false) }
            jsonPath("$.helpers.reason") { value("no_key") }
            content { string(org.hamcrest.Matchers.containsString("\"dailyLimitUsd\":1.00")) }
        }

        save("  sk-ant-test-0000000000000000wXyZ  ").andExpect {
            status { isOk() }
            jsonPath("$.key.state") { value("ready") }
            jsonPath("$.key.lastFour") { value("wXyZ") }
            jsonPath("$.key.savedAt") { exists() }
            jsonPath("$.dailyLimitUsd") { value(1.0) }
        }
        save("sk-ant-test-0000000000000000aBcD").andExpect { jsonPath("$.key.lastFour") { value("aBcD") } }

        setLimit("0.10").andExpect { jsonPath("$.dailyLimitUsd") { value(0.1) } }
        setLimit("100.00").andExpect { jsonPath("$.dailyLimitUsd") { value(100.0) } }

        call(HttpMethod.DELETE, KEY).andExpect {
            status { isOk() }
            jsonPath("$.key.state") { value("none") }
            jsonPath("$.dailyLimitUsd") { value(100.0) }
        }
    }

    @Test
    fun `should answer 400 and keep the account when the key or the limit is not valid`() {
        val badKeys = listOf("", "sk-ant-short", "sk-xyz-0000000000000000", "sk-ant-0000000000 000000000", "sk-ant-" + "a".repeat(294))

        badKeys.forEach {
            save(it).andExpect {
                status { isBadRequest() }
                jsonPath("$.error.code") { value("VALIDATION_ERROR") }
            }
        }
        listOf("0.09", "100.01", "0.105", "1e1000000000", "null").forEach {
            setLimit(it).andExpect {
                status { isBadRequest() }
                jsonPath("$.error.code") { value("VALIDATION_ERROR") }
            }
        }
        rows().shouldBeEmpty()
        auditRows().shouldBeEmpty()
    }

    @Test
    fun `should answer 403 and change nothing when anyone but the pod chief calls`() {
        save().andExpect { status { isOk() } }
        val grant =
            supportGrantRepository.save(
                SupportGrant.create(
                    id = SupportGrantId.generate(),
                    podId = PodId.fromString(POD_ID),
                    grantedRole = AdminRole.POD_ADMIN,
                    purpose = "Investigate a question about the AI account",
                    grantedBy = AdminId.fromString(POD_CHIEF_ID),
                    grantedAt = Instant.now(),
                ),
            )
        val supportToken =
            jwtService.generateAccessToken(
                MemberId(grant.id.value),
                grant.grantedRole.toDbValue(),
                JwtService.SCOPE_SUPPORT_GRANT,
            )
        val others =
            listOf("032", "033", "034", "020").map { token("550e8400-e29b-41d4-a716-446655440$it") } +
                token(UUID.randomUUID().toString(), "member") +
                supportToken
        val before = rows() to auditRows()

        others.forEach { other ->
            call(HttpMethod.GET, ACCOUNT, token = other).andExpect { status { isForbidden() } }
            call(HttpMethod.PUT, KEY, """{"key": "$RARE_KEY"}""", other).andExpect { status { isForbidden() } }
            call(HttpMethod.DELETE, KEY, token = other).andExpect { status { isForbidden() } }
            call(HttpMethod.POST, KEY_TEST, token = other).andExpect { status { isForbidden() } }
            call(HttpMethod.PUT, LIMIT, """{"dailyLimitUsd": 2}""", other).andExpect { status { isForbidden() } }
        }

        (rows() to auditRows()) shouldBe before
        jdbc.update("DELETE FROM support_grants WHERE id = ?", grant.id.value)
    }

    @Test
    fun `should tell the pod chief today's cost, the state of the helpers and what a test found`() {
        call(HttpMethod.POST, KEY_TEST).andExpect {
            status { isOk() }
            content { json("{\"result\": \"no_key\"}", JsonCompareMode.STRICT) }
        }

        save().andExpect { status { isOk() } }
        jdbc.update(
            "INSERT INTO ai_calls (id, pod_id, helper, model, day, reserved_nano_usd, cost_nano_usd) " +
                "SELECT gen_random_uuid(), id, 'photo_check', 'claude-haiku-5-5', (now() AT TIME ZONE 'Africa/Johannesburg')::date, " +
                "2000000, 137000 FROM pods WHERE id = ?::uuid",
            POD_ID,
        )
        call(HttpMethod.GET, ACCOUNT).andExpect {
            status { isOk() }
            jsonPath("$.spentTodayUsd") { value(0.000137) }
            jsonPath("$.helpers.on") { value(true) }
            jsonPath("$.helpers.reason") { doesNotExist() }
        }

        jdbc.update("UPDATE ai_accounts SET key_refused_at = now()")
        call(HttpMethod.GET, ACCOUNT).andExpect { jsonPath("$.key.state") { value("refused") } }
    }

    @Test
    fun `should store the key only encrypted, with a new nonce each time`() {
        save().andExpect { status { isOk() } }
        val first = jdbc.queryForMap("SELECT key_nonce, key_ciphertext FROM ai_accounts")
        save().andExpect { status { isOk() } }
        val second = jdbc.queryForMap("SELECT key_nonce, key_ciphertext FROM ai_accounts")

        (first["key_nonce"] as ByteArray).size shouldBe 12
        // AES-GCM adds a tag of 16 bytes
        (first["key_ciphertext"] as ByteArray).size shouldBe RARE_KEY.length + 16
        String(first["key_ciphertext"] as ByteArray, Charsets.ISO_8859_1) shouldNotContain RARE_PART
        (first["key_nonce"] as ByteArray).toList() shouldNotBe (second["key_nonce"] as ByteArray).toList()
        (first["key_ciphertext"] as ByteArray).toList() shouldNotBe (second["key_ciphertext"] as ByteArray).toList()
    }

    @Test
    fun `should show no more than the last four characters in answers, logs and the database`() {
        val (answers, log) =
            LogCapture().use { capture ->
                val answers =
                    listOf(
                        save().body(),
                        call(HttpMethod.GET, ACCOUNT).body(),
                        setLimit("2.50").body(),
                        save("$RARE_KEY with space").body(),
                        call(HttpMethod.PUT, KEY, """{"key": $RARE_KEY}""").body(),
                        call(HttpMethod.PUT, KEY, """{"key": ["$RARE_KEY"]}""").body(),
                        call(HttpMethod.PUT, KEY, "\"$RARE_KEY\"").body(),
                        call(HttpMethod.PUT, LIMIT, """{"dailyLimitUsd": "$RARE_KEY"}""").body(),
                        call(HttpMethod.DELETE, KEY).body(),
                        save().body(),
                    )
                answers to capture.text()
            }

        log shouldNotContain RARE_PART
        answers.forEach { it shouldNotContain RARE_PART }
        columnsHolding(RARE_PART).shouldBeEmpty()
        auditRows().forEach { it.toString() shouldNotContain "wXyZ" }
    }

    /** Every column of every table that holds the text, as text or as the bytes of a BYTEA. */
    private fun columnsHolding(text: String): List<String> {
        val hex = text.toByteArray().joinToString("") { "%02x".format(it) }
        return jdbc
            .queryForList("SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = 'public'")
            .map { it["table_name"] as String to it["column_name"] as String }
            .filter { (table, column) ->
                jdbc.queryForObject(
                    "SELECT count(*) FROM \"$table\" WHERE \"$column\"::text LIKE ? OR \"$column\"::text LIKE ?",
                    Long::class.java,
                    "%$text%",
                    "%$hex%",
                ) != 0L
            }.map { (table, column) -> "$table.$column" }
    }

    @Test
    fun `should say unreadable after the secret was replaced, and mend when the key is saved again`() {
        save().andExpect { status { isOk() } }
        // A changed byte fails the check of AES-GCM in the same way as another secret does
        jdbc.update("UPDATE ai_accounts SET key_ciphertext = set_byte(key_ciphertext, 0, get_byte(key_ciphertext, 0) # 1)")

        call(HttpMethod.GET, ACCOUNT).andExpect {
            status { isOk() }
            jsonPath("$.key.state") { value("unreadable") }
            jsonPath("$.key.lastFour") { value("wXyZ") }
        }
        save().andExpect { jsonPath("$.key.state") { value("ready") } }
    }

    @Test
    fun `should write one audit row with the pod chief as actor for each change`() {
        save().andExpect { status { isOk() } }
        save("sk-ant-test-0000000000000000aBcD").andExpect { status { isOk() } }
        setLimit("2.5").andExpect { status { isOk() } }
        call(HttpMethod.DELETE, KEY).andExpect { status { isOk() } }
        // Nothing is left to remove
        call(HttpMethod.DELETE, KEY).andExpect { status { isOk() } }

        val rows = auditRows()
        rows.map { it["action"] } shouldBe listOf("AI_KEY_SAVED", "AI_KEY_SAVED", "AI_LIMIT_CHANGED", "AI_KEY_REMOVED")
        rows.forEach {
            it["actor_type"] shouldBe "POD_CHIEF"
            it["actor_email"] shouldBe "podchief@munserv.local"
        }
        rows.filter { it["action"] != "AI_LIMIT_CHANGED" }.forEach { it["details"] shouldBe null }
        rows.single { it["action"] == "AI_LIMIT_CHANGED" }["details"] shouldBe
            """{"newDailyLimitUsd": "2.50", "oldDailyLimitUsd": "1.00"}"""
    }
}

/** The default of the tests and of a new pod: no `AI_KEY_SECRET`. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class AiAccountWithoutSecretTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Test
    fun `should start and answer 409 secret_missing when a key is saved`() {
        val token = jwtService.generateAccessToken(MemberId(UUID.fromString(POD_CHIEF_ID)), "admin")

        mockMvc
            .request(HttpMethod.PUT, KEY) {
                header("Authorization", "Bearer $token")
                contentType = MediaType.APPLICATION_JSON
                content = """{"key": "$RARE_KEY"}"""
            }.andExpect {
                status { isConflict() }
                jsonPath("$.error.code") { value("CONFLICT") }
                jsonPath("$.error.details.reason") { value("secret_missing") }
            }
        mockMvc
            .request(HttpMethod.GET, ACCOUNT) { header("Authorization", "Bearer $token") }
            .andExpect {
                status { isOk() }
                jsonPath("$.canSaveKey") { value(false) }
                jsonPath("$.key.state") { value("none") }
            }
        jdbc.queryForObject("SELECT count(*) FROM ai_accounts", Long::class.java) shouldBe 0L
    }
}

/** MockMvc never reaches Tomcat, which can log the raw bytes of a request. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@TestPropertySource(properties = ["munserv.ai.key-secret=$TEST_SECRET"])
class AiAccountOverTheWireTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM ai_accounts")
        jdbc.update("DELETE FROM audit_logs WHERE action::text LIKE 'AI\\_%'")
    }

    @Test
    fun `should log nothing of a key that arrives over a real port`() {
        val token = jwtService.generateAccessToken(MemberId(UUID.fromString(POD_CHIEF_ID)), "admin")
        val request =
            HttpRequest
                .newBuilder(URI.create("http://localhost:$port$KEY"))
                .header("Authorization", "Bearer $token")
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString("""{"key": "$RARE_KEY"}"""))
                .build()

        val (response, log) =
            LogCapture().use { capture ->
                val response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString())
                response to capture.text()
            }

        response.statusCode() shouldBe 200
        response.body() shouldNotContain RARE_PART
        log shouldNotContain RARE_PART
    }
}
