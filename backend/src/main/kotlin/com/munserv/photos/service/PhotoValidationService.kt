package com.munserv.photos.service

import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile

/**
 * Result type for photo validation.
 */
sealed interface ValidationResult {
    data object Valid : ValidationResult

    data class Invalid(
        val errors: List<String>,
    ) : ValidationResult
}

/**
 * Service for validating photo uploads.
 * Checks the size and the first bytes. The name and content type the client sends are not read.
 */
@Service
class PhotoValidationService(
    private val maxFileSizeBytes: Long = DEFAULT_MAX_FILE_SIZE,
) {
    companion object {
        const val DEFAULT_MAX_FILE_SIZE = 5L * 1024 * 1024 // 5MB
    }

    /**
     * Validate a multipart file for upload.
     *
     * @param file The file to validate
     * @return ValidationResult.Valid if valid, ValidationResult.Invalid with errors otherwise
     */
    fun validate(file: MultipartFile): ValidationResult {
        val errors = mutableListOf<String>()

        // Check empty file
        if (file.isEmpty || file.size == 0L) {
            errors.add("File is empty")
        } else if (formatOf(file) == null) {
            errors.add("File is not a JPEG, PNG or WebP photo")
        }

        // Check file size
        if (file.size > maxFileSizeBytes) {
            val maxSizeMb = maxFileSizeBytes / (1024 * 1024)
            val fileSizeMb = file.size / (1024.0 * 1024.0)
            errors.add(
                "File size exceeds maximum allowed (${String.format("%.2f", fileSizeMb)}MB > ${maxSizeMb}MB)",
            )
        }

        return if (errors.isEmpty()) {
            ValidationResult.Valid
        } else {
            ValidationResult.Invalid(errors)
        }
    }

    private fun formatOf(file: MultipartFile): PhotoFormat? =
        file.inputStream.use { PhotoFormat.of(it.readNBytes(PhotoFormat.SIGNATURE_LENGTH)) }
}
