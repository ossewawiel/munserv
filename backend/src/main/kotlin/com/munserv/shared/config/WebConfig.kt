package com.munserv.shared.config

import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

private const val PREFLIGHT_MAX_AGE_SECONDS = 3600L

@Configuration
class WebConfig(
    private val corsProperties: CorsProperties,
) : WebMvcConfigurer {
    override fun addCorsMappings(registry: CorsRegistry) {
        val patterns = corsProperties.patterns()
        if (patterns.isEmpty()) return

        registry
            .addMapping("/api/**")
            .allowedOriginPatterns(*patterns.toTypedArray())
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            .allowedHeaders("*")
            .allowCredentials(true)
            .maxAge(PREFLIGHT_MAX_AGE_SECONDS)
    }
}
