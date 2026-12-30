package com.munserv.photos.service

/** The bytes of one stored file, or why there are none. */
sealed interface PhotoFileResult {
    class Found(
        val bytes: ByteArray,
    ) : PhotoFileResult

    data object NotFound : PhotoFileResult

    data class StorageError(
        val message: String,
    ) : PhotoFileResult
}
