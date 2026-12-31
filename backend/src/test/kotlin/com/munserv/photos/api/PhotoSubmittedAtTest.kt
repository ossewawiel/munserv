package com.munserv.photos.api

import com.jayway.jsonpath.JsonPath
import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.support.SeedPodGrantLock
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

/** The photo check counts from the moment the member submitted the photo, which a waiting report sends along. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class PhotoSubmittedAtTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    private val createdPhotos = mutableListOf<UUID>()

    companion object {
        private val ISSUE_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440100")
        private val REPORTER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
        private val POD_CHIEF_ID = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031")
        private val WAITED_FOR_SIGNAL = Duration.ofDays(3)
        private const val MINUTES_BEFORE_SUBMIT = 5
        private val CAMERA_OFFSET = ZoneOffset.ofHours(5)
        private val EXIF_TIME = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss")
    }

    @AfterEach
    fun cleanUp() {
        createdPhotos.forEach { jdbc.update("DELETE FROM issue_photos WHERE id = ?", it) }
        createdPhotos.clear()
    }

    private fun memberToken() = jwtService.generateAccessToken(MemberId(REPORTER_ID), "member")

    private fun adminToken() = jwtService.generateAccessToken(MemberId(POD_CHIEF_ID.value), "admin")

    private fun send(
        submittedAt: String? = null,
        takenAt: Instant? = null,
    ): ResultActionsDsl {
        val content =
            jpegWithExif(
                80,
                40,
                takenAt = takenAt?.atOffset(CAMERA_OFFSET)?.format(EXIF_TIME),
                offset = takenAt?.let { CAMERA_OFFSET.id },
            )
        return mockMvc.multipart("/api/v1/issues/$ISSUE_ID/photos") {
            file(MockMultipartFile("file", "photo.jpg", "image/jpeg", content))
            submittedAt?.let { param("submittedAt", it) }
            header("Authorization", "Bearer ${memberToken()}")
        }
    }

    private fun upload(
        submittedAt: Instant? = null,
        takenAt: Instant? = null,
    ): UUID {
        val body =
            send(submittedAt?.toString(), takenAt)
                .andExpect { status { isCreated() } }
                .andReturn()
                .response.contentAsString
        body shouldNotContain "submittedAt"
        return UUID.fromString(JsonPath.read<String>(body, "$.id")).also { createdPhotos += it }
    }

    private fun storedTimes(photoId: UUID): Pair<Instant, Instant> =
        requireNotNull(
            jdbc.queryForObject(
                "SELECT submitted_at, created_at FROM issue_photos WHERE id = ?",
                { row, _ -> row.getTimestamp(1).toInstant() to row.getTimestamp(2).toInstant() },
                photoId,
            ),
        )

    private fun photoCount(): Int = requireNotNull(jdbc.queryForObject("SELECT count(*) FROM issue_photos", Int::class.java))

    @Test
    fun `should store the given time, and the time of the upload without one`() {
        val submittedAt = Instant.now().minus(WAITED_FOR_SIGNAL).truncatedTo(ChronoUnit.SECONDS)

        val timed = upload(submittedAt = submittedAt)
        val untimed = upload()

        storedTimes(timed).first shouldBe submittedAt
        val (stored, created) = storedTimes(untimed)
        stored shouldBe created
    }

    @Test
    fun `should count the photo check from submittedAt when the upload came days later`() {
        val submittedAt = Instant.now().minus(WAITED_FOR_SIGNAL).truncatedTo(ChronoUnit.SECONDS)
        val takenAt = submittedAt.minus(Duration.ofMinutes(MINUTES_BEFORE_SUBMIT.toLong()))

        val timed = upload(submittedAt = submittedAt, takenAt = takenAt)
        val untimed = upload(takenAt = takenAt)

        val body =
            mockMvc
                .get("/api/v1/issues/$ISSUE_ID/photos") { header("Authorization", "Bearer ${adminToken()}") }
                .andExpect {
                    status { isOk() }
                    jsonPath("$[?(@.id == '$timed')].check.time") { value("matches") }
                    jsonPath("$[?(@.id == '$timed')].check.minutesBeforeUpload") { value(MINUTES_BEFORE_SUBMIT) }
                    jsonPath("$[?(@.id == '$untimed')].check.time") { value("differs") }
                }.andReturn()
                .response.contentAsString
        body shouldNotContain "submittedAt"
    }

    @Test
    fun `should answer 400 and store nothing when submittedAt is not a time`() {
        val before = photoCount()

        send(submittedAt = "yesterday").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }

        photoCount() shouldBe before
    }
}
