package com.munserv.privacy.api

import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.service.PrivacyNoticeService
import com.munserv.shared.api.ErrorResponse
import com.munserv.shared.api.validationError
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/privacy-notice")
@Tag(name = "Privacy", description = "The privacy notice of this pod")
class PrivacyNoticeController(
    private val service: PrivacyNoticeService,
) {
    @GetMapping
    @SecurityRequirements
    @Operation(
        operationId = "getPrivacyNotice",
        summary = "Read the privacy notice",
        description = "Public. The text of the notice in one language; English when no language is given.",
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "The notice",
                content = [Content(schema = Schema(implementation = PrivacyNoticeResponse::class))],
            ),
            ApiResponse(
                responseCode = "400",
                description = "A language the notice does not come in",
                content = [Content(schema = Schema(implementation = ErrorResponse::class))],
            ),
        ],
    )
    fun getPrivacyNotice(
        @Parameter(description = "en, af or zu; en when left out", schema = Schema(allowableValues = ["en", "af", "zu"]))
        @RequestParam(required = false) language: String?,
    ): ResponseEntity<*> {
        val wanted =
            NoticeLanguage.fromWire(language ?: NoticeLanguage.EN.wire)
                ?: return ResponseEntity.badRequest().body(validationError("language must be en, af or zu"))
        return ResponseEntity.ok(service.current(wanted).toResponse())
    }
}
