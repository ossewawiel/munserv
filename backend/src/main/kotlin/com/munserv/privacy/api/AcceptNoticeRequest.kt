package com.munserv.privacy.api

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank

@Schema(description = "The privacy notice that the member read and accepts")
data class AcceptNoticeRequest(
    @field:NotBlank(message = "The notice version is required")
    @field:Schema(description = "Version of the notice that the member read", example = "placeholder-1")
    val noticeVersion: String,
    @field:NotBlank(message = "The language is required")
    @field:Schema(
        description = "Language of the text that the member read",
        example = "en",
        allowableValues = ["en", "af", "zu"],
    )
    val language: String,
)
