package com.munserv.photos.service

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

private const val ONE_PIXEL_WEBP = "UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA=="

/** Where the VP8L header holds its two sizes: behind the signature byte of the first chunk. */
private const val SIZES_AT = 21
private const val SIZE_BITS = 14
private const val RIFF_HEADER = 12
private const val CHUNK_HEADER = 8

/** A lossless WebP of one colour: the 1 by 1 file with another size in its header. */
internal fun webpOf(
    width: Int,
    height: Int,
): ByteArray {
    val bytes = Base64.getDecoder().decode(ONE_PIXEL_WEBP)
    val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val otherBits = header.getInt(SIZES_AT) and (-1 shl (2 * SIZE_BITS))
    header.putInt(SIZES_AT, otherBits or (width - 1) or ((height - 1) shl SIZE_BITS))
    return bytes
}

/** A RIFF chunk: its name, its length and its data, padded to an even length. */
internal fun webpChunk(
    name: String,
    data: ByteArray,
    length: Int = data.size,
): ByteArray =
    ByteBuffer
        .allocate(CHUNK_HEADER + data.size + data.size % 2)
        .order(ByteOrder.LITTLE_ENDIAN)
        .put(name.toByteArray(Charsets.US_ASCII))
        .putInt(length)
        .put(data)
        .array()

/** The data of a VP8X chunk for a canvas of [width] by [height]. */
internal fun canvas(
    width: Int,
    height: Int,
): ByteArray {
    fun threeBytes(value: Int) = ByteArray(3) { (value shr (8 * it)).toByte() }
    return byteArrayOf(0x10, 0, 0, 0) + threeBytes(width - 1) + threeBytes(height - 1)
}

internal fun webpFile(vararg chunks: ByteArray): ByteArray {
    val body = chunks.fold("WEBP".toByteArray(Charsets.US_ASCII)) { all, chunk -> all + chunk }
    return webpChunk("RIFF", body)
}

/** The picture chunk of [webpOf]. */
internal fun pictureChunk(
    width: Int,
    height: Int,
): ByteArray = webpOf(width, height).let { it.copyOfRange(RIFF_HEADER, it.size) }

/** A WebP that names a canvas of its own beside the size of its picture. */
internal fun webpOnCanvas(
    canvasWidth: Int,
    canvasHeight: Int,
    width: Int,
    height: Int,
): ByteArray = webpFile(webpChunk("VP8X", canvas(canvasWidth, canvasHeight)), pictureChunk(width, height))
