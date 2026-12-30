package com.munserv.photos.api

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.exif.ExifDirectoryBase
import com.drew.metadata.exif.GpsDirectory
import com.drew.metadata.xmp.XmpDirectory
import com.jayway.jsonpath.JsonPath
import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.shared.types.MemberId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.io.path.listDirectoryEntries

/** An upload through the real services, then the download of what was stored. */
@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhotoUploadIntegrityTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val uploaded = mutableListOf<UUID>()

    companion object {
        private val ISSUE_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440100")
        private val REPORTER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
    }

    @Autowired
    private lateinit var s3: S3Client

    private fun storedFileNames(): Set<String> =
        s3
            .listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(TestContainersConfig.PHOTO_BUCKET).build())
            .contents()
            .map { it.key() }
            .toSet()

    @AfterEach
    fun deleteRows() {
        uploaded.forEach { jdbc.update("DELETE FROM issue_photos WHERE id = ?", it) }
    }

    private fun upload(
        content: ByteArray,
        contentType: String = "image/jpeg",
    ) = mockMvc.multipart("/api/v1/issues/$ISSUE_ID/photos") {
        file(MockMultipartFile("file", "photo.jpg", contentType, content))
        header("Authorization", "Bearer ${jwtService.generateAccessToken(MemberId(REPORTER_ID), "member")}")
    }

    /** Uploads and gives the paths of the photo and its thumbnail. */
    private fun store(
        content: ByteArray,
        contentType: String = "image/jpeg",
    ): Pair<String, String> {
        val body =
            upload(content, contentType)
                .andExpect { status { isCreated() } }
                .andReturn()
                .response.contentAsString
        uploaded += UUID.fromString(JsonPath.read<String>(body, "$.id"))
        return path(JsonPath.read(body, "$.url")) to path(JsonPath.read(body, "$.thumbnailUrl"))
    }

    private fun path(url: String) = "/uploads/${url.substringAfterLast('/')}"

    private fun download(path: String): ByteArray =
        mockMvc
            .get(path)
            .andExpect { status { isOk() } }
            .andReturn()
            .response.contentAsByteArray

    private fun assertRefusedAndNothingWritten(
        content: ByteArray,
        contentType: String,
    ) {
        val before = storedFileNames()

        upload(content, contentType).andExpect { status { isBadRequest() } }

        storedFileNames() shouldBe before
    }

    private fun assertNoMetadata(bytes: ByteArray) {
        val directories = ImageMetadataReader.readMetadata(bytes.inputStream()).directories
        directories.filter { it is ExifDirectoryBase || it is GpsDirectory || it is XmpDirectory } shouldBe emptyList()
    }

    private fun exifJpeg() =
        jpegWithExif(
            width = 640,
            height = 480,
            orientation = 6,
            takenAt = "2026:12:28 09:15:00",
            offset = "+02:00",
            latitude = -26.138,
            longitude = 27.9845,
        )

    @Test
    fun `should answer 400 and write nothing when a text file is called photo jpg`() {
        assertRefusedAndNothingWritten("not a photo".toByteArray(), "image/jpeg")
    }

    @Test
    fun `should answer 400 and write nothing when the file is a gif`() {
        val gif = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "gif", gif)

        assertRefusedAndNothingWritten(gif.toByteArray(), "image/gif")
    }

    @Test
    fun `should accept a jpeg when the client calls it text`() {
        val (photo, _) = store(exifJpeg(), "text/plain")

        photo shouldEndWith ".jpg"
    }

    @Test
    fun `should serve a photo without the metadata of the upload`() {
        val (photo, _) = store(exifJpeg())

        assertNoMetadata(download(photo))
    }

    @Test
    fun `should serve a thumbnail without the metadata of the upload`() {
        val (_, thumbnail) = store(exifJpeg())

        assertNoMetadata(download(thumbnail))
    }

    @Test
    fun `should serve an upload as an attachment that browsers do not sniff`() {
        val (photo, _) = store(exifJpeg())

        mockMvc.get(photo).andExpect {
            status { isOk() }
            header { string("X-Content-Type-Options", "nosniff") }
            header { string("Content-Disposition", "attachment; filename=\"${photo.substringAfterLast('/')}\"") }
        }
    }

    @Test
    fun `should serve a stored photo to anyone with its type and a cache time of one year`() {
        val (photo, _) = store(exifJpeg())

        mockMvc.get(photo).andExpect {
            status { isOk() }
            content { contentType(MediaType.IMAGE_JPEG) }
            header { string("Cache-Control", "max-age=31536000, private, immutable") }
        }
    }

    @Test
    fun `should answer 404 for a name that no file has`() {
        mockMvc.get("/uploads/no-such-photo.jpg").andExpect { status { isNotFound() } }
    }

    @Test
    fun `should answer 404 for a name that no stored file can have`() {
        mockMvc.get("/uploads/notes.txt").andExpect { status { isNotFound() } }
    }
}
