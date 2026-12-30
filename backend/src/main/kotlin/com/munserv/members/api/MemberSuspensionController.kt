package com.munserv.members.api

import com.munserv.members.service.MemberSuspensionService
import com.munserv.members.service.SuspensionResult
import com.munserv.shared.api.conflictError
import com.munserv.shared.api.forbiddenError
import com.munserv.shared.api.notFoundError
import com.munserv.shared.api.unauthorizedError
import com.munserv.shared.api.validationError
import com.munserv.shared.security.toAdminActor
import com.munserv.shared.types.MemberId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/**
 * Why a member is suspended. The service checks the length, after the area and the status.
 */
data class SuspendMemberRequest(
    @field:Schema(
        description = "Reason, 1 to 500 characters; it is sent to the member by email",
        example = "Posted insults in three reports",
        minLength = 1,
        maxLength = 500,
        requiredMode = Schema.RequiredMode.REQUIRED,
    )
    val reason: String = "",
)

@RestController
@RequestMapping("/api/v1/admin/members/{id}")
@Tag(name = "Admin")
@SecurityRequirement(name = "bearerAuth")
class MemberSuspensionController(
    private val suspensionService: MemberSuspensionService,
) {
    @Operation(
        operationId = "suspendMember",
        summary = "Suspend a member",
        description = "Suspends an active member of the caller's area and emails them the reason.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "204", description = "Suspended"),
            ApiResponse(responseCode = "400", description = "VALIDATION_ERROR"),
            ApiResponse(responseCode = "401", description = "Not authenticated"),
            ApiResponse(responseCode = "403", description = "FORBIDDEN"),
            ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            ApiResponse(responseCode = "409", description = "CONFLICT: the member is not active"),
            ApiResponse(responseCode = "502", description = "EMAIL_NOT_SENT: nothing has changed"),
        ],
    )
    @PostMapping("/suspend")
    fun suspendMember(
        @PathVariable id: UUID,
        @RequestBody request: SuspendMemberRequest,
        @Parameter(hidden = true) authentication: Authentication?,
    ): ResponseEntity<*> {
        val actor = authentication.toAdminActor() ?: return unauthorizedResponse()

        return toResponse(id, suspensionService.suspend(actor, MemberId(id), request.reason))
    }

    @Operation(
        operationId = "reinstateMember",
        summary = "Reinstate a member",
        description = "Makes a suspended member of the caller's area active again and tells them by email.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "204", description = "Reinstated"),
            ApiResponse(responseCode = "400", description = "VALIDATION_ERROR"),
            ApiResponse(responseCode = "401", description = "Not authenticated"),
            ApiResponse(responseCode = "403", description = "FORBIDDEN"),
            ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            ApiResponse(responseCode = "409", description = "CONFLICT: the member is not suspended"),
            ApiResponse(responseCode = "502", description = "EMAIL_NOT_SENT: nothing has changed"),
        ],
    )
    @PostMapping("/reinstate")
    fun reinstateMember(
        @PathVariable id: UUID,
        @Parameter(hidden = true) authentication: Authentication?,
    ): ResponseEntity<*> {
        val actor = authentication.toAdminActor() ?: return unauthorizedResponse()

        return toResponse(id, suspensionService.reinstate(actor, MemberId(id)))
    }

    private fun toResponse(
        id: UUID,
        result: SuspensionResult,
    ): ResponseEntity<*> =
        when (result) {
            is SuspensionResult.Success -> {
                ResponseEntity.noContent().build<Any>()
            }

            is SuspensionResult.MemberNotFound -> {
                ResponseEntity.status(HttpStatus.NOT_FOUND).body(notFoundError("Member", id.toString()))
            }

            is SuspensionResult.Forbidden -> {
                ResponseEntity.status(HttpStatus.FORBIDDEN).body(forbiddenError(result.message))
            }

            is SuspensionResult.InvalidStatus -> {
                ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(conflictError("Member is ${result.current}, not ${result.expected}"))
            }

            is SuspensionResult.ValidationError -> {
                ResponseEntity.badRequest().body(validationError(result.message))
            }
        }

    private fun unauthorizedResponse(): ResponseEntity<*> = ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(unauthorizedError())
}
