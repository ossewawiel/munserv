package com.munserv.shared.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI

/**
 * The address under which the outside world reaches this pod.
 *
 * Set through `PUBLIC_BASE_URL`. Every photo link starts with it.
 */
@ConfigurationProperties(prefix = "munserv.public-address")
data class PublicAddressProperties(
    val baseUrl: String,
) {
    init {
        val uri = runCatching { URI(baseUrl) }.getOrNull()
        require(uri?.scheme?.lowercase() in SCHEMES && !uri?.host.isNullOrEmpty()) {
            "PUBLIC_BASE_URL must be an http or https address"
        }
    }

    fun base(): String = baseUrl.trimEnd('/')

    private companion object {
        val SCHEMES = setOf("http", "https")
    }
}
