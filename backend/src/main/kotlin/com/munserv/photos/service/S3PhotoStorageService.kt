package com.munserv.photos.service

import com.munserv.photos.domain.PhotoId
import org.slf4j.LoggerFactory
import org.springframework.web.multipart.MultipartFile
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import java.time.Duration

/** Keeps photos in one private bucket of an S3 store, under their file names. */
class S3PhotoStorageService(
    private val s3: S3Client,
    private val bucket: String,
    turns: PhotoTurns,
    wait: Duration = WAIT_FOR_TURN,
) : PhotoStorageService {
    private val logger = LoggerFactory.getLogger(S3PhotoStorageService::class.java)
    private val rewriter = PhotoRewriter(turns, wait)

    private data class Format(
        val extension: String,
        val contentType: String,
    )

    companion object {
        private val PHOTO = Format("jpg", "image/jpeg")
        private val LOGO = Format("png", "image/png")
        private val THUMBNAIL = PHOTO
        private val WAIT_FOR_TURN: Duration = Duration.ofSeconds(20)
    }

    override fun store(
        file: MultipartFile,
        photoId: PhotoId,
    ): UploadResult = write(file, photoId, PHOTO, rewriter::photo)

    override fun storeLogo(
        file: MultipartFile,
        photoId: PhotoId,
    ): UploadResult = write(file, photoId, LOGO, rewriter::logo)

    /** Puts what [rewrite] makes of the upload, never the upload itself. */
    private fun write(
        file: MultipartFile,
        photoId: PhotoId,
        format: Format,
        rewrite: (ByteArray) -> RewriteResult,
    ): UploadResult =
        when (val rewritten = rewrite(file.bytes)) {
            is RewriteResult.Busy -> {
                logger.warn("No turn came free for photo ${photoId.value}")
                UploadResult.StorageError("Too many photos at the same moment")
            }

            is RewriteResult.Unreadable -> {
                logger.debug("Rejected photo ${photoId.value}: ${rewritten.reason}")
                UploadResult.ValidationError(listOf("File is not a readable image"))
            }

            is RewriteResult.Success -> {
                val fileName = "${photoId.value}.${format.extension}"
                val thumbnailName = "${photoId.value}-thumb.${THUMBNAIL.extension}"
                try {
                    put(fileName, format.contentType, rewritten.image)
                    put(thumbnailName, THUMBNAIL.contentType, rewritten.thumbnail)
                    logger.debug("Stored photo: $fileName")
                    UploadResult.Success(fileName = fileName, thumbnailFileName = thumbnailName)
                } catch (e: SdkException) {
                    logger.error("Failed to store photo $fileName", e)
                    delete(listOf(fileName, thumbnailName))
                    UploadResult.StorageError("Failed to store photo")
                }
            }
        }

    private fun put(
        fileName: String,
        contentType: String,
        bytes: ByteArray,
    ) {
        val request =
            PutObjectRequest
                .builder()
                .bucket(bucket)
                .key(fileName)
                .contentType(contentType)
                .build()
        s3.putObject(request, RequestBody.fromBytes(bytes))
    }

    override fun read(fileName: String): PhotoFileResult =
        try {
            val request =
                GetObjectRequest
                    .builder()
                    .bucket(bucket)
                    .key(fileName)
                    .build()
            PhotoFileResult.Found(s3.getObjectAsBytes(request).asByteArray())
        } catch (e: NoSuchKeyException) {
            logger.debug("No photo file $fileName", e)
            PhotoFileResult.NotFound
        } catch (e: SdkException) {
            logger.warn("Failed to read photo file $fileName: ${e.message}")
            PhotoFileResult.StorageError("Failed to read photo")
        }

    /** Tries every name, also after one has failed. */
    override fun delete(fileNames: List<String>): Boolean = fileNames.map(::deleteOne).all { it }

    private fun deleteOne(fileName: String): Boolean =
        try {
            val request =
                DeleteObjectRequest
                    .builder()
                    .bucket(bucket)
                    .key(fileName)
                    .build()
            s3.deleteObject(request)
            true
        } catch (e: SdkException) {
            logger.warn("Failed to delete photo file $fileName: ${e.message}")
            false
        }
}
