package com.munserv.photos.service

import java.io.ByteArrayInputStream
import javax.imageio.IIOException
import javax.imageio.ImageIO
import javax.imageio.stream.ImageInputStream
import javax.imageio.stream.MemoryCacheImageInputStream

private const val WEBP_PADDING = 16

private const val RIFF_HEADER = 12
private const val CHUNK_HEADER = 8
private const val FOUR_BYTES = 4
private const val CANVAS_LENGTH = 10L
private const val CANVAS_WIDTH_AT = 4
private const val CANVAS_HEIGHT_AT = 7
private const val CANVAS_SIDE_BYTES = 3
private const val LOSSY_WIDTH_AT = 6
private const val LOSSY_HEIGHT_AT = 8
private const val LOSSY_SIDE_BYTES = 2
private const val LOSSLESS_SIZES_AT = 1
private const val SIDE_BITS = 14
private const val SIDE_MASK = (1L shl SIDE_BITS) - 1

/**
 * The stream an image reader reads an upload from.
 *
 * The WebP reader looks past the bits it needs, and at the end of a file it tries again for each of them,
 * which takes gigabytes. The zeros behind a WebP let a healthy file end; the exception at their end stops
 * a broken one.
 */
internal fun photoInputOf(bytes: ByteArray): ImageInputStream =
    if (PhotoFormat.of(bytes) == PhotoFormat.WEBP) {
        EndingInputStream(bytes.copyOf(bytes.size + WEBP_PADDING))
    } else {
        ImageIO.createImageInputStream(ByteArrayInputStream(bytes))
    }

private class EndingInputStream(
    bytes: ByteArray,
) : MemoryCacheImageInputStream(ByteArrayInputStream(bytes)) {
    override fun read(): Int = beforeEnd(super.read())

    override fun read(
        b: ByteArray,
        off: Int,
        len: Int,
    ): Int = beforeEnd(super.read(b, off, len))

    private fun beforeEnd(read: Int): Int = if (read < 0) throw IIOException("The file ends too early") else read
}

private class WebpChunk(
    val name: String,
    val dataAt: Int,
    val length: Long,
)

private data class WebpSize(
    val width: Long,
    val height: Long,
) {
    fun fitsIn(other: WebpSize): Boolean = width <= other.width && height <= other.height
}

/**
 * False for a WebP whose picture can be larger than the size the reader reports, which is the size of the
 * canvas. Such a picture is what costs the memory. True for any other format.
 */
internal fun webpFrameFits(bytes: ByteArray): Boolean {
    if (PhotoFormat.of(bytes) != PhotoFormat.WEBP) return true
    val chunks = generateSequence(chunkAt(bytes, RIFF_HEADER.toLong())) { chunkAt(bytes, nextAt(it)) }.toList()
    val canvasChunk = chunks.firstOrNull()?.takeIf { it.name == "VP8X" }
    // The reader does not skip a canvas chunk by its length, so only the fixed length hides nothing
    val wellFormed =
        chunks.all {
            it.length <= bytes.size - it.dataAt &&
                it.name != "ANMF" &&
                (it.name != "VP8X" || (it === canvasChunk && it.length == CANVAS_LENGTH))
        }
    // The reader decodes every picture and every alpha chunk, so each further one costs time and memory again
    val single =
        chunks.count { it.name == "VP8 " || it.name == "VP8L" } <= 1 && chunks.count { it.name == "ALPH" } <= 1
    if (!wellFormed || !single || canvasChunk == null) return wellFormed && single
    val canvas = canvasOf(bytes, canvasChunk.dataAt)
    return chunks.mapNotNull { pictureOf(bytes, it) }.all { it.fitsIn(canvas) }
}

private fun chunkAt(
    bytes: ByteArray,
    at: Long,
): WebpChunk? {
    if (at + CHUNK_HEADER > bytes.size) return null
    val start = at.toInt()
    return WebpChunk(
        name = String(bytes, start, FOUR_BYTES, Charsets.US_ASCII),
        dataAt = start + CHUNK_HEADER,
        length = numberAt(bytes, start + FOUR_BYTES, FOUR_BYTES),
    )
}

/** A chunk of an odd length has a byte of padding behind it. */
private fun nextAt(chunk: WebpChunk): Long = chunk.dataAt + chunk.length + chunk.length % 2

/** The number at [at], lowest byte first. Bytes past the end count as zero, as the reader gets them. */
private fun numberAt(
    bytes: ByteArray,
    at: Int,
    count: Int,
): Long =
    (0 until count).fold(0L) { number, i ->
        number or ((bytes.getOrElse(at + i) { 0 }.toLong() and 0xFF) shl (Byte.SIZE_BITS * i))
    }

private fun canvasOf(
    bytes: ByteArray,
    dataAt: Int,
): WebpSize =
    WebpSize(
        width = numberAt(bytes, dataAt + CANVAS_WIDTH_AT, CANVAS_SIDE_BYTES) + 1,
        height = numberAt(bytes, dataAt + CANVAS_HEIGHT_AT, CANVAS_SIDE_BYTES) + 1,
    )

/** The size a picture chunk holds for itself, null for any other chunk. */
private fun pictureOf(
    bytes: ByteArray,
    chunk: WebpChunk,
): WebpSize? =
    when (chunk.name) {
        "VP8 " -> {
            WebpSize(
                width = numberAt(bytes, chunk.dataAt + LOSSY_WIDTH_AT, LOSSY_SIDE_BYTES) and SIDE_MASK,
                height = numberAt(bytes, chunk.dataAt + LOSSY_HEIGHT_AT, LOSSY_SIDE_BYTES) and SIDE_MASK,
            )
        }

        "VP8L" -> {
            val sizes = numberAt(bytes, chunk.dataAt + LOSSLESS_SIZES_AT, FOUR_BYTES)
            WebpSize(width = (sizes and SIDE_MASK) + 1, height = ((sizes shr SIDE_BITS) and SIDE_MASK) + 1)
        }

        else -> {
            null
        }
    }
