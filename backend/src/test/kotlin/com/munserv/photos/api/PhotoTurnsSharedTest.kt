package com.munserv.photos.api

import com.munserv.TestContainersConfig
import com.munserv.ai.service.AiPictureMaker
import com.munserv.ai.service.PictureResult
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.photos.service.PhotoTurns
import com.munserv.shared.types.MemberId
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.measureTime

/** The one set of turns of the running application, with every turn taken. */
@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhotoTurnsSharedTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var s3: S3Client

    @Autowired
    private lateinit var turns: PhotoTurns

    @Autowired
    private lateinit var pictureMaker: AiPictureMaker

    private companion object {
        val ISSUE_ID: UUID = UUID.fromString("550e8400-e29b-41d4-a716-446655440100")
        val REPORTER_ID: UUID = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")

        const val TURNS = 2

        // More than the ten connections of the pool
        const val UPLOADS = 12
        const val POOL_SIZE = 10
    }

    private val photo =
        jpegWithExif(
            width = 64,
            height = 48,
            orientation = 1,
            takenAt = "2026:12:28 09:15:00",
            offset = "+02:00",
            latitude = -26.138,
            longitude = 27.9845,
        )

    private fun authorization() = "Bearer ${jwtService.generateAccessToken(MemberId(REPORTER_ID), "member")}"

    private fun uploadStatus(): Int =
        mockMvc
            .multipart("/api/v1/issues/$ISSUE_ID/photos") {
                file(MockMultipartFile("file", "photo.jpg", "image/jpeg", photo))
                header("Authorization", authorization())
            }.andReturn()
            .response.status

    private fun rows(): Int = requireNotNull(jdbc.queryForObject("SELECT count(*) FROM issue_photos", Int::class.java))

    private fun storedFileNames(): Set<String> =
        s3
            .listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(TestContainersConfig.PHOTO_BUCKET).build())
            .contents()
            .map { it.key() }
            .toSet()

    private fun threadsWaitingForATurn(): Int =
        Thread.getAllStackTraces().values.count { stack ->
            stack.any { it.className == PhotoTurns::class.java.name }
        } - TURNS

    private fun awaitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + Duration.ofSeconds(15).toNanos()
        while (!condition()) {
            check(System.nanoTime() < end) { "Condition not met in time" }
            Thread.sleep(20)
        }
    }

    @Test
    fun `should keep answering and store nothing when more uploads wait than the pool has connections`() {
        val rowsBefore = rows()
        val filesBefore = storedFileNames()
        val executor = Executors.newFixedThreadPool(TURNS + UPLOADS)
        val taken = CountDownLatch(TURNS)
        val free = CountDownLatch(1)
        try {
            repeat(TURNS) {
                executor.submit {
                    turns.take(Duration.ZERO) {
                        taken.countDown()
                        free.await()
                    }
                }
            }
            check(taken.await(5, TimeUnit.SECONDS)) { "The turns were not free" }

            pictureMaker.make(photo) shouldBe PictureResult.Busy

            val uploads = List(UPLOADS) { executor.submit(Callable { uploadStatus() }) }
            awaitUntil { threadsWaitingForATurn() >= POOL_SIZE }

            val answered =
                measureTime {
                    mockMvc
                        .get("/api/v1/issues/$ISSUE_ID") { header("Authorization", authorization()) }
                        .andExpect { status { isOk() } }
                }
            answered.inWholeMilliseconds shouldBeLessThan 5_000L

            uploads.map { it.get(60, TimeUnit.SECONDS) } shouldBe List(UPLOADS) { 500 }
            rows() shouldBe rowsBefore
            storedFileNames() shouldBe filesBefore
        } finally {
            free.countDown()
            executor.shutdown()
            executor.awaitTermination(60, TimeUnit.SECONDS)
        }
    }
}
