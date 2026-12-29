package com.munserv.photos.service

import com.munserv.photos.domain.PhotoId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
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
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes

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

    private fun storedFileNames(): List<String> = tempDir.listDirectoryEntries().map { it.name }.sorted()

    private fun formatOf(name: String): PhotoFormat? = PhotoFormat.of(tempDir.resolve(name).readBytes())

    @Nested
    inner class StoreFile {
        @Test
        fun `should store a new jpeg named after the photo whatever the upload is called`() {
            val file = createMockFile(name = "logo.php", contentType = "text/html", content = imageBytes("png"))
            val photoId = PhotoId.generate()

            val result = service.store(file, photoId)

            result shouldBe
                UploadResult.Success(
                    url = "$baseUrl/uploads/${photoId.value}.jpg",
                    thumbnailUrl = "$baseUrl/uploads/${photoId.value}-thumb.jpg",
                )
            storedFileNames() shouldBe listOf("${photoId.value}-thumb.jpg", "${photoId.value}.jpg")
            formatOf("${photoId.value}.jpg") shouldBe PhotoFormat.JPEG
        }

        @Test
        fun `should store a new png for a logo`() {
            val photoId = PhotoId.generate()

            val result = service.storeLogo(createMockFile(), photoId)

            result.shouldBeInstanceOf<UploadResult.Success>().url shouldBe "$baseUrl/uploads/${photoId.value}.png"
            storedFileNames() shouldBe listOf("${photoId.value}-thumb.jpg", "${photoId.value}.png")
            formatOf("${photoId.value}.png") shouldBe PhotoFormat.PNG
        }

        @Test
        fun `should write a thumbnail of 320 next to the photo`() {
            val photoId = PhotoId.generate()

            service.store(createMockFile(), photoId)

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
    }

    @Nested
    inner class DeleteFile {
        @Test
        fun `should delete the photo and its thumbnail`() {
            val photoId = PhotoId.generate()
            service.store(createMockFile(), photoId)

            val deleted = service.delete(photoId)

            deleted shouldBe true
            Files.exists(tempDir.resolve("${photoId.value}.jpg")) shouldBe false
            Files.exists(tempDir.resolve("${photoId.value}-thumb.jpg")) shouldBe false
        }

        @Test
        fun `should return false when file does not exist`() {
            service.delete(PhotoId.generate()) shouldBe false
        }
    }

    @Nested
    inner class GenerateUrl {
        @Test
        fun `should generate URL with base URL and upload path`() {
            service.generateUrl("abc123.jpg") shouldBe "$baseUrl/uploads/abc123.jpg"
        }
    }
}
