package com.munserv.photos

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ASCII = 2
private const val SHORT = 3
private const val LONG = 4
private const val RATIONAL = 5
private const val UNDEFINED = 7
private const val FIRST_UNKNOWN_TAG = 0x1000
private const val TIFF_HEADER_SIZE = 8
private const val ENTRY_SIZE = 12
private const val INLINE_SIZE = 4
private const val SECONDS_SCALE = 10_000

private class Entry(
    val tag: Int,
    val type: Int,
    val count: Int,
    val value: ByteArray,
)

private fun bytes(write: DataOutputStream.() -> Unit): ByteArray {
    val out = ByteArrayOutputStream()
    DataOutputStream(out).write()
    return out.toByteArray()
}

private fun ascii(
    tag: Int,
    text: String,
): Entry {
    val value = (text + '\u0000').toByteArray(Charsets.US_ASCII)
    return Entry(tag, ASCII, value.size, value)
}

private fun pointer(
    tag: Int,
    offset: Int,
) = Entry(tag, LONG, 1, bytes { writeInt(offset) })

/** Degrees, minutes and seconds, as EXIF writes a coordinate. */
private fun coordinate(
    tag: Int,
    decimal: Double,
): Entry {
    val absolute = abs(decimal)
    val degrees = absolute.toInt()
    val minutes = ((absolute - degrees) * 60).toInt()
    val seconds = (absolute - degrees - minutes / 60.0) * 3600
    val parts = listOf(degrees, 1, minutes, 1, (seconds * SECONDS_SCALE).roundToInt(), SECONDS_SCALE)
    return Entry(tag, RATIONAL, parts.size / 2, bytes { parts.forEach { writeInt(it) } })
}

/** One image file directory that starts [start] bytes into the TIFF block, with its long values behind it. */
private fun directory(
    entries: List<Entry>,
    start: Int,
): ByteArray {
    var valueOffset = start + 2 + entries.size * ENTRY_SIZE + INLINE_SIZE
    return bytes {
        writeShort(entries.size)
        entries.forEach { entry ->
            writeShort(entry.tag)
            writeShort(entry.type)
            writeInt(entry.count)
            if (entry.value.size > INLINE_SIZE) {
                writeInt(valueOffset)
                valueOffset += entry.value.size
            } else {
                write(entry.value.copyOf(INLINE_SIZE))
            }
        }
        writeInt(0)
        entries.filter { it.value.size > INLINE_SIZE }.forEach { write(it.value) }
    }
}

private fun tiff(
    orientation: Int,
    model: String?,
    exif: List<Entry>,
    gps: List<Entry>,
): ByteArray {
    fun ifd0(
        exifAt: Int,
        gpsAt: Int,
    ) = directory(
        listOfNotNull(
            model?.let { ascii(0x0110, it) },
            Entry(0x0112, SHORT, 1, bytes { writeShort(orientation) }),
            pointer(0x8769, exifAt).takeIf { exif.isNotEmpty() },
            pointer(0x8825, gpsAt).takeIf { gps.isNotEmpty() },
        ),
        TIFF_HEADER_SIZE,
    )

    // The pointers do not change the size of IFD0, so it can be measured with zeros
    val exifAt = TIFF_HEADER_SIZE + ifd0(0, 0).size
    val exifBlock = if (exif.isEmpty()) ByteArray(0) else directory(exif, exifAt)
    val gpsAt = exifAt + exifBlock.size
    val gpsBlock = if (gps.isEmpty()) ByteArray(0) else directory(gps, gpsAt)
    val header =
        bytes {
            writeBytes("MM")
            writeShort(42)
            writeInt(TIFF_HEADER_SIZE)
        }
    return header + ifd0(exifAt, gpsAt) + exifBlock + gpsBlock
}

/** A JPEG with [parts] EXIF parts, in each of which [tags] tags all point at the same [valueBytes] bytes. */
fun jpegWithSharedTagValues(
    parts: Int,
    tags: Int,
    valueBytes: Int,
): ByteArray {
    val valueAt = TIFF_HEADER_SIZE + 2 + tags * ENTRY_SIZE + INLINE_SIZE
    val body =
        bytes {
            writeBytes("Exif\u0000\u0000MM")
            writeShort(42)
            writeInt(TIFF_HEADER_SIZE)
            writeShort(tags)
            repeat(tags) {
                writeShort(FIRST_UNKNOWN_TAG + it)
                writeShort(UNDEFINED)
                writeInt(valueBytes)
                writeInt(valueAt)
            }
            writeInt(0)
            write(ByteArray(valueBytes))
        }
    val app1 =
        bytes {
            writeShort(0xFFE1)
            writeShort(body.size + 2)
            write(body)
        }
    val jpeg = jpegWithExif(width = 80, height = 40)
    val hostile = bytes { repeat(parts) { write(app1) } }
    return jpeg.copyOfRange(0, 2) + hostile + jpeg.copyOfRange(2, jpeg.size)
}

/**
 * A JPEG with a red left half, a blue right half with a green top right corner, and the EXIF a phone would write.
 * [takenAt] is `yyyy:MM:dd HH:mm:ss` and [offset] is `+02:00`, as EXIF holds them.
 */
fun jpegWithExif(
    width: Int,
    height: Int,
    orientation: Int = 1,
    takenAt: String? = null,
    offset: String? = null,
    latitude: Double? = null,
    longitude: Double? = null,
    model: String? = null,
): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    graphics.color = Color.RED
    graphics.fillRect(0, 0, width / 2, height)
    graphics.color = Color.BLUE
    graphics.fillRect(width / 2, 0, width - width / 2, height)
    // Tells a mirrored picture from a turned one
    val corner = minOf(width, height) / 4
    graphics.color = Color.GREEN
    graphics.fillRect(width - corner, 0, corner, corner)
    graphics.dispose()
    val jpeg = ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()

    val exif = listOfNotNull(takenAt?.let { ascii(0x9003, it) }, offset?.let { ascii(0x9011, it) })
    val gps =
        listOfNotNull(
            latitude?.let { ascii(1, if (it < 0) "S" else "N") },
            latitude?.let { coordinate(2, it) },
            longitude?.let { ascii(3, if (it < 0) "W" else "E") },
            longitude?.let { coordinate(4, it) },
        )
    val body = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII) + tiff(orientation, model, exif, gps)
    val app1 =
        bytes {
            writeShort(0xFFE1)
            writeShort(body.size + 2)
            write(body)
        }
    return jpeg.copyOfRange(0, 2) + app1 + jpeg.copyOfRange(2, jpeg.size)
}
