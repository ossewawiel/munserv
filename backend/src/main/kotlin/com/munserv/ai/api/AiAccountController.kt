package com.munserv.ai.api

import com.munserv.admin.domain.AdminRole
import com.munserv.ai.service.AiAccountResult
import com.munserv.ai.service.AiAccountService
import com.munserv.shared.api.conflictError
import com.munserv.shared.api.forbiddenError
import com.munserv.shared.api.validationError
import com.munserv.shared.security.RequireRole
import com.munserv.shared.types.AdminId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/pod/ai")
@Tag(name = "AI account", description = "The pod's own account at the AI provider. Pod chief only.")
@SecurityRequirement(name = "bearerAuth")
@RequireRole(AdminRole.POD_CHIEF)
class AiAccountController(
    private val service: AiAccountService,
) {
    @Operation(
        operationId = "getAiAccount",
        summary = "Read the AI account",
        description = "The state of the AI key, never the key, and the daily AI limit.",
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "The account",
                content = [Content(schema = Schema(implementation = AiAccountResponse::class))],
            ),
            ApiResponse(responseCode = "401", description = "Not authenticated"),
            ApiResponse(responseCode = "403", description = "Not the pod chief"),
        ],
    )
    @GetMapping
    fun getAccount(authentication: Authentication): ResponseEntity<*> = respond(service.account(adminIdOf(authentication)))

    @Operation(operationId = "saveAiKey", summary = "Save or replace the AI key")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Key saved",
                content = [Content(schema = Schema(implementation = AiAccountResponse::class))],
            ),
            ApiResponse(responseCode = "400", description = "Not an AI key"),
            ApiResponse(responseCode = "401", description = "Not authenticated"),
            ApiResponse(responseCode = "403", description = "Not the pod chief"),
            ApiResponse(responseCode = "409", description = "The server has no AI_KEY_SECRET (reason secret_missing)"),
        ],
    )
    @PutMapping("/key")
    fun saveKey(
        @RequestBody request: SaveAiKeyRequest,
        authentication: Authentication,
    ): ResponseEntity<*> = respond(service.saveKey(adminIdOf(authentication), request.key))

    @Operation(operationId = "removeAiKey", summary = "Remove the AI key")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "The pod has no key",
                content = [Content(schema = Schema(implementation = AiAccountResponse::class))],
            ),
            ApiResponse(responseCode = "401", description = "Not authenticated"),
            ApiResponse(responseCode = "403", description = "Not the pod chief"),
        ],
    )
    @DeleteMapping("/key")
    fun removeKey(authentication: Authentication): ResponseEntity<*> = respond(service.removeKey(adminIdOf(authentication)))

    @Operation(
        operationId = "testAiKey",
        summary = "Test the AI key",
        description = "Asks the AI service for one word, within the daily limit. Writes an audit row.",
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "What the test found",
                content = [Content(schema = Schema(implementation = AiKeyTestResponse::class))],
            ),
            ApiResponse(responseCode = "401", description = "Not authenticated"),
            ApiResponse(responseCode = "403", description = "Not the pod chief"),
        ],
    )
    @PostMapping("/key/test")
    fun testKey(authentication: Authentication): ResponseEntity<*> = respond(service.testKey(adminIdOf(authentication)))

    @Operation(operationId = "setDailyAiLimit", summary = "Set the daily AI limit")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Limit saved",
                content = [Content(schema = Schema(implementation = AiAccountResponse::class))],
            ),
            ApiResponse(responseCode = "400", description = "Outside 0.10 to 100.00 US dollars"),
            ApiResponse(responseCode = "401", description = "Not authenticated"),
            ApiResponse(responseCode = "403", description = "Not the pod chief"),
        ],
    )
    @PutMapping("/limit")
    fun setDailyLimit(
        @RequestBody request: SetDailyAiLimitRequest,
        authentication: Authentication,
    ): ResponseEntity<*> = respond(service.setDailyLimit(adminIdOf(authentication), request.dailyLimitUsd))

    // The role check ran first, so the subject is the id of an admin or of a support grant
    private fun adminIdOf(authentication: Authentication) = AdminId(UUID.fromString(authentication.name))

    private fun respond(result: AiAccountResult): ResponseEntity<*> =
        when (result) {
            is AiAccountResult.Success -> {
                ResponseEntity.ok(result.account.toResponse())
            }

            is AiAccountResult.Tested -> {
                ResponseEntity.ok(AiKeyTestResponse(result.result))
            }

            is AiAccountResult.ValidationError -> {
                ResponseEntity.badRequest().body(validationError(result.message, mapOf("field" to result.field)))
            }

            is AiAccountResult.SecretMissing -> {
                ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(conflictError("This server cannot keep an AI key yet", mapOf("reason" to "secret_missing")))
            }

            is AiAccountResult.NotAllowed -> {
                ResponseEntity.status(HttpStatus.FORBIDDEN).body(forbiddenError())
            }
        }
}
