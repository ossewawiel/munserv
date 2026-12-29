package com.munserv.photos.service

import com.munserv.photos.domain.PhotoId
import org.slf4j.LoggerFactory
import org.springframework.web.multipart.MultipartFile
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Local filesystem implementation of PhotoStorageService.
 * Stores photos in a local directory for development.
 */
class LocalPhotoStorageService(
    private val uploadDir: String,
    private val baseUrl: String,
    private val rewriter: PhotoRewriter = PhotoRewriter(),
) : PhotoStorageService {
    private val logger = LoggerFactory.getLogger(LocalPhotoStorageService::class.java)

    companion object {
        private const val UPLOADS_PATH = "/uploads"
        private const val PHOTO_EXTENSION = "jpg"
        private const val LOGO_EXTENSION = "png"
    }

    init {
        // Ensure upload directory exists
        val path = Paths.get(uploadDir)
        if (!Files.exists(path)) {
            Files.createDirectories(path)
            logger.info("Created upload directory: $uploadDir")
        }
    }

    override fun store(
        file: MultipartFile,
        photoId: PhotoId,
    ): UploadResult = write(file, photoId, PHOTO_EXTENSION, rewriter::photo)

    override fun storeLogo(
        file: MultipartFile,
        photoId: PhotoId,
    ): UploadResult = write(file, photoId, LOGO_EXTENSION, rewriter::logo)

    /** Writes what [rewrite] makes of the upload, never the upload itself. */
    private fun write(
        file: MultipartFile,
        photoId: PhotoId,
        extension: String,
        rewrite: (ByteArray) -> RewriteResult,
    ): UploadResult {
        val filename = "${photoId.value}.$extension"
        val thumbnailName = "${photoId.value}-thumb.jpg"
        val targetPath = Paths.get(uploadDir, filename)
        val thumbnailPath = Paths.get(uploadDir, thumbnailName)
        return try {
            when (val rewritten = rewrite(file.bytes)) {
                is RewriteResult.Unreadable -> {
                    logger.debug("Rejected photo ${photoId.value}: ${rewritten.reason}")
                    UploadResult.ValidationError(listOf("File is not a readable image"))
                }

                is RewriteResult.Success -> {
                    Files.write(targetPath, rewritten.image)
                    Files.write(thumbnailPath, rewritten.thumbnail)
                    logger.debug("Stored photo: $filename at $targetPath")
                    UploadResult.Success(url = generateUrl(filename), thumbnailUrl = generateUrl(thumbnailName))
                }
            }
        } catch (e: Exception) {
            logger.error("Failed to store photo: ${e.message}", e)
            discard(targetPath, thumbnailPath)
            UploadResult.StorageError("Failed to store photo: ${e.message}")
        }
    }

    private fun discard(vararg paths: Path) {
        paths.forEach { path ->
            try {
                Files.deleteIfExists(path)
            } catch (e: IOException) {
                logger.warn("Failed to remove partial upload ${path.fileName}: ${e.message}")
            }
        }
    }

    override fun delete(photoId: PhotoId): Boolean {
        return try {
            // Find the file matching this photoId
            val uploadPath = Paths.get(uploadDir)
            val matchingFiles =
                Files
                    .walk(uploadPath, 1)
                    .filter { Files.isRegularFile(it) }
                    .filter { it.fileName.toString().startsWith(photoId.value.toString()) }
                    .toList()

            if (matchingFiles.isEmpty()) {
                return false
            }

            matchingFiles.forEach { file ->
                Files.deleteIfExists(file)
                logger.debug("Deleted photo: ${file.fileName}")
            }

            true
        } catch (e: Exception) {
            logger.error("Failed to delete photo ${photoId.value}: ${e.message}", e)
            false
        }
    }

    override fun generateUrl(filename: String): String = "$baseUrl$UPLOADS_PATH/$filename"

    /**
     * Get the full path to the uploads directory.
     */
    fun getUploadPath(): Path = Paths.get(uploadDir)
}
