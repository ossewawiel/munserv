package com.munserv.photos.service

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface ThumbnailResult {
    class Success(
        val jpeg: ByteArray,
        val width: Int,
        val height: Int,
    ) : ThumbnailResult

    data class Unreadable(
        val reason: String,
    ) : ThumbnailResult
}

/**
 * Makes the JPEG thumbnail of a photo, and so proves the bytes are a readable image.
 */
class PhotoThumbnailer {
    companion object {
        const val THUMBNAIL_MAX_EDGE = 320
        const val MAX_SOURCE_PIXELS = 60_000_000L
    }

    init {
        // Registers the WebP reader when ImageIO runs inside the Spring Boot jar
        ImageIO.scanForPlugins()
    }

    fun thumbnail(bytes: ByteArray): ThumbnailResult =
        try {
            ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { input ->
                val readers = ImageIO.getImageReaders(input)
                if (!readers.hasNext()) {
                    ThumbnailResult.Unreadable("No image reader for these bytes")
                } else {
                    val reader = readers.next()
                    try {
                        reader.input = input
                        render(reader)
                    } finally {
                        reader.dispose()
                    }
                }
            }
        } catch (e: IOException) {
            ThumbnailResult.Unreadable("Image could not be processed: ${e.message}")
        } catch (e: RuntimeException) {
            // Image readers also report corrupt data with unchecked exceptions
            ThumbnailResult.Unreadable("Image could not be processed: ${e.message}")
        }

    private fun render(reader: ImageReader): ThumbnailResult {
        val width = reader.getWidth(0)
        val height = reader.getHeight(0)
        if (width.toLong() * height > MAX_SOURCE_PIXELS) {
            return ThumbnailResult.Unreadable("Image has more than $MAX_SOURCE_PIXELS pixels")
        }

        val longestEdge = max(width, height)
        val step = max(1, longestEdge / (THUMBNAIL_MAX_EDGE * 2))
        val param = reader.defaultReadParam.apply { setSourceSubsampling(step, step, 0, 0) }
        val source = reader.read(0, param)

        val scale = min(longestEdge, THUMBNAIL_MAX_EDGE).toDouble() / longestEdge
        val targetWidth = max(1, (width * scale).roundToInt())
        val targetHeight = max(1, (height * scale).roundToInt())
        val target = BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB)
        val graphics = target.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            graphics.color = Color.WHITE
            graphics.fillRect(0, 0, targetWidth, targetHeight)
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null)
        } finally {
            graphics.dispose()
        }

        val out = ByteArrayOutputStream()
        ImageIO.write(target, "jpg", out)
        return ThumbnailResult.Success(out.toByteArray(), targetWidth, targetHeight)
    }
}
