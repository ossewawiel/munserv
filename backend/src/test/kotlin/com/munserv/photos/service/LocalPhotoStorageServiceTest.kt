package com.munserv.photos.service

import com.munserv.photos.domain.PhotoId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.mock.web.MockMultipartFile
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

/**
 * TDD Tests for LocalPhotoStorageService.
 * These tests are written BEFORE the implementation.
 */
class LocalPhotoStorageServiceTest {
    @TempDir
    lateinit var tempDir: Path

    private lateinit var service: LocalPhotoStorageService
    private val baseUrl = "http://localhost:8080"

    @BeforeEach
    fun setUp() {
        service =
            LocalPhotoStorageService(
                uploadDir = tempDir.toString(),
                baseUrl = baseUrl,
            )
    }

    @AfterEach
    fun tearDown() {
        // Cleanup handled by @TempDir
    }

    private fun imageBytes(format: String): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB), format, out)
        return out.toByteArray()
    }

    private fun createMockFile(
        name: String = "test.jpg",
        contentType: String = "image/jpeg",
        content: ByteArray = imageBytes("jpg"),
    ): MockMultipartFile = MockMultipartFile("file", name, contentType, content)

    @Nested
    inner class StoreFile {
        @Test
        fun `should store file and return success with URL`() {
            val file = createMockFile()
            val photoId = PhotoId.generate()

            val result = service.store(file, photoId)

            result.shouldBeInstanceOf<UploadResult.Success>()
            val success = result as UploadResult.Success
            success.url shouldContain "/uploads/"
            success.url shouldContain photoId.value.toString()
        }

        @Test
        fun `should create file on disk`() {
            val file = createMockFile()
            val photoId = PhotoId.generate()

            service.store(file, photoId)

            // Verify file exists on disk
            val storedFiles =
                Files
                    .walk(tempDir)
                    .filter { Files.isRegularFile(it) }
                    .toList()
            storedFiles.size shouldBe 2
        }

        @Test
        fun `should use png extension when content type is png`() {
            val file = createMockFile(name = "photo.png", contentType = "image/png", content = imageBytes("png"))
            val photoId = PhotoId.generate()

            val result = service.store(file, photoId)

            result.shouldBeInstanceOf<UploadResult.Success>()
            (result as UploadResult.Success).url shouldEndWith ".png"
        }

        @Test
        fun `should store a png named logo dot php as a png file`() {
            val file = createMockFile(name = "logo.php", contentType = "image/png", content = imageBytes("png"))
            val photoId = PhotoId.generate()

            val result = service.store(file, photoId)

            result.shouldBeInstanceOf<UploadResult.Success>()
            val success = result as UploadResult.Success
            success.url shouldEndWith "/${photoId.value}.png"
            success.thumbnailUrl shouldEndWith "-thumb.jpg"
            val names = storedFileNames()
            names.sorted() shouldBe listOf("${photoId.value}-thumb.jpg", "${photoId.value}.png")
            names.none { it.endsWith(".php") } shouldBe true
        }

        @Test
        fun `should return a validation error and write nothing when content type is not an allowed image`() {
            val file = createMockFile(name = "page.html", contentType = "text/html")

            val result = service.store(file, PhotoId.generate())

            result.shouldBeInstanceOf<UploadResult.ValidationError>()
            storedFileNames() shouldBe emptyList()
        }

        @Test
        fun `should write a thumbnail file next to the photo when the upload succeeds`() {
            val photoId = PhotoId.generate()

            val result = service.store(createMockFile(), photoId)

            val success = result.shouldBeInstanceOf<UploadResult.Success>()
            success.thumbnailUrl shouldBe "$baseUrl/uploads/${photoId.value}-thumb.jpg"
            val thumbnail = tempDir.resolve("${photoId.value}-thumb.jpg").toFile()
            requireNotNull(ImageIO.read(thumbnail)).width shouldBe 320
        }

        @Test
        fun `should return a validation error and write nothing when the bytes are not an image`() {
            val file = createMockFile(content = "not an image".toByteArray())

            val result = service.store(file, PhotoId.generate())

            result shouldBe UploadResult.ValidationError(listOf("File is not a readable image"))
            storedFileNames() shouldBe emptyList()
        }

        private fun storedFileNames(): List<String> =
            Files
                .walk(tempDir)
                .filter { Files.isRegularFile(it) }
                .map { it.fileName.toString() }
                .toList()

        @Test
        fun `should generate thumbnail URL`() {
            val file = createMockFile()
            val photoId = PhotoId.generate()

            val result = service.store(file, photoId)

            result.shouldBeInstanceOf<UploadResult.Success>()
            val success = result as UploadResult.Success
            success.thumbnailUrl shouldContain "-thumb"
        }

        @Test
        fun `should use photoId in filename`() {
            val file = createMockFile()
            val photoId = PhotoId.generate()

            val result = service.store(file, photoId)

            result.shouldBeInstanceOf<UploadResult.Success>()
            (result as UploadResult.Success).url shouldContain photoId.value.toString()
        }
    }

    @Nested
    inner class DeleteFile {
        @Test
        fun `should delete existing file`() {
            val file = createMockFile()
            val photoId = PhotoId.generate()
            service.store(file, photoId)

            val deleted = service.delete(photoId)

            deleted shouldBe true
            // Verify file is deleted from disk
            val storedFiles =
                Files
                    .walk(tempDir)
                    .filter { Files.isRegularFile(it) }
                    .filter { it.fileName.toString().contains(photoId.value.toString()) }
                    .toList()
            storedFiles.size shouldBe 0
        }

        @Test
        fun `should delete the thumbnail when the photo is deleted`() {
            val photoId = PhotoId.generate()
            service.store(createMockFile(), photoId)
            val thumbnail = tempDir.resolve("${photoId.value}-thumb.jpg")
            Files.exists(thumbnail) shouldBe true

            service.delete(photoId)

            Files.exists(thumbnail) shouldBe false
        }

        @Test
        fun `should return false when file does not exist`() {
            val photoId = PhotoId.generate()

            val deleted = service.delete(photoId)

            deleted shouldBe false
        }
    }

    @Nested
    inner class GenerateUrl {
        @Test
        fun `should generate URL with base URL and upload path`() {
            val filename = "abc123.jpg"

            val url = service.generateUrl(filename)

            url shouldBe "$baseUrl/uploads/$filename"
        }
    }

    @Nested
    inner class GetExtension {
        @Test
        fun `should return jpg when content type is jpeg`() {
            val file = createMockFile(name = "photo.jpg")

            service.getExtension(file) shouldBe "jpg"
        }

        @Test
        fun `should return png when content type is png`() {
            val file = createMockFile(name = "photo.png", contentType = "image/png")

            service.getExtension(file) shouldBe "png"
        }

        @Test
        fun `should return webp when content type is webp`() {
            val file = createMockFile(name = "photo.webp", contentType = "image/webp")

            service.getExtension(file) shouldBe "webp"
        }

        @Test
        fun `should ignore the client file name when it disagrees with the content type`() {
            service.getExtension(createMockFile(name = "logo.php", contentType = "image/png")) shouldBe "png"
            service.getExtension(createMockFile(name = "photo.jpeg", contentType = "image/jpeg")) shouldBe "jpg"
        }

        @Test
        fun `should return jpg when there is no client file name`() {
            val file = MockMultipartFile("file", null, "image/jpeg", "content".toByteArray())

            service.getExtension(file) shouldBe "jpg"
        }

        @Test
        fun `should return null when there is no content type`() {
            val file = MockMultipartFile("file", null, null, "content".toByteArray())

            service.getExtension(file) shouldBe null
        }

        @Test
        fun `should return null when content type is not an allowed image`() {
            val file = createMockFile(name = "a.png", contentType = "image/gif")

            service.getExtension(file) shouldBe null
        }
    }
}
