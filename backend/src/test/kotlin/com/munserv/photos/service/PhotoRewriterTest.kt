package com.munserv.photos.service

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.exif.ExifDirectoryBase
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.exif.ExifSubIFDDirectory
import com.drew.metadata.exif.GpsDirectory
import com.drew.metadata.xmp.XmpDirectory
import com.munserv.photos.jpegWithExif
import com.munserv.photos.jpegWithSharedTagValues
import com.munserv.photos.pngWithText
import com.sun.management.ThreadMXBean
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.lang.management.ManagementFactory
import java.time.Duration
import java.util.Base64
import javax.imageio.ImageIO

private enum class Edge { LEFT, RIGHT, TOP, BOTTOM }

private enum class Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

class PhotoRewriterTest {
    private val turns = PhotoTurns()
    private val rewriter = PhotoRewriter(turns, Duration.ofMillis(100))

    @Test
    fun `should answer busy when no turn comes free`() {
        val upload = encode(20, 10, "jpg")

        turns.whileFull {
            rewriter.photo(upload) shouldBe RewriteResult.Busy
            rewriter.logo(upload) shouldBe RewriteResult.Busy
        }
    }

    private fun encode(
        width: Int,
        height: Int,
        format: String,
        type: Int = BufferedImage.TYPE_INT_RGB,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(width, height, type), format, out)
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): BufferedImage = requireNotNull(ImageIO.read(ByteArrayInputStream(bytes)))

    private fun formatOf(bytes: ByteArray): PhotoFormat? = PhotoFormat.of(bytes)

    private fun RewriteResult.success(): RewriteResult.Success = shouldBeInstanceOf<RewriteResult.Success>()

    private fun assertSize(
        bytes: ByteArray,
        width: Int,
        height: Int,
    ) {
        val image = decode(bytes)
        image.width shouldBe width
        image.height shouldBe height
    }

    private fun redEdge(image: BufferedImage): Edge {
        val near = 2
        val farX = image.width - 3
        val farY = image.height - 3

        fun isRed(
            x: Int,
            y: Int,
        ) = Color(image.getRGB(x, y)).let { it.red > 200 && it.blue < 60 }

        // An edge is the red one when both of its corners are red
        val corners =
            mapOf(
                Edge.LEFT to (isRed(near, near) && isRed(near, farY)),
                Edge.RIGHT to (isRed(farX, near) && isRed(farX, farY)),
                Edge.TOP to (isRed(near, near) && isRed(farX, near)),
                Edge.BOTTOM to (isRed(near, farY) && isRed(farX, farY)),
            )
        return corners.filterValues { it }.keys.single()
    }

    /** How much this thread allocates while [block] runs, freed again or not. */
    private fun <T> allocatedMegabytes(block: () -> T): Pair<T, Long> {
        // The first photo of a JVM pays for class loading, which is not the cost of the upload
        listOf("jpg", "png").forEach { rewriter.photo(encode(8, 8, it)) }
        val threads = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        val thread = Thread.currentThread().threadId()
        val before = threads.getThreadAllocatedBytes(thread)
        val result = block()
        return result to (threads.getThreadAllocatedBytes(thread) - before) / (1024 * 1024)
    }

    private fun assertTextCostsNoMemory(part: String) {
        val upload = pngWithText(part, unpackedMegabytes = 100)

        val (result, megabytes) = allocatedMegabytes { rewriter.photo(upload) }

        result.success()
        megabytes shouldBeLessThan 50L
    }

    private fun assertLargePhotoIsCheap(format: String) {
        val upload = encode(7000, 7000, format, BufferedImage.TYPE_3BYTE_BGR)

        val (result, megabytes) = allocatedMegabytes { rewriter.photo(upload) }

        assertSize(result.success().image, 2048, 2048)
        megabytes shouldBeLessThan 100L
    }

    @Test
    fun `should not unpack the compressed text of a zTXt part`() = assertTextCostsNoMemory("zTXt")

    @Test
    fun `should not unpack the compressed text of an iTXt part`() = assertTextCostsNoMemory("iTXt")

    @Test
    fun `should not copy the bytes that many EXIF tags share`() {
        val upload = jpegWithSharedTagValues(parts = 8, tags = 5000, valueBytes = 5000)

        val (result, megabytes) = allocatedMegabytes { rewriter.photo(upload) }

        result.success()
        megabytes shouldBeLessThan 50L
    }

    @Test
    fun `should not enter the same sub-directory again for every pointer`() {
        val upload = jpegWithRepeatedGpsPointers(entries = 2700, pointers = 8000)

        val (result, megabytes) = allocatedMegabytes { rewriter.photo(upload) }

        result.success()
        megabytes shouldBeLessThan 50L
    }

    /** A JPEG whose EXIF entries are all the GPS pointer tag, each with the same list of pointers. */
    private fun jpegWithRepeatedGpsPointers(
        entries: Int,
        pointers: Int,
    ): ByteArray {
        val firstDirectory = 8
        val list = firstDirectory + 2 + entries * 12 + 4
        val tiff = java.nio.ByteBuffer.allocate(list + pointers * 4)
        tiff.put("MM".toByteArray()).putShort(42).putInt(firstDirectory)
        tiff.putShort(entries.toShort())
        repeat(entries) {
            tiff
                .putShort(ExifIFD0Directory.TAG_GPS_INFO_OFFSET.toShort())
                .putShort(4)
                .putInt(pointers)
                .putInt(list)
        }
        tiff.putInt(0)
        repeat(pointers) { tiff.putInt(firstDirectory) }

        val exif = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff.array()
        val length = exif.size + 2
        val header = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte())
        val jpeg = encode(8, 8, "jpg")
        return jpeg.copyOfRange(0, 2) + header + exif + jpeg.copyOfRange(2, jpeg.size)
    }

    @Test
    fun `should still read the orientation, time, offset and place`() {
        val upload =
            jpegWithExif(
                width = 80,
                height = 40,
                orientation = 6,
                takenAt = "2026:12:28 09:15:00",
                offset = "+02:00",
                latitude = -26.138,
                longitude = 27.9845,
            )

        val metadata = requireNotNull(exifOf(upload))

        val main = metadata.getFirstDirectoryOfType(ExifIFD0Directory::class.java)
        main.getInteger(ExifDirectoryBase.TAG_ORIENTATION) shouldBe 6
        val taken = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory::class.java)
        taken.getString(ExifDirectoryBase.TAG_DATETIME_ORIGINAL) shouldBe "2026:12:28 09:15:00"
        taken.getString(ExifDirectoryBase.TAG_TIME_ZONE_ORIGINAL) shouldBe "+02:00"
        val place = requireNotNull(metadata.getFirstDirectoryOfType(GpsDirectory::class.java).geoLocation)
        place.latitude shouldBe (-26.138 plusOrMinus 0.0001)
        place.longitude shouldBe (27.9845 plusOrMinus 0.0001)
    }

    @Test
    fun `should read a png of 7000 by 7000 in little memory`() = assertLargePhotoIsCheap("png")

    @Test
    fun `should read a jpeg of 7000 by 7000 in little memory`() = assertLargePhotoIsCheap("jpg")

    @Test
    fun `should scale a 4000 by 3000 photo to 2048 by 1536 with a 320 thumbnail`() {
        val result = rewriter.photo(encode(4000, 3000, "jpg")).success()

        assertSize(result.image, 2048, 1536)
        assertSize(result.thumbnail, 320, 240)
    }

    @Test
    fun `should keep a small photo at its own size`() {
        val result = rewriter.photo(encode(200, 100, "png")).success()

        assertSize(result.image, 200, 100)
        assertSize(result.thumbnail, 200, 100)
        formatOf(result.image) shouldBe PhotoFormat.JPEG
    }

    private fun greenCorner(image: BufferedImage): Corner {
        val near = 2
        val farX = image.width - 3
        val farY = image.height - 3
        val corners =
            mapOf(
                Corner.TOP_LEFT to (near to near),
                Corner.TOP_RIGHT to (farX to near),
                Corner.BOTTOM_LEFT to (near to farY),
                Corner.BOTTOM_RIGHT to (farX to farY),
            )
        return corners
            .filterValues { (x, y) -> Color(image.getRGB(x, y)).let { it.green > 200 && it.red < 60 && it.blue < 60 } }
            .keys
            .single()
    }

    @Test
    fun `should turn the photo upright for each of the eight orientations`() {
        val expected =
            listOf(
                Edge.LEFT to Corner.TOP_RIGHT,
                Edge.RIGHT to Corner.TOP_LEFT,
                Edge.RIGHT to Corner.BOTTOM_LEFT,
                Edge.LEFT to Corner.BOTTOM_RIGHT,
                Edge.TOP to Corner.BOTTOM_LEFT,
                Edge.TOP to Corner.BOTTOM_RIGHT,
                Edge.BOTTOM to Corner.TOP_RIGHT,
                Edge.BOTTOM to Corner.TOP_LEFT,
            )

        expected.forEachIndexed { index, (edge, corner) ->
            val orientation = index + 1
            val result = rewriter.photo(jpegWithExif(width = 80, height = 40, orientation = orientation)).success()

            listOf(result.image, result.thumbnail).forEach { bytes ->
                val image = decode(bytes)
                val turned = orientation >= 5
                Triple(orientation, image.width, image.height) shouldBe
                    Triple(orientation, if (turned) 40 else 80, if (turned) 80 else 40)
                Triple(orientation, redEdge(image), greenCorner(image)) shouldBe Triple(orientation, edge, corner)
            }
        }
    }

    @Test
    fun `should write no EXIF, GPS or XMP from the upload`() {
        val upload =
            jpegWithExif(
                width = 80,
                height = 40,
                orientation = 3,
                takenAt = "2026:12:28 09:15:00",
                offset = "+02:00",
                latitude = -26.138,
                longitude = 27.9845,
            )

        val result = rewriter.photo(upload).success()

        listOf(result.image, result.thumbnail).forEach { bytes ->
            ImageMetadataReader
                .readMetadata(bytes.inputStream())
                .directories
                .filter { it is ExifDirectoryBase || it is GpsDirectory || it is XmpDirectory } shouldBe emptyList()
        }
    }

    @Test
    fun `should write a logo as a png that stays transparent`() {
        val result = rewriter.logo(encode(400, 400, "png", BufferedImage.TYPE_INT_ARGB)).success()

        formatOf(result.image) shouldBe PhotoFormat.PNG
        decode(result.image).getRGB(0, 0) ushr 24 shouldBe 0
    }

    @Test
    fun `should put a transparent photo on white`() {
        val result = rewriter.photo(encode(400, 400, "png", BufferedImage.TYPE_INT_ARGB)).success()

        listOf(result.image, result.thumbnail).forEach {
            (decode(it).getRGB(0, 0) and 0xFFFFFF) shouldBe 0xFFFFFF
        }
    }

    @Test
    fun `should read a webp`() {
        val bytes = Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==")

        val result = rewriter.photo(bytes).success()

        assertSize(result.image, 1, 1)
    }

    private fun assertRefusedCheaply(
        upload: ByteArray,
        rewrite: (ByteArray) -> RewriteResult = rewriter::photo,
    ) {
        val (result, megabytes) = allocatedMegabytes { rewrite(upload) }

        result.shouldBeInstanceOf<RewriteResult.Unreadable>()
        megabytes shouldBeLessThan 10L
    }

    @Test
    fun `should refuse a webp of 7000 by 7000 in little memory`() = assertRefusedCheaply(webpOf(7000, 7000))

    @Test
    fun `should read a webp of 2000 by 2000 in little memory`() {
        val upload = webpOf(2000, 2000)

        val (result, megabytes) = allocatedMegabytes { rewriter.photo(upload) }

        assertSize(result.success().image, 2000, 2000)
        megabytes shouldBeLessThan 100L
    }

    @Test
    fun `should refuse a webp of 2001 by 2000 in little memory`() = assertRefusedCheaply(webpOf(2001, 2000))

    @Test
    fun `should refuse a webp that ends before its picture is complete`() {
        val upload =
            Base64.getDecoder().decode(
                "UklGRlwAAABXRUJQVlA4TFAAAAAvr8TgAP8nJEjw/3jrBEzA/Ce2e3gUAICQJNu2Yq2xjbbtLtu2ray0bdt22bZtd7Vt99hW" +
                    "/EZE/6MUxHeQvs8gGebvROUUNmiaFGSX+14YSQ==",
            )

        assertRefusedCheaply(upload)
    }

    @Test
    fun `should refuse a webp picture larger than its canvas in little memory`() = assertRefusedCheaply(webpOnCanvas(100, 100, 7600, 7600))

    @Test
    fun `should refuse a logo whose webp picture is larger than its canvas`() =
        assertRefusedCheaply(webpOnCanvas(100, 100, 7600, 7600), rewriter::logo)

    @Test
    fun `should read a webp whose picture has the size of its canvas`() {
        val result = rewriter.photo(webpOnCanvas(300, 200, 300, 200)).success()

        assertSize(result.image, 300, 200)
    }

    @Test
    fun `should refuse a webp with a chunk that ends past the end of the file`() {
        val upload =
            webpFile(
                webpChunk("VP8X", canvas(300, 200)),
                pictureChunk(300, 200),
                webpChunk("JUNK", ByteArray(2), length = 1000),
            )

        assertRefusedCheaply(upload)
    }

    @Test
    fun `should refuse an animated webp`() {
        val upload = webpFile(webpChunk("VP8X", canvas(100, 100)), webpChunk("ANMF", ByteArray(16)))

        assertRefusedCheaply(upload)
    }

    @Test
    fun `should refuse a webp that hides a large picture inside its canvas chunk`() {
        val hidden = canvas(100, 100) + pictureChunk(7600, 7600)
        val upload = webpFile(webpChunk("VP8X", hidden), pictureChunk(100, 100))

        assertRefusedCheaply(upload)
    }

    @Test
    fun `should skip the padding byte of a chunk as the reader does`() {
        val odd = webpChunk("JUNK", ByteArray(1))
        val small = webpFile(webpChunk("VP8X", canvas(300, 200)), odd, pictureChunk(300, 200))
        val large = webpFile(webpChunk("VP8X", canvas(100, 100)), odd, pictureChunk(7600, 7600))

        assertSize(rewriter.photo(small).success().image, 300, 200)
        assertRefusedCheaply(large)
    }

    @Test
    fun `should refuse a webp with two pictures`() {
        val upload = webpFile(webpChunk("VP8X", canvas(300, 200)), pictureChunk(300, 200), pictureChunk(300, 200))

        assertRefusedCheaply(upload)
    }

    @Test
    fun `should refuse a webp with two alpha chunks`() {
        val alpha = webpChunk("ALPH", ByteArray(2))
        val upload = webpFile(webpChunk("VP8X", canvas(300, 200)), alpha, alpha, pictureChunk(300, 200))

        assertRefusedCheaply(upload)
    }

    @Test
    fun `should return unreadable when bytes are not an image`() {
        rewriter.photo("not an image".toByteArray()).shouldBeInstanceOf<RewriteResult.Unreadable>()
    }

    @Test
    fun `should return unreadable when the image is truncated`() {
        val bytes = encode(200, 100, "png").copyOf(40)

        rewriter.photo(bytes).shouldBeInstanceOf<RewriteResult.Unreadable>()
    }

    @Test
    fun `should return unreadable when the image has more than sixty million pixels`() {
        val bytes = encode(8000, 8000, "png", BufferedImage.TYPE_BYTE_BINARY)

        rewriter.photo(bytes).shouldBeInstanceOf<RewriteResult.Unreadable>()
    }
}
