package com.munserv.photos.service

import com.drew.imaging.ImageMetadataReader
import com.drew.imaging.ImageProcessingException
import com.drew.metadata.exif.ExifIFD0Directory
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.ImageWriteParam
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface RewriteResult {
    class Success(
        val image: ByteArray,
        val thumbnail: ByteArray,
    ) : RewriteResult

    data class Unreadable(
        val reason: String,
    ) : RewriteResult
}

/**
 * Writes an upload again from its pixels alone: upright, no longer than [PHOTO_MAX_EDGE],
 * and without any of the metadata the file came with.
 */
class PhotoRewriter {
    companion object {
        const val PHOTO_MAX_EDGE = 2048
        const val THUMBNAIL_MAX_EDGE = 320
        const val MAX_SOURCE_PIXELS = 60_000_000L
        private const val JPEG_QUALITY = 0.85f
        private const val UPRIGHT = 1
        private const val LAST_ORIENTATION = 8
        private const val FIRST_QUARTER_TURNED = 5
    }

    init {
        // Registers the WebP reader when ImageIO runs inside the Spring Boot jar
        ImageIO.scanForPlugins()
    }

    /** A JPEG on white, with its JPEG thumbnail. */
    fun photo(bytes: ByteArray): RewriteResult = rewrite(bytes, BufferedImage.TYPE_INT_RGB, ::jpeg)

    /** A PNG that keeps its transparency, with its JPEG thumbnail. */
    fun logo(bytes: ByteArray): RewriteResult = rewrite(bytes, BufferedImage.TYPE_INT_ARGB, ::png)

    private fun rewrite(
        bytes: ByteArray,
        imageType: Int,
        encode: (BufferedImage) -> ByteArray,
    ): RewriteResult =
        try {
            ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { input ->
                val readers = ImageIO.getImageReaders(input)
                if (!readers.hasNext()) {
                    RewriteResult.Unreadable("No image reader for these bytes")
                } else {
                    val reader = readers.next()
                    try {
                        reader.input = input
                        render(reader, orientationOf(bytes), imageType, encode)
                    } finally {
                        reader.dispose()
                    }
                }
            }
        } catch (e: IOException) {
            RewriteResult.Unreadable("Image could not be processed: ${e.message}")
        } catch (e: RuntimeException) {
            // Image readers also report corrupt data with unchecked exceptions
            RewriteResult.Unreadable("Image could not be processed: ${e.message}")
        }

    private fun render(
        reader: ImageReader,
        orientation: Int,
        imageType: Int,
        encode: (BufferedImage) -> ByteArray,
    ): RewriteResult {
        val width = reader.getWidth(0)
        val height = reader.getHeight(0)
        if (width.toLong() * height > MAX_SOURCE_PIXELS) {
            return RewriteResult.Unreadable("Image has more than $MAX_SOURCE_PIXELS pixels")
        }

        val step = max(1, max(width, height) / (PHOTO_MAX_EDGE * 2))
        val param = reader.defaultReadParam.apply { setSourceSubsampling(step, step, 0, 0) }
        val source = reader.read(0, param)

        val (targetWidth, targetHeight) = fit(width, height, PHOTO_MAX_EDGE)
        val image = draw(source, targetWidth, targetHeight, orientation, imageType)
        return RewriteResult.Success(encode(image), thumbnailOf(image))
    }

    /** The EXIF orientation of the upload, upright when it names none that can be read. */
    private fun orientationOf(bytes: ByteArray): Int {
        val orientation =
            try {
                ImageMetadataReader
                    .readMetadata(ByteArrayInputStream(bytes))
                    .getFirstDirectoryOfType(ExifIFD0Directory::class.java)
                    ?.getInteger(ExifIFD0Directory.TAG_ORIENTATION)
            } catch (e: ImageProcessingException) {
                // Broken metadata does not make the picture unreadable
                null
            } catch (e: IOException) {
                null
            }
        return orientation?.takeIf { it in UPRIGHT..LAST_ORIENTATION } ?: UPRIGHT
    }

    private fun fit(
        width: Int,
        height: Int,
        maxEdge: Int,
    ): Pair<Int, Int> {
        val longestEdge = max(width, height)
        val scale = min(longestEdge, maxEdge).toDouble() / longestEdge
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }

    /**
     * Draws [source] at [width] by [height] and then turns it the way [orientation] says.
     * An image type without alpha gets a white background.
     */
    private fun draw(
        source: BufferedImage,
        width: Int,
        height: Int,
        orientation: Int,
        imageType: Int,
    ): BufferedImage {
        val quarterTurned = orientation >= FIRST_QUARTER_TURNED
        val target = BufferedImage(if (quarterTurned) height else width, if (quarterTurned) width else height, imageType)
        val graphics = target.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            if (!target.colorModel.hasAlpha()) {
                graphics.color = Color.WHITE
                graphics.fillRect(0, 0, target.width, target.height)
            }
            graphics.transform(turn(orientation, width.toDouble(), height.toDouble()))
            graphics.drawImage(source, 0, 0, width, height, null)
        } finally {
            graphics.dispose()
        }
        return target
    }

    /** Maps a point of the stored picture, [w] by [h], to its upright place, per the EXIF standard. */
    private fun turn(
        orientation: Int,
        w: Double,
        h: Double,
    ): AffineTransform =
        when (orientation) {
            2 -> AffineTransform(-1.0, 0.0, 0.0, 1.0, w, 0.0)
            3 -> AffineTransform(-1.0, 0.0, 0.0, -1.0, w, h)
            4 -> AffineTransform(1.0, 0.0, 0.0, -1.0, 0.0, h)
            5 -> AffineTransform(0.0, 1.0, 1.0, 0.0, 0.0, 0.0)
            6 -> AffineTransform(0.0, 1.0, -1.0, 0.0, h, 0.0)
            7 -> AffineTransform(0.0, -1.0, -1.0, 0.0, h, w)
            8 -> AffineTransform(0.0, -1.0, 1.0, 0.0, 0.0, w)
            else -> AffineTransform()
        }

    private fun thumbnailOf(image: BufferedImage): ByteArray {
        val (width, height) = fit(image.width, image.height, THUMBNAIL_MAX_EDGE)
        // Halving first keeps fine detail from breaking up on the last, large step down
        val halved =
            generateSequence(image) {
                if (it.width >= width * 2 && it.height >= height * 2) {
                    draw(it, it.width / 2, it.height / 2, UPRIGHT, image.type)
                } else {
                    null
                }
            }.last()
        return jpeg(draw(halved, width, height, UPRIGHT, BufferedImage.TYPE_INT_RGB))
    }

    private fun jpeg(image: BufferedImage): ByteArray {
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        val out = ByteArrayOutputStream()
        try {
            ImageIO.createImageOutputStream(out).use { output ->
                writer.output = output
                val param =
                    writer.defaultWriteParam.apply {
                        compressionMode = ImageWriteParam.MODE_EXPLICIT
                        compressionQuality = JPEG_QUALITY
                    }
                writer.write(null, IIOImage(image, null, null), param)
            }
        } finally {
            writer.dispose()
        }
        return out.toByteArray()
    }

    private fun png(image: BufferedImage): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }
}
