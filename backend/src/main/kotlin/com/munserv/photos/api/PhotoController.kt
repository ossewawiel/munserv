package com.munserv.photos.api

import com.fasterxml.jackson.annotation.JsonInclude
import com.munserv.issues.domain.IssueId
import com.munserv.photos.domain.IssuePhoto
import com.munserv.photos.domain.PhotoCheck
import com.munserv.photos.domain.PhotoCheckResult
import com.munserv.photos.domain.PhotoId
import com.munserv.photos.service.IssuePhotoService
import com.munserv.photos.service.PhotoActor
import com.munserv.photos.service.PhotoLinks
import com.munserv.photos.service.PhotoResult
import com.munserv.shared.api.ErrorBody
import com.munserv.shared.api.ErrorCodes
import com.munserv.shared.api.ErrorResponse
import com.munserv.shared.api.forbiddenError
import com.munserv.shared.api.unauthorizedError
import com.munserv.shared.security.isAdmin
import com.munserv.shared.security.toAdminActor
import com.munserv.shared.types.MemberId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import java.time.Instant
import java.util.UUID

/**
 * Response DTO for a photo.
 */
@Schema(description = "Photo metadata")
data class PhotoResponse(
    @field:Schema(description = "Photo UUID", example = "550e8400-e29b-41d4-a716-446655440001")
    val id: String,
    @field:Schema(description = "Full-size photo URL", example = "https://storage.example.com/photos/abc123.jpg")
    val url: String,
    @field:Schema(description = "Thumbnail URL", example = "https://storage.example.com/photos/abc123_thumb.jpg")
    val thumbnailUrl: String,
    @field:Schema(description = "Display order", example = "1")
    val sortOrder: Int,
    @field:Schema(description = "Upload timestamp", example = "2025-01-15T10:30:00Z")
    val createdAt: String,
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "The photo check. Administrators only; left out for members")
    val check: PhotoCheckResponse? = null,
)

/**
 * Response DTO for the time and place part of the photo check. It never holds the place itself.
 */
@Schema(description = "Time and place of a photo compared with the report")
data class PhotoCheckResponse(
    @field:Schema(description = "Place result: matches within 250 m of the issue")
    val place: PhotoCheckResult,
    @field:Schema(description = "Time result: matches from 24 hours before the member submitted the photo to 10 minutes after it")
    val time: PhotoCheckResult,
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "Metres from the issue; left out when the place is unknown", example = "42")
    val distanceMeters: Int?,
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "Minutes between the photo and the moment the member submitted it", example = "2880")
    val minutesBeforeUpload: Long?,
)

/**
 * Convert domain to response. The check is left out unless the caller passes it.
 */
fun IssuePhoto.toResponse(
    links: PhotoLinks,
    check: PhotoCheck? = null,
) = PhotoResponse(
    id = id.value.toString(),
    url = links.linkTo(fileName),
    thumbnailUrl = links.linkTo(thumbnailFileName),
    sortOrder = sortOrder,
    createdAt = createdAt.toString(),
    check = check?.toResponse(),
)

private fun PhotoCheck.toResponse() = PhotoCheckResponse(place, time, distanceMeters, minutesBeforeUpload)

/**
 * REST controller for photo endpoints.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Photos", description = "Photo upload and management for issues")
@SecurityRequirement(name = "bearerAuth")
class PhotoController(
    private val photoService: IssuePhotoService,
    private val links: PhotoLinks,
) {
    /**
     * POST /api/v1/issues/{issueId}/photos - Upload a photo for an issue.
     */
    @Operation(
        operationId = "uploadPhoto",
        summary = "Upload photo for issue",
        description = "Upload a photo to attach to an issue. Supports JPEG, PNG, and WebP formats up to 5MB.",
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "201",
                description = "Photo uploaded successfully",
                content = [Content(schema = Schema(implementation = PhotoResponse::class))],
            ),
            ApiResponse(
                responseCode = "200",
                description = "The issue already has a photo with this photoId; that photo is returned",
                content = [Content(schema = Schema(implementation = PhotoResponse::class))],
            ),
            ApiResponse(
                responseCode = "400",
                description = "Invalid file format or size, a photoId that is not a UUID, or a submittedAt that is not a time",
            ),
            ApiResponse(responseCode = "409", description = "Another issue already has a photo with this id"),
            ApiResponse(responseCode = "401", description = "Unauthorized - invalid or missing token"),
            ApiResponse(
                responseCode = "403",
                description = "Not the reporter, an admin or the verifying ground admin, or outside the caller's sector or ward",
            ),
            ApiResponse(responseCode = "404", description = "Issue not found"),
            ApiResponse(responseCode = "500", description = "Storage error"),
        ],
    )
    @PostMapping(
        "/issues/{issueId}/photos",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE],
    )
    fun uploadPhoto(
        @Parameter(description = "Issue UUID", required = true, example = "550e8400-e29b-41d4-a716-446655440001")
        @PathVariable issueId: String,
        @Parameter(description = "Photo file (JPEG, PNG, or WebP, max 5MB)", required = true)
        @RequestParam("file") file: MultipartFile,
        @Parameter(description = "Id the app gave the photo. Sending the same id again returns the photo that is already stored.")
        @RequestParam("photoId", required = false) photoId: String?,
        @Parameter(
            description = "When the member submitted the photo in the app. Without it, the time of the upload counts.",
            schema = Schema(type = "string", format = "date-time"),
            example = "2026-12-25T08:15:00Z",
        )
        @RequestParam("submittedAt", required = false) submittedAt: String?,
        authentication: Authentication?,
    ): ResponseEntity<*> {
        val actor =
            authentication.toPhotoActor()
                ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(unauthorizedError())
        val issueIdValue = IssueId(UUID.fromString(issueId))

        val photoIdValue =
            photoId?.let {
                runCatching { PhotoId.fromString(it) }.getOrNull()
                    ?: return invalidField("photoId must be a UUID")
            }
        val submittedAtValue =
            submittedAt?.let {
                runCatching { Instant.parse(it) }.getOrNull()
                    ?: return invalidField("submittedAt must be a time such as 2026-12-25T08:15:00Z")
            }

        return when (val result = photoService.uploadPhoto(issueIdValue, file, actor, photoIdValue, submittedAtValue)) {
            is PhotoResult.Success -> {
                ResponseEntity
                    .status(HttpStatus.CREATED)
                    .body(result.photo.toResponse(links))
            }

            is PhotoResult.AlreadyStored -> {
                ResponseEntity.ok(result.photo.toResponse(links))
            }

            is PhotoResult.IdTaken -> {
                ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.CONFLICT, "Another issue already has a photo with this id")))
            }

            is PhotoResult.ValidationError -> {
                ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.VALIDATION_ERROR, result.errors.joinToString(", "))))
            }

            is PhotoResult.StorageError -> {
                ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.INTERNAL_ERROR, result.message)))
            }

            is PhotoResult.NotFound -> {
                ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.NOT_FOUND, "Photo not found")))
            }

            is PhotoResult.IssueNotFound -> {
                ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.NOT_FOUND, "Issue not found")))
            }

            is PhotoResult.Forbidden -> {
                ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body(forbiddenError(result.message))
            }
        }
    }

    /**
     * GET /api/v1/issues/{issueId}/photos - Get all photos for an issue.
     */
    @Operation(
        operationId = "listIssuePhotos",
        summary = "Get photos for issue",
        description = "Retrieve all photos attached to an issue",
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Photos retrieved successfully",
                content = [Content(schema = Schema(implementation = Array<PhotoResponse>::class))],
            ),
            ApiResponse(responseCode = "401", description = "Unauthorized - invalid or missing token"),
        ],
    )
    @GetMapping("/issues/{issueId}/photos")
    fun getPhotosForIssue(
        @Parameter(description = "Issue UUID", required = true, example = "550e8400-e29b-41d4-a716-446655440001")
        @PathVariable issueId: String,
        @Parameter(hidden = true) authentication: Authentication?,
    ): ResponseEntity<List<PhotoResponse>> {
        val issueIdValue = IssueId(UUID.fromString(issueId))
        val photos =
            if (authentication.isAdmin()) {
                photoService.getPhotosWithChecks(issueIdValue).map { (photo, check) -> photo.toResponse(links, check) }
            } else {
                photoService.getPhotosForIssue(issueIdValue).map { it.toResponse(links) }
            }
        return ResponseEntity.ok(photos)
    }

    /**
     * DELETE /api/v1/photos/{photoId} - Delete a photo.
     */
    @Operation(
        operationId = "deletePhoto",
        summary = "Delete photo",
        description = "Delete a photo by its ID",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "204", description = "Photo deleted successfully"),
            ApiResponse(responseCode = "401", description = "Unauthorized - invalid or missing token"),
            ApiResponse(
                responseCode = "403",
                description = "Not the reporter or an admin, or the photo's issue is outside the caller's sector or ward",
            ),
            ApiResponse(responseCode = "404", description = "Photo not found"),
        ],
    )
    @DeleteMapping("/photos/{photoId}")
    fun deletePhoto(
        @Parameter(description = "Photo UUID", required = true, example = "550e8400-e29b-41d4-a716-446655440001")
        @PathVariable photoId: String,
        authentication: Authentication?,
    ): ResponseEntity<*> {
        val actor =
            authentication.toPhotoActor()
                ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(unauthorizedError())
        val photoIdValue = PhotoId(UUID.fromString(photoId))

        return when (val result = photoService.deletePhoto(photoIdValue, actor)) {
            is PhotoResult.Success -> {
                ResponseEntity.noContent().build<Unit>()
            }

            is PhotoResult.NotFound, is PhotoResult.IssueNotFound, is PhotoResult.AlreadyStored, is PhotoResult.IdTaken -> {
                ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.NOT_FOUND, "Photo not found")))
            }

            is PhotoResult.Forbidden -> {
                ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body(forbiddenError(result.message))
            }

            is PhotoResult.ValidationError -> {
                ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.VALIDATION_ERROR, result.errors.joinToString(", "))))
            }

            is PhotoResult.StorageError -> {
                ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ErrorResponse(ErrorBody(ErrorCodes.INTERNAL_ERROR, result.message)))
            }
        }
    }
}

private fun invalidField(message: String): ResponseEntity<ErrorResponse> =
    ResponseEntity
        .status(HttpStatus.BAD_REQUEST)
        .body(ErrorResponse(ErrorBody(ErrorCodes.VALIDATION_ERROR, message)))

/**
 * Map the request's authentication to a photo actor; null when unauthenticated or the subject is not a UUID.
 */
private fun Authentication?.toPhotoActor(): PhotoActor? {
    val auth = this ?: return null
    if (auth.isAdmin()) return auth.toAdminActor()?.let { PhotoActor.Admin(it) }
    val subject = auth.principal as? String ?: return null
    return runCatching { MemberId.fromString(subject) }.getOrNull()?.let { PhotoActor.Member(it) }
}
