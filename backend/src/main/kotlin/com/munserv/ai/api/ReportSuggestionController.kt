package com.munserv.ai.api

import com.munserv.ai.suggestion.ReportSuggester
import com.munserv.ai.suggestion.ReportSuggestion
import com.munserv.ai.suggestion.SuggestionResult
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.shared.api.ErrorBody
import com.munserv.shared.api.ErrorCodes
import com.munserv.shared.api.ErrorResponse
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
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@Schema(description = "What a photo seems to show. The member confirms, changes or ignores it")
data class ReportSuggestionResponse(
    @field:Schema(description = "Issue type", example = "pothole")
    val type: String,
    @field:Schema(description = "One or two sentences, at most 200 characters", example = "A deep pothole in the left lane.")
    val description: String,
) {
    // Spring logs a response body at DEBUG, and the text is to leave no trace
    override fun toString(): String = "ReportSuggestionResponse"
}

private fun ReportSuggestion.toResponse() = ReportSuggestionResponse(type.toApiString(), description)

@RestController
@RequestMapping("/api/v1/issues")
@Tag(name = "Issues", description = "Issue management endpoints for reporting and tracking municipal issues")
@SecurityRequirement(name = "bearerAuth")
class ReportSuggestionController(
    private val suggester: ReportSuggester,
) {
    @Operation(
        operationId = "suggestReport",
        summary = "Suggest an issue type and a description from a photo",
        description = "For members, before the report exists. Nothing of the photo or the answer is kept.",
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "A suggestion",
                content = [Content(schema = Schema(implementation = ReportSuggestionResponse::class))],
            ),
            ApiResponse(responseCode = "204", description = "No suggestion", content = [Content()]),
            ApiResponse(responseCode = "400", description = "No image, or another language"),
            ApiResponse(responseCode = "401", description = "Unauthorized - invalid or missing token"),
            ApiResponse(responseCode = "403", description = "Not a member"),
        ],
    )
    @PostMapping("/suggestion", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun suggestReport(
        @Parameter(description = "Photo (JPEG, PNG or WebP, max 5MB)", required = true)
        @RequestParam("file", required = false) file: MultipartFile?,
        @Parameter(description = "Language of the description", required = true, schema = Schema(allowableValues = ["en", "af", "zu"]))
        @RequestParam("language", required = false) language: String?,
        @Parameter(hidden = true)
        @AuthenticationPrincipal memberId: String,
    ): ResponseEntity<*> {
        val spoken = language?.let { NoticeLanguage.fromWire(it) } ?: return invalid("language must be en, af or zu")
        val photo = file ?: return invalid(NO_IMAGE)
        return when (val result = suggester.suggest(MemberId.fromString(memberId), photo.bytes, spoken)) {
            is SuggestionResult.Suggested -> ResponseEntity.ok(result.suggestion.toResponse())
            is SuggestionResult.Nothing -> ResponseEntity.noContent().build<Unit>()
            is SuggestionResult.NotAPicture -> invalid(NO_IMAGE)
        }
    }

    private fun invalid(message: String) =
        ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(ErrorBody(ErrorCodes.VALIDATION_ERROR, message)))

    private companion object {
        const val NO_IMAGE = "file must be a JPEG, PNG or WebP image"
    }
}
