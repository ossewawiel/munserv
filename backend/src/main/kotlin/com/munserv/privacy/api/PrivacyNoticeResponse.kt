package com.munserv.privacy.api

import com.munserv.privacy.domain.PrivacyNotice
import io.swagger.v3.oas.annotations.media.Schema

data class PrivacyNoticeResponse(
    @field:Schema(description = "Version of the notice, the same in every language", example = "placeholder-1")
    val version: String,
    @field:Schema(description = "Language of this text", example = "en", allowableValues = ["en", "af", "zu"])
    val language: String,
    @field:Schema(description = "Title of the notice", example = "Privacy notice (placeholder)")
    val title: String,
    @field:Schema(description = "Sections in reading order")
    val sections: List<NoticeSectionResponse>,
)

data class NoticeSectionResponse(
    @field:Schema(description = "Heading of the section", example = "This is not the final text")
    val heading: String,
    @field:Schema(description = "Plain text; an empty line separates paragraphs", example = "This text is a placeholder.")
    val text: String,
)

fun PrivacyNotice.toResponse() =
    PrivacyNoticeResponse(
        version = version.value,
        language = language.wire,
        title = title,
        sections = sections.map { NoticeSectionResponse(it.heading, it.text) },
    )
