package com.munserv.ai.suggestion

import ch.qos.logback.classic.Level
import com.munserv.TestContainersConfig
import com.munserv.ai.FakeClaude
import com.munserv.ai.FakeResponse
import com.munserv.ai.LogCapture
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.shared.types.MemberId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import jakarta.servlet.ServletContext
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.io.File
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.nio.file.Files
import java.time.Duration
import java.util.UUID

private const val TEST_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
private const val POD_CHIEF_ID = "550e8400-e29b-41d4-a716-446655440031"

/** MockMvc never reaches Tomcat, which can write an upload to a file and log the bytes of a request. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class ReportSuggestionOverTheWireTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var servletContext: ServletContext

    private val http = HttpClient.newHttpClient()

    companion object {
        private val fake = FakeClaude()

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("munserv.ai.base-url") { fake.baseUrl }
            registry.add("munserv.ai.key-secret") { TEST_SECRET }
            registry.add("munserv.ai.invented-data-only") { "true" }
        }

        @JvmStatic
        @AfterAll
        fun stop() = fake.close()
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM ai_calls")
        jdbc.update("DELETE FROM ai_accounts")
        jdbc.update("DELETE FROM audit_logs WHERE action::text LIKE 'AI\\_%'")
    }

    private fun request(
        path: String,
        id: UUID,
        role: String,
    ) = HttpRequest
        .newBuilder(URI.create("http://localhost:$port/api/v1$path"))
        .header("Authorization", "Bearer ${jwtService.generateAccessToken(MemberId(id), role)}")

    private fun saveKey() =
        http
            .send(
                request("/pod/ai/key", UUID.fromString(POD_CHIEF_ID), "admin")
                    .header("Content-Type", "application/json")
                    .PUT(BodyPublishers.ofString("""{"key": "sk-ant-test-0000000000000000wXyZ"}"""))
                    .build(),
                BodyHandlers.ofString(),
            ).statusCode() shouldBe 200

    private fun suggestion(member: UUID): HttpRequest {
        val photo = jpegWithExif(640, 480, 1, "2026:12:28 09:15:00", "+02:00", -26.138, 27.9845, "Phone")
        val language = "--B\r\nContent-Disposition: form-data; name=\"language\"\r\n\r\naf\r\n"
        val file = "--B\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n"
        return request("/issues/suggestion", member, "member")
            .header("Content-Type", "multipart/form-data; boundary=B")
            .POST(BodyPublishers.ofByteArray((language + file).toByteArray() + photo + "\r\n--B--\r\n".toByteArray()))
            .build()
    }

    /** The files that Tomcat and ImageIO make for a picture. */
    private fun files(): List<String> {
        val tomcat = servletContext.getAttribute(ServletContext.TEMPDIR) as File
        val uploads = Files.walk(tomcat.toPath()).use { all -> all.filter { Files.isRegularFile(it) }.map { it.toString() }.toList() }
        val pictures = File(System.getProperty("java.io.tmpdir")).list().orEmpty().filter { it.startsWith("imageio") }
        return uploads + pictures
    }

    @Test
    fun `should keep the photo out of files and logs, also while the service thinks`() {
        saveKey()
        val member = UUID.randomUUID()
        fake.answerWith(FakeResponse(answer = """{"type":"pothole","description":"'n zQrArE gat."}""", delay = Duration.ofSeconds(1)))
        val before = files()
        val seen = mutableSetOf<String>()

        val (response, log) =
            LogCapture(Level.DEBUG).use { capture ->
                val answer = http.sendAsync(suggestion(member), BodyHandlers.ofString())
                while (!answer.isDone) seen += files()
                val response: HttpResponse<String> = answer.get()
                response to capture.text()
            }

        response.statusCode() shouldBe 200
        response.body() shouldBe """{"type":"pothole","description":"'n zQrArE gat."}"""
        (seen + files() - before.toSet()).shouldBeEmpty()
        log shouldNotContain "zQrArE"
        log shouldNotContain member.toString()
    }

    // An upload stays in memory, so one that nobody asked for must not be read
    @Test
    fun `should refuse an anonymous upload without waiting for the rest of it`() {
        val size = 4_000_000
        val head =
            "POST /uploads/x HTTP/1.1\r\nHost: localhost\r\nContent-Type: multipart/form-data; boundary=B\r\n" +
                "Content-Length: $size\r\n\r\n--B\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\n\r\n"

        val status =
            Socket("localhost", port).use { socket ->
                socket.soTimeout = Duration.ofSeconds(10).toMillis().toInt()
                socket.getOutputStream().apply {
                    write(head.toByteArray() + ByteArray(size / 2))
                    flush()
                }
                requireNotNull(socket.getInputStream().bufferedReader().readLine()).split(" ")[1].toInt()
            }

        status shouldBeInRange 400..499
    }
}
