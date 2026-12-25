package com.munserv.photos.service

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO

class PhotoThumbnailerTest {
    private val thumbnailer = PhotoThumbnailer()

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

    private fun assertThumbnail(
        result: ThumbnailResult,
        width: Int,
        height: Int,
    ) {
        val success = result.shouldBeInstanceOf<ThumbnailResult.Success>()
        val decoded = requireNotNull(ImageIO.read(ByteArrayInputStream(success.jpeg)))
        decoded.width shouldBe width
        decoded.height shouldBe height
        success.width shouldBe width
        success.height shouldBe height
    }

    @Test
    fun `should scale a 1000 by 500 jpeg to 320 by 160`() {
        assertThumbnail(thumbnailer.thumbnail(encode(1000, 500, "jpg")), 320, 160)
    }

    @Test
    fun `should keep a 200 by 100 png at its own size`() {
        assertThumbnail(thumbnailer.thumbnail(encode(200, 100, "png")), 200, 100)
    }

    @Test
    fun `should make a jpeg from a png with transparency`() {
        val bytes = encode(400, 400, "png", BufferedImage.TYPE_INT_ARGB)

        val result = thumbnailer.thumbnail(bytes)

        assertThumbnail(result, 320, 320)
        val jpeg = result.shouldBeInstanceOf<ThumbnailResult.Success>().jpeg
        val pixel = requireNotNull(ImageIO.read(ByteArrayInputStream(jpeg))).getRGB(0, 0)
        (pixel and 0xFFFFFF) shouldBe 0xFFFFFF
    }

    @Test
    fun `should read a webp`() {
        val bytes = Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==")

        assertThumbnail(thumbnailer.thumbnail(bytes), 1, 1)
    }

    @Test
    fun `should return unreadable when bytes are not an image`() {
        thumbnailer
            .thumbnail("not an image".toByteArray())
            .shouldBeInstanceOf<ThumbnailResult.Unreadable>()
    }

    @Test
    fun `should return unreadable when the image is truncated`() {
        val bytes = encode(200, 100, "png").copyOf(40)

        thumbnailer.thumbnail(bytes).shouldBeInstanceOf<ThumbnailResult.Unreadable>()
    }

    @Test
    fun `should return unreadable when the image has more than sixty million pixels`() {
        val bytes = encode(8000, 8000, "png", BufferedImage.TYPE_BYTE_BINARY)

        thumbnailer.thumbnail(bytes).shouldBeInstanceOf<ThumbnailResult.Unreadable>()
    }
}
