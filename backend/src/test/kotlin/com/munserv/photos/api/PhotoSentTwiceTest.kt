package com.munserv.photos.api

import com.jayway.jsonpath.JsonPath
import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.shared.types.MemberId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.multipart
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** A photo that the app sends again with the same id is stored once. */
@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhotoSentTwiceTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var s3: S3Client

    private val photoId = UUID.randomUUID()

    companion object {
        private val ISSUE_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440100")
        private val REPORTER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    }

    private val otherIssueId = UUID.randomUUID()

    @AfterEach
    fun deleteRows() {
        jdbc.update("DELETE FROM issue_photos WHERE id = ?", photoId)
        jdbc.update("DELETE FROM issue_photos WHERE issue_id = ?", otherIssueId)
        jdbc.update("DELETE FROM issues WHERE id = ?", otherIssueId)
    }

    private data class Stored(
        val rows: Int,
        val files: Set<String>,
    )

    private fun stored() =
        Stored(
            rows = requireNotNull(jdbc.queryForObject("SELECT COUNT(*) FROM issue_photos", Int::class.java)),
            files =
                s3
                    .listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(TestContainersConfig.PHOTO_BUCKET).build())
                    .contents()
                    .map { it.key() }
                    .toSet(),
        )

    private fun upload(
        id: String?,
        issueId: UUID = ISSUE_ID,
    ) = mockMvc
        .multipart("/api/v1/issues/$issueId/photos") {
            file(MockMultipartFile("file", "photo.jpg", "image/jpeg", jpegWithExif(width = 640, height = 480)))
            id?.let { param("photoId", it) }
            header("Authorization", "Bearer ${jwtService.generateAccessToken(MemberId(REPORTER_ID), "member")}")
        }.andReturn()
        .response

    private fun createOtherIssue() {
        jdbc.update(
            """
            INSERT INTO issues (id, sector_id, reporter_id, type, state, location)
            SELECT ?, sector_id, reporter_id, type, state, location FROM issues WHERE id = ?
            """.trimIndent(),
            otherIssueId,
            ISSUE_ID,
        )
    }

    @Test
    fun `should answer 201 with a photo that has the id the app gave`() {
        val before = stored()

        val response = upload(photoId.toString())

        response.status shouldBe 201
        JsonPath.read<String>(response.contentAsString, "$.id") shouldBe photoId.toString()
        JsonPath.read<String>(response.contentAsString, "$.url") shouldNotContain photoId.toString()
        stored().rows shouldBe before.rows + 1
        (stored().files - before.files).size shouldBe 2
    }

    @Test
    fun `should answer 200 with the first photo and store nothing when the id is sent again`() {
        val first = upload(photoId.toString())
        val before = stored()

        val second = upload(photoId.toString())

        second.status shouldBe 200
        listOf("$.id", "$.url", "$.thumbnailUrl").forEach {
            JsonPath.read<String>(second.contentAsString, it) shouldBe JsonPath.read<String>(first.contentAsString, it)
        }
        stored() shouldBe before
    }

    @Test
    fun `should keep one row and one pair of files when the same id arrives twice at once`() {
        val before = stored()
        val start = CountDownLatch(1)
        val threads = Executors.newFixedThreadPool(2)

        val statuses =
            try {
                val uploads =
                    List(2) {
                        CompletableFuture.supplyAsync({
                            start.await()
                            upload(photoId.toString()).status
                        }, threads)
                    }
                start.countDown()
                uploads.map { it.get(30, TimeUnit.SECONDS) }
            } finally {
                threads.shutdown()
            }

        statuses.sorted() shouldBe listOf(200, 201)
        stored().rows shouldBe before.rows + 1
        (stored().files - before.files).size shouldBe 2
    }

    @Test
    fun `should answer 409 and change nothing when a photo of another issue has the id`() {
        createOtherIssue()
        upload(photoId.toString())
        val before = stored()

        val response = upload(photoId.toString(), otherIssueId)

        response.status shouldBe 409
        JsonPath.read<String>(response.contentAsString, "$.error.code") shouldBe "CONFLICT"
        stored() shouldBe before
    }

    @Test
    fun `should answer 400 and store nothing when the photo id is not a UUID`() {
        val before = stored()

        val response = upload("abc")

        response.status shouldBe 400
        JsonPath.read<String>(response.contentAsString, "$.error.code") shouldBe "VALIDATION_ERROR"
        stored() shouldBe before
    }
}
