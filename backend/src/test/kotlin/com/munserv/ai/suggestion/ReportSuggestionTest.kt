package com.munserv.ai.suggestion

import ch.qos.logback.classic.Level
import com.munserv.TestContainersConfig
import com.munserv.ai.FakeClaude
import com.munserv.ai.FakeResponse
import com.munserv.ai.LogCapture
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.photos.service.PhotoFormat
import com.munserv.shared.types.MemberId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.mock.web.MockMultipartFile
import org.springframework.mock.web.MockPart
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import javax.imageio.ImageIO

private const val TEST_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
private const val SECTOR_ID = "550e8400-e29b-41d4-a716-446655440001"
private const val POD_CHIEF_ID = "550e8400-e29b-41d4-a716-446655440031"
private const val ROUTE = "/api/v1/issues/suggestion"
private const val HELPERS = "/api/v1/ai-helpers"
private const val CALLS_AT_ONCE = 30
private const val TEXT = "A deep zQrArE pothole in the left lane."

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class ReportSuggestionTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var s3: S3Client

    private fun storedFileNames(): Set<String> =
        s3
            .listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(TestContainersConfig.PHOTO_BUCKET).build())
            .contents()
            .map { it.key() }
            .toSet()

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

    private val podChief get() = token(UUID.fromString(POD_CHIEF_ID), "admin")

    @BeforeEach
    fun saveKey() {
        fake.reset()
        mockMvc
            .put("/api/v1/pod/ai/key") {
                header("Authorization", "Bearer $podChief")
                contentType = MediaType.APPLICATION_JSON
                content = """{"key": "sk-ant-test-0000000000000000wXyZ"}"""
            }.andExpect { status { isOk() } }
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM ai_calls")
        jdbc.update("DELETE FROM ai_accounts")
    }

    private fun token(
        id: UUID,
        role: String,
    ) = jwtService.generateAccessToken(MemberId(id), role)

    private fun newMember(): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO members (id, sector_id, email, email_hash, must_change_password, phone, first_name, surname, " +
                "address, registration_location, status) VALUES (?, ?::uuid, ?, ?, false, '+27821234567', 'Sug', 'Member', " +
                "'1 Test Street', ST_SetSRID(ST_MakePoint(28.02, -26.13), 4326)::geography, 'active')",
            id,
            SECTOR_ID,
            "$id@example.com",
            "hash-$id",
        )
        return id
    }

    private fun photo(): ByteArray =
        jpegWithExif(
            width = 640,
            height = 480,
            orientation = 1,
            takenAt = "2026:12:28 09:15:00",
            offset = "+02:00",
            latitude = -26.138,
            longitude = 27.9845,
            model = "Phone",
        )

    private fun image(
        width: Int,
        height: Int,
        format: String,
    ): ByteArray =
        ByteArrayOutputStream()
            .also { ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, it) }
            .toByteArray()

    private fun suggest(
        token: String? = token(newMember(), "member"),
        language: String? = "en",
        bytes: ByteArray? = photo(),
    ): MockHttpServletResponse {
        val request = MockMvcRequestBuilders.multipart(ROUTE)
        bytes?.let { request.file(MockMultipartFile("file", "photo.jpg", "image/jpeg", it)) }
        language?.let { request.part(MockPart("language", it.toByteArray())) }
        token?.let { request.header("Authorization", "Bearer $it") }
        return mockMvc.perform(request).andReturn().response
    }

    private fun serviceSays(
        type: String = "pothole",
        description: String = TEXT,
    ) = fake.answerWith(FakeResponse(answer = """{"type":"$type","description":"$description"}"""))

    private fun MockHttpServletResponse.shouldBeNothing() {
        status shouldBe 204
        contentAsString shouldBe ""
    }

    private fun onAnswer(): String =
        mockMvc
            .get(HELPERS) { header("Authorization", "Bearer ${token(newMember(), "member")}") }
            .andReturn()
            .response.contentAsString

    // AC1
    @Test
    fun `should give a type and a description in the language asked for`() {
        serviceSays()

        mapOf("en" to "English", "af" to "Afrikaans", "zu" to "isiZulu").forEach { (language, name) ->
            val answer = suggest(language = language)

            answer.status shouldBe 200
            answer.contentAsString shouldBe """{"type":"pothole","description":"$TEXT"}"""
            fake.requests.last().body shouldContain name
        }
        fake.requests.last().body shouldContain "number plates"
    }

    @Test
    fun `should answer 400 and ask nothing when the picture or the language is not valid`() {
        val answers =
            listOf(
                suggest(bytes = "no image".toByteArray()),
                suggest(bytes = image(64, 48, "gif")),
                suggest(bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0, 0)),
                suggest(bytes = null),
                suggest(language = "fr"),
                suggest(language = null),
            )

        answers.forEach {
            it.status shouldBe 400
            it.contentAsString shouldContain "VALIDATION_ERROR"
        }
        fake.requests.shouldBeEmpty()
    }

    @Test
    fun `should answer 401 without a token and 403 to an administrator`() {
        suggest(token = null).status shouldBe 401
        suggest(token = podChief).status shouldBe 403
        fake.requests.shouldBeEmpty()
    }

    // AC1, a longer text
    @Test
    fun `should cut a long description at the last full sentence within 200 characters`() {
        val first = "The road has a hole of 1.5 metres."
        serviceSays(description = "$first " + "a".repeat(400))

        suggest().contentAsString shouldBe """{"type":"pothole","description":"$first"}"""
    }

    @Test
    fun `should leave out control and format characters`() {
        serviceSays(description = """A\u0000 deep\n\u001b hole\u202e in the\u200b road.""")

        suggest().contentAsString shouldBe """{"type":"pothole","description":"A deep hole in the road."}"""
    }

    // AC2
    @Test
    fun `should answer 204 when the answer is no suggestion`() {
        listOf(
            "none" to TEXT,
            "sinkhole" to TEXT,
            "pothole" to "a".repeat(400),
            "pothole" to "  ",
            "pothole" to """\u0000\u200b""",
            "pothole" to "...",
        ).forEach { (type, description) ->
            serviceSays(type, description)

            suggest().shouldBeNothing()
        }
        fake.answerWith(FakeResponse(answer = "not json"))
        suggest().shouldBeNothing()
        fake.answerWith(FakeResponse(status = 500))
        suggest().shouldBeNothing()
    }

    @Test
    fun `should answer 204 when the daily limit is reached`() {
        fake.answerWith(FakeResponse(answer = """{"type":"none","description":""}""", inputTokens = 100_000_000))
        suggest().shouldBeNothing()
        serviceSays()

        suggest().shouldBeNothing()
        fake.requests.size shouldBe 1
        onAnswer() shouldBe """{"reportSuggestion":false}"""
    }

    // AC2 and AC6
    @Test
    fun `should say that suggestions are off and answer 204 when there is no key`() {
        jdbc.update("DELETE FROM ai_accounts")

        onAnswer() shouldBe """{"reportSuggestion":false}"""
        suggest().shouldBeNothing()
        fake.requests.shouldBeEmpty()
    }

    // AC6
    @Test
    fun `should say to any signed-in person that suggestions are on`() {
        onAnswer() shouldBe """{"reportSuggestion":true}"""
        mockMvc.get(HELPERS) { header("Authorization", "Bearer $podChief") }.andExpect { status { isOk() } }
        mockMvc.get(HELPERS).andExpect { status { isUnauthorized() } }
    }

    // AC3
    @Test
    fun `should answer within 7 seconds when the service hangs`() {
        fake.answerWith(FakeResponse(delay = Duration.ofSeconds(30)))
        val token = token(newMember(), "member")
        val start = System.nanoTime()

        suggest(token = token).shouldBeNothing()

        Duration.ofNanos(System.nanoTime() - start).toMillis() shouldBeLessThan 7_000L
    }

    // AC3, a picture that takes long to make smaller
    @Test
    fun `should ask nothing for a photo of more than 4 megapixels`() {
        serviceSays()

        suggest(bytes = image(2400, 1800, "jpg")).shouldBeNothing()
        fake.requests.shouldBeEmpty()

        suggest(bytes = image(2200, 1650, "jpg")).status shouldBe 200
    }

    // AC4
    @Test
    fun `should give one member at most 10 suggestions an hour`() {
        serviceSays()
        val member = token(newMember(), "member")
        repeat(10) { suggest(token = member).status shouldBe 200 }

        suggest(token = member).shouldBeNothing()
        fake.requests.size shouldBe 10
        suggest().status shouldBe 200
    }

    @Test
    fun `should give one member at most 10 suggestions when the calls come at the same moment`() {
        serviceSays()
        val member = token(newMember(), "member")
        val bytes = photo()

        val statuses =
            Executors.newFixedThreadPool(CALLS_AT_ONCE).use { pool ->
                pool.invokeAll(List(CALLS_AT_ONCE) { Callable { suggest(token = member, bytes = bytes).status } }).map { it.get() }
            }

        statuses.count { it == 200 } shouldBe 10
        statuses.count { it == 204 } shouldBe CALLS_AT_ONCE - 10
        fake.requests.size shouldBe 10
    }

    // AC5
    @Test
    fun `should keep nothing but the row of the call`() {
        serviceSays()
        val member = newMember()
        val token = token(member, "member")
        val rowsBefore = rowCounts()
        val filesBefore = temporaryFiles()
        val photosBefore = storedFileNames()
        val log =
            LogCapture(Level.DEBUG).use { capture ->
                suggest(token = token).status shouldBe 200
                capture.text()
            }

        log shouldNotContain "zQrArE"
        log shouldNotContain member.toString()
        fake.requests.single().body shouldNotContain member.toString()
        rowCounts() shouldBe rowsBefore + ("ai_calls" to rowsBefore.getValue("ai_calls") + 1)
        storedFileNames() shouldBe photosBefore
        (temporaryFiles() - filesBefore).filter { isPhoto(it) }.shouldBeEmpty()
    }

    // AC5
    @Test
    fun `should log neither the text nor the member when there is no suggestion`() {
        val member = newMember()
        val token = token(member, "member")
        val answers =
            listOf(
                FakeResponse(answer = "zQrArE is not json"),
                FakeResponse(answer = """{"type":"zQrArE","description":"zQrArE"}"""),
                FakeResponse(answer = """{"type":"pothole","description":"${"zQrArE ".repeat(60)}"}"""),
                FakeResponse(status = 500, answer = "zQrArE"),
            )

        val log =
            LogCapture(Level.DEBUG).use { capture ->
                answers.forEach {
                    fake.answerWith(it)
                    suggest(token = token).shouldBeNothing()
                }
                suggest(token = token, bytes = "zQrArE".toByteArray()).status shouldBe 400
                serviceSays()
                repeat(10) { suggest(token = token) }
                suggest(token = token).shouldBeNothing()
                capture.text()
            }

        log shouldNotContain "zQrArE"
        log shouldNotContain member.toString()
    }

    private fun rowCounts(): Map<String, Long> =
        jdbc
            .queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'",
                String::class.java,
            ).filterNotNull()
            .associateWith { requireNotNull(jdbc.queryForObject("SELECT count(*) FROM \"$it\"", Long::class.java)) }

    private fun temporaryFiles(): Set<Path> =
        Files.list(Path.of(System.getProperty("java.io.tmpdir"))).use { files ->
            files.filter { Files.isRegularFile(it) }.toList().toSet()
        }

    private fun isPhoto(file: Path): Boolean =
        Files.isReadable(file) &&
            PhotoFormat.of(Files.newInputStream(file).use { it.readNBytes(PhotoFormat.SIGNATURE_LENGTH) }) != null
}
