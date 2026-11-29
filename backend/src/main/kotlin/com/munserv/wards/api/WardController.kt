package com.munserv.wards.api

import com.munserv.admin.domain.AdminRole
import com.munserv.pod.api.ErrorResponse
import com.munserv.pod.api.PodIdResolver
import com.munserv.shared.security.RequireRole
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.PodId
import com.munserv.wards.service.WardService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/**
 * REST controller for the pod's wards. Requires pod_admin or higher.
 */
@RestController
@RequestMapping("/api/v1/pod/wards")
@Tag(name = "Wards", description = "The pod's wards. Requires pod_admin role or higher.")
@SecurityRequirement(name = "bearerAuth")
@RequireRole(AdminRole.POD_ADMIN)
class WardController(
    private val wardService: WardService,
    private val podIdResolver: PodIdResolver,
) {
    @Operation(
        operationId = "listPodWards",
        summary = "List the pod's wards",
        description =
            "Returns the current pod's wards as {id, name}, ordered by name. items is empty for a pod " +
                "without wards. Sectors come from listSectors.",
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Wards retrieved successfully",
                content = [Content(schema = Schema(implementation = PodWardListResponse::class))],
            ),
            ApiResponse(responseCode = "401", description = "Not authenticated, or the caller has no pod"),
            ApiResponse(responseCode = "403", description = "Insufficient permissions"),
        ],
    )
    @GetMapping
    fun listPodWards(): ResponseEntity<*> {
        val podId =
            getCurrentPodId()
                ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                    ErrorResponse("unauthorized", "Could not determine pod for current user"),
                )
        return ResponseEntity.ok(wardService.listForPod(podId).toListResponse())
    }

    private fun getCurrentPodId(): PodId? {
        val adminId = getCurrentAdminId() ?: return null
        return podIdResolver.resolvePodId(adminId)
    }

    private fun getCurrentAdminId(): AdminId? {
        val authentication =
            SecurityContextHolder.getContext().authentication
                ?: return null
        val subject =
            authentication.principal as? String
                ?: return null
        return try {
            AdminId(UUID.fromString(subject))
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
