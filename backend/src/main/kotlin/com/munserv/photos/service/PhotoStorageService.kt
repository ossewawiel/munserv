package com.munserv.photos.service

import com.munserv.photos.domain.PhotoId
import org.springframework.web.multipart.MultipartFile

/**
 * Interface for photo storage operations.
 * A file is known by its name alone.
 */
interface PhotoStorageService {
    /**
     * Store a new JPEG made from an uploaded photo, and return the file names.
     *
     * @param file The multipart file to rewrite
     * @param photoId The unique ID for this photo
     * @return UploadResult with file names on success, error otherwise
     */
    fun store(
        file: MultipartFile,
        photoId: PhotoId,
    ): UploadResult

    /** Like [store], but the new file is a PNG that keeps the transparency of a logo. */
    fun storeLogo(
        file: MultipartFile,
        photoId: PhotoId,
    ): UploadResult

    /** The bytes of a stored file. */
    fun read(fileName: String): PhotoFileResult

    /**
     * Delete stored files. A name that is not there counts as deleted.
     *
     * @return false if one of them could not be deleted
     */
    fun delete(fileNames: List<String>): Boolean
}
