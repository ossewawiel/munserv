package com.munserv.photos.service

/** The photo formats an upload may have, told by its first bytes. */
enum class PhotoFormat {
    JPEG,
    PNG,
    WEBP,
    ;

    companion object {
        /** How many bytes [of] needs to tell the format. */
        const val SIGNATURE_LENGTH = 12

        private val JPEG_START = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        private val PNG_START = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10)
        private val RIFF = "RIFF".toByteArray(Charsets.US_ASCII)
        private val WEBP_MARK = "WEBP".toByteArray(Charsets.US_ASCII)
        private const val WEBP_MARK_AT = 8

        fun of(bytes: ByteArray): PhotoFormat? =
            when {
                bytes.holds(JPEG_START) -> JPEG
                bytes.holds(PNG_START) -> PNG
                bytes.holds(RIFF) && bytes.holds(WEBP_MARK, WEBP_MARK_AT) -> WEBP
                else -> null
            }

        private fun ByteArray.holds(
            expected: ByteArray,
            at: Int = 0,
        ): Boolean = size >= at + expected.size && expected.indices.all { this[at + it] == expected[it] }
    }
}
