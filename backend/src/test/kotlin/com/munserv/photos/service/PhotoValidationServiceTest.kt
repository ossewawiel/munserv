package com.munserv.photos.service

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockMultipartFile

private const val MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024L
private const val NOT_A_PHOTO = "File is not a JPEG, PNG or WebP photo"

class PhotoValidationServiceTest {
    private val service = PhotoValidationService(maxFileSizeBytes = MAX_FILE_SIZE_BYTES)

    private val jpegStart = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val pngStart = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val webpStart = "RIFF1234WEBP".toByteArray()

    private fun file(
        start: ByteArray = jpegStart,
        size: Int = 1024,
        name: String = "test.jpg",
        contentType: String? = "image/jpeg",
    ) = MockMultipartFile("file", name, contentType, start.copyOf(size))

    private fun errorsOf(file: MockMultipartFile) = service.validate(file).shouldBeInstanceOf<ValidationResult.Invalid>().errors

    @Nested
    inner class ValidateFormat {
        @Test
        fun `should accept a file that starts as a jpeg, png or webp`() {
            listOf(jpegStart, pngStart, webpStart).forEach {
                service.validate(file(start = it)) shouldBe ValidationResult.Valid
            }
        }

        @Test
        fun `should accept a jpeg whatever name and type the client sends`() {
            service.validate(file(name = "page.html", contentType = "text/plain")) shouldBe ValidationResult.Valid
            service.validate(file(contentType = null)) shouldBe ValidationResult.Valid
        }

        @Test
        fun `should reject other bytes that are called a jpeg`() {
            listOf("GIF89a", "%PDF-1.7", "RIFF1234WAVE", "hello").forEach {
                errorsOf(file(start = it.toByteArray())) shouldBe listOf(NOT_A_PHOTO)
            }
        }

        @Test
        fun `should reject a file that stops inside its signature`() {
            errorsOf(file(start = pngStart, size = 4)) shouldBe listOf(NOT_A_PHOTO)
        }
    }

    @Nested
    inner class ValidateFileSize {
        @Test
        fun `should accept file exactly at max size`() {
            service.validate(file(size = MAX_FILE_SIZE_BYTES.toInt())) shouldBe ValidationResult.Valid
        }

        @Test
        fun `should reject file over max size`() {
            val errors = errorsOf(file(size = (MAX_FILE_SIZE_BYTES + 1).toInt()))

            errors.single().contains("size") shouldBe true
        }

        @Test
        fun `should reject empty file`() {
            errorsOf(file(size = 0)) shouldBe listOf("File is empty")
        }

        @Test
        fun `should return all validation errors`() {
            val errors = errorsOf(file(start = "GIF89a".toByteArray(), size = (MAX_FILE_SIZE_BYTES + 1).toInt()))

            errors.size shouldBe 2
        }
    }
}
