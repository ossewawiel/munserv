package com.munserv.shared.config

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Browser origins allowed to call the API routes under `/api` (Spring origin patterns).
 *
 * Set through `CORS_ALLOWED_ORIGIN_PATTERNS` (comma-separated). The default is empty:
 * no cross-origin browser calls are allowed.
 */
@ConfigurationProperties(prefix = "munserv.cors")
data class CorsProperties(
    val allowedOriginPatterns: List<String> = emptyList(),
) {
    fun patterns(): List<String> = allowedOriginPatterns.map { it.trim() }.filter { it.isNotEmpty() }
}
