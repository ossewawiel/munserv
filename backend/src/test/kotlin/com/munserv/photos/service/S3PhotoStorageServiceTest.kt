package com.munserv.photos.service

import com.munserv.TestContainersConfig
import com.munserv.photos.config.PhotoStoreProperties
import com.munserv.photos.config.StorageConfig
import com.munserv.photos.domain.PhotoId
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockMultipartFile
import software.amazon.awssdk.core.exception.SdkClientException
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse
import software.amazon.awssdk.services.s3.model.HeadObjectRequest
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.PutObjectResponse
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.URI
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import kotlin.system.measureTimeMillis

class S3PhotoStorageServiceTest {
    private val client by lazy { clientFor(TestContainersConfig.photoStoreEndpoint()) }
    private val turns = PhotoTurns()
    private val service by lazy { S3PhotoStorageService(client, TestContainersConfig.PHOTO_BUCKET, turns) }

    private fun clientFor(endpoint: String): S3Client =
        StorageConfig.s3Client(
            PhotoStoreProperties(
                endpoint = URI(endpoint),
                region = "us-east-1",
                bucket = TestContainersConfig.PHOTO_BUCKET,
                accessKey = TestContainersConfig.PHOTO_STORE_KEY,
                secretKey = TestContainersConfig.PHOTO_STORE_SECRET,
                pathStyle = true,
            ),
        )

    private fun imageBytes(format: String = "jpg"): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB), format, out)
        return out.toByteArray()
    }

    private fun file(
        content: ByteArray = imageBytes(),
        name: String = "test.jpg",
        contentType: String = "image/jpeg",
    ) = MockMultipartFile("file", name, contentType, content)

    private fun stored(name: String): ByteArray = service.read(name).shouldBeInstanceOf<PhotoFileResult.Found>().bytes

    private fun contentTypeOf(name: String): String =
        client
            .headObject(
                HeadObjectRequest
                    .builder()
                    .bucket(TestContainersConfig.PHOTO_BUCKET)
                    .key(name)
                    .build(),
            ).contentType()

    @Nested
    inner class Store {
        @Test
        fun `should put a new jpeg and its thumbnail named after the photo whatever the upload is called`() {
            val photoId = PhotoId.generate()

            val result = service.store(file(imageBytes("png"), "logo.php", "text/html"), photoId)

            result shouldBe UploadResult.Success("${photoId.value}.jpg", "${photoId.value}-thumb.jpg")
            PhotoFormat.of(stored("${photoId.value}.jpg")) shouldBe PhotoFormat.JPEG
            contentTypeOf("${photoId.value}.jpg") shouldBe "image/jpeg"
            contentTypeOf("${photoId.value}-thumb.jpg") shouldBe "image/jpeg"
            val thumbnail = ImageIO.read(stored("${photoId.value}-thumb.jpg").inputStream())
            requireNotNull(thumbnail).width shouldBe 320
        }

        @Test
        fun `should put a new png for a logo`() {
            val photoId = PhotoId.generate()

            val result = service.storeLogo(file(), photoId)

            result.shouldBeInstanceOf<UploadResult.Success>().fileName shouldBe "${photoId.value}.png"
            PhotoFormat.of(stored("${photoId.value}.png")) shouldBe PhotoFormat.PNG
            contentTypeOf("${photoId.value}.png") shouldBe "image/png"
        }

        @Test
        fun `should return a validation error and put nothing when the bytes are not an image`() {
            val photoId = PhotoId.generate()

            val result = service.store(file("not an image".toByteArray()), photoId)

            result shouldBe UploadResult.ValidationError(listOf("File is not a readable image"))
            service.read("${photoId.value}.jpg") shouldBe PhotoFileResult.NotFound
        }

        @Test
        fun `should return a storage error and put nothing when no turn comes free`() {
            val untouched = mockk<S3Client>()
            val busy = S3PhotoStorageService(untouched, "bucket", turns, wait = Duration.ofMillis(100))

            val results =
                turns.whileFull {
                    listOf(busy.store(file(), PhotoId.generate()), busy.storeLogo(file(), PhotoId.generate()))
                }

            results shouldBe List(2) { UploadResult.StorageError("Too many photos at the same moment") }
            verify(exactly = 0) { untouched.putObject(any<PutObjectRequest>(), any<RequestBody>()) }
        }

        @Test
        fun `should store six uploads that arrive at the same moment`() {
            val uploads = List(6) { Callable { service.store(file(), PhotoId.generate()) } }

            val results = Executors.newFixedThreadPool(6).use { pool -> pool.invokeAll(uploads).map { it.get() } }

            results.forEach { it.shouldBeInstanceOf<UploadResult.Success>() }
        }

        @Test
        fun `should remove the first file again when the second cannot be put`() {
            val failing = mockk<S3Client>()
            every { failing.putObject(any<PutObjectRequest>(), any<RequestBody>()) } returns
                PutObjectResponse.builder().build() andThenThrows SdkClientException.create("store is gone")
            every { failing.deleteObject(any<DeleteObjectRequest>()) } returns DeleteObjectResponse.builder().build()
            val photoId = PhotoId.generate()

            val result = S3PhotoStorageService(failing, "bucket", turns).store(file(), photoId)

            result.shouldBeInstanceOf<UploadResult.StorageError>()
            listOf("${photoId.value}.jpg", "${photoId.value}-thumb.jpg").forEach { name ->
                verify {
                    failing.deleteObject(
                        DeleteObjectRequest
                            .builder()
                            .bucket("bucket")
                            .key(name)
                            .build(),
                    )
                }
            }
        }

        @Test
        fun `should return a storage error within 20 seconds when the store cannot be reached`() {
            val closedPort = ServerSocket(0).use { it.localPort }
            val unreachable = S3PhotoStorageService(clientFor("http://localhost:$closedPort"), "bucket", turns)

            val result: UploadResult
            val millis = measureTimeMillis { result = unreachable.store(file(), PhotoId.generate()) }

            result.shouldBeInstanceOf<UploadResult.StorageError>()
            millis shouldBeLessThan 20_000L
            unreachable.read("any.jpg").shouldBeInstanceOf<PhotoFileResult.StorageError>()
        }
    }

    @Nested
    inner class Delete {
        @Test
        fun `should remove the photo and its thumbnail`() {
            val photoId = PhotoId.generate()
            val names = listOf("${photoId.value}.jpg", "${photoId.value}-thumb.jpg")
            service.store(file(), photoId)

            val deleted = service.delete(names)

            deleted shouldBe true
            names.forEach { service.read(it) shouldBe PhotoFileResult.NotFound }
        }

        @Test
        fun `should return false when the store cannot be reached`() {
            val failing = mockk<S3Client>()
            every { failing.deleteObject(any<DeleteObjectRequest>()) } throws SdkClientException.create("store is gone")

            S3PhotoStorageService(failing, "bucket", turns).delete(listOf("a.jpg")) shouldBe false
        }
    }
}
