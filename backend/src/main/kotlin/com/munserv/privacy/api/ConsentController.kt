package com.munserv.privacy.api

import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.privacy.service.AcceptResult
import com.munserv.privacy.service.ConsentService
import com.munserv.shared.api.ErrorBody
import com.munserv.shared.api.ErrorCodes
import com.munserv.shared.api.ErrorResponse
import com.munserv.shared.api.forbiddenError
import com.munserv.shared.api.validationError
import com.munserv.shared.types.MemberId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

private const val MEMBER_AUTHORITY = "ROLE_MEMBER"

/** A member gives their own consent; no route here takes a member id. */
@RestController
@RequestMapping("/api/v1/members/me/consents")
@Tag(name = "Privacy", description = "The privacy notice of this pod")
@SecurityRequirement(name = "bearerAuth")
class ConsentController(
    private val consentService: ConsentService,
) {
    @Operation(
        operationId = "acceptPrivacyNotice",
        summary = "Accept the current privacy notice",
        description = "Stores the consent of the signed-in member; accepting the same version again stores nothing",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "204", description = "The member has accepted this version", content = [Content()]),
            ApiResponse(
                responseCode = "400",
                description = "A missing field or an unknown language",
                content = [Content(schema = Schema(implementation = ErrorResponse::class))],
            ),
            ApiResponse(
                responseCode = "401",
                description = "Not authenticated",
                content = [Content(schema = Schema(implementation = ErrorResponse::class))],
            ),
            ApiResponse(
                responseCode = "403",
                description = "Only a member can accept",
                content = [Content(schema = Schema(implementation = ErrorResponse::class))],
            ),
            ApiResponse(
                responseCode = "409",
                description = "NOTICE_OUTDATED: the version is not the current one",
                content = [Content(schema = Schema(implementation = ErrorResponse::class))],
            ),
        ],
    )
    @PostMapping
    fun acceptPrivacyNotice(
        @Valid @RequestBody request: AcceptNoticeRequest,
        authentication: Authentication,
    ): ResponseEntity<*> {
        if (authentication.authorities.none { it.authority == MEMBER_AUTHORITY }) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(forbiddenError("Only a member can accept the privacy notice"))
        }
        val language =
            NoticeLanguage.fromWire(request.language)
                ?: return ResponseEntity.badRequest().body(validationError("Unknown language"))
        // A version that cannot be read is not the current one either.
        val result =
            NoticeVersion.parse(request.noticeVersion)?.let {
                consentService.accept(MemberId(UUID.fromString(authentication.name)), it, language)
            } ?: AcceptResult.Outdated

        return when (result) {
            AcceptResult.Accepted -> {
                ResponseEntity.noContent().build<Unit>()
            }

            AcceptResult.Outdated -> {
                ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(
                        ErrorResponse(
                            ErrorBody(ErrorCodes.NOTICE_OUTDATED, "The privacy notice has changed. Please read it again."),
                        ),
                    )
            }
        }
    }
}
