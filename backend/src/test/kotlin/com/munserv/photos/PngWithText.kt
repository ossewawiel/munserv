package com.munserv.photos

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

private const val MEGABYTE = 1024 * 1024
private const val BIT_DEPTH = 8
private const val COLOUR_TYPE_RGB = 2

private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10)

private fun bytes(write: DataOutputStream.() -> Unit): ByteArray {
    val out = ByteArrayOutputStream()
    DataOutputStream(out).write()
    return out.toByteArray()
}

private fun chunk(
    name: String,
    data: ByteArray,
): ByteArray {
    val named = name.toByteArray(Charsets.US_ASCII) + data
    val crc = CRC32().apply { update(named) }
    return bytes {
        writeInt(data.size)
        write(named)
        writeInt(crc.value.toInt())
    }
}

/** [pieces] copies of [piece], deflated one after another so the whole never sits in memory. */
private fun deflated(
    piece: ByteArray,
    pieces: Int,
): ByteArray {
    val out = ByteArrayOutputStream()
    val deflater = Deflater()
    DeflaterOutputStream(out, deflater).use { stream -> repeat(pieces) { stream.write(piece) } }
    deflater.end()
    return out.toByteArray()
}

/** A PNG of one pixel whose compressed text [part], `zTXt` or `iTXt`, unpacks to [unpackedMegabytes]. */
fun pngWithText(
    part: String,
    unpackedMegabytes: Int,
): ByteArray {
    val flags =
        when (part) {
            "zTXt" -> byteArrayOf(0, 0)
            "iTXt" -> byteArrayOf(0, 1, 0, 0, 0)
            else -> error("Not a compressed text part: $part")
        }
    val text = deflated(ByteArray(MEGABYTE) { 'a'.code.toByte() }, unpackedMegabytes)
    val header =
        bytes {
            writeInt(1)
            writeInt(1)
            write(byteArrayOf(BIT_DEPTH.toByte(), COLOUR_TYPE_RGB.toByte(), 0, 0, 0))
        }
    // One scanline: the filter byte and the three colours of the pixel
    val pixel = deflated(ByteArray(4), 1)
    return PNG_SIGNATURE +
        chunk("IHDR", header) +
        chunk(part, "Comment".toByteArray(Charsets.US_ASCII) + flags + text) +
        chunk("IDAT", pixel) +
        chunk("IEND", ByteArray(0))
}
