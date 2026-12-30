package com.munserv.ai.service

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.exif.ExifDirectoryBase
import com.munserv.photos.service.webpOnCanvas
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class AiPictureMakerTest {
    private val maker = AiPictureMaker()

    @Test
    fun `should scale a 4000x3000 photo to 1000 on the long side`() {
        sizeOf(image(4000, 3000, "jpg")) shouldBe (1000 to 750)
    }

    @Test
    fun `should keep the size of a small picture`() {
        sizeOf(image(600, 400, "jpg")) shouldBe (600 to 400)
    }

    @Test
    fun `should scale a tall picture by its height`() {
        sizeOf(image(800, 3200, "jpg")) shouldBe (250 to 1000)
    }

    @Test
    fun `should turn a PNG into a JPEG`() {
        val jpeg = requireNotNull(maker.make(image(1500, 1500, "png"))).jpeg

        jpeg.take(2) shouldBe listOf(0xFF.toByte(), 0xD8.toByte())
        sizeOf(image(1500, 1500, "png")) shouldBe (1000 to 1000)
    }

    @Test
    fun `should give nothing for bytes that are no image`() {
        maker.make("not an image".toByteArray()).shouldBeNull()
    }

    @Test
    fun `should count no pixels of a webp whose picture is larger than its canvas`() {
        maker.pixelsOf(webpOnCanvas(100, 100, 7600, 7600)).shouldBeNull()
    }

    @Test
    fun `should count the pixels of a webp whose picture fits its canvas`() {
        maker.pixelsOf(webpOnCanvas(300, 200, 300, 200)) shouldBe 60_000L
    }

    @Test
    fun `should leave out all metadata of a JPEG with EXIF`() {
        val withExif = withOrientation(image(1200, 900, "jpg"))
        exifTags(withExif) shouldBe true

        val jpeg = requireNotNull(maker.make(withExif)).jpeg

        exifTags(jpeg) shouldBe false
        read(jpeg).let { it.width to it.height } shouldBe (750 to 1000)
    }

    private fun sizeOf(bytes: ByteArray): Pair<Int, Int> = read(requireNotNull(maker.make(bytes)).jpeg).let { it.width to it.height }

    private fun read(bytes: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))

    private fun image(
        width: Int,
        height: Int,
        format: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out)
        return out.toByteArray()
    }

    private fun exifTags(bytes: ByteArray): Boolean =
        ImageMetadataReader
            .readMetadata(ByteArrayInputStream(bytes))
            .directories
            .any { it is ExifDirectoryBase }

    /** Puts an EXIF block that asks for a quarter turn after the start marker of [jpeg]. */
    private fun withOrientation(jpeg: ByteArray): ByteArray {
        val tiff =
            intArrayOf(
                0x4D,
                0x4D,
                0x00,
                0x2A,
                0x00,
                0x00,
                0x00,
                0x08,
                0x00,
                0x01,
                0x01,
                0x12,
                0x00,
                0x03,
                0x00,
                0x00,
                0x00,
                0x01,
                0x00,
                0x06,
                0x00,
                0x00,
                0x00,
                0x00,
                0x00,
                0x00,
            ).map { it.toByte() }.toByteArray()
        val payload = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
        val length = payload.size + 2
        val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + payload
        return jpeg.copyOfRange(0, 2) + segment + jpeg.copyOfRange(2, jpeg.size)
    }
}
