package com.munserv.photos.service

import com.munserv.issues.domain.IssueId
import com.munserv.photos.domain.IssuePhoto
import com.munserv.photos.domain.PhotoId

/**
 * Sealed result type for photo operations.
 * Following the same pattern as IssueResult.
 */
sealed interface PhotoResult {
    data class Success(
        val photo: IssuePhoto,
    ) : PhotoResult

    data class NotFound(
        val id: PhotoId,
    ) : PhotoResult

    /** The issue already has a photo with the id that the upload gave. */
    data class AlreadyStored(
        val photo: IssuePhoto,
    ) : PhotoResult

    /** A photo of another issue has the id that the upload gave. */
    data class IdTaken(
        val id: PhotoId,
    ) : PhotoResult

    data class ValidationError(
        val errors: List<String>,
    ) : PhotoResult

    data class StorageError(
        val message: String,
    ) : PhotoResult

    data class Forbidden(
        val message: String,
    ) : PhotoResult

    data class IssueNotFound(
        val id: IssueId,
    ) : PhotoResult
}

/**
 * Result for upload operations.
 */
sealed interface UploadResult {
    data class Success(
        val fileName: String,
        val thumbnailFileName: String,
    ) : UploadResult

    data class ValidationError(
        val errors: List<String>,
    ) : UploadResult

    data class StorageError(
        val message: String,
    ) : UploadResult
}
