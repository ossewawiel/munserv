package com.munserv.ai.api

import com.munserv.ai.suggestion.ReportSuggester
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Schema(description = "Which AI helpers the app can use now")
data class OfferedAiHelpersResponse(
    @field:Schema(description = "Whether a photo can get a suggestion", example = "true")
    val reportSuggestion: Boolean,
)

@RestController
@RequestMapping("/api/v1/ai-helpers")
@Tag(name = "AI helpers", description = "What the AI helpers offer")
@SecurityRequirement(name = "bearerAuth")
class AiHelpersController(
    private val suggester: ReportSuggester,
) {
    @Operation(operationId = "getAiHelpers", summary = "Which AI helpers are on")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "Success"),
            ApiResponse(responseCode = "401", description = "Unauthorized - invalid or missing token"),
        ],
    )
    @GetMapping
    fun getAiHelpers(): OfferedAiHelpersResponse = OfferedAiHelpersResponse(reportSuggestion = suggester.isOn())
}
