package com.munserv.pod.domain

import com.munserv.shared.types.PodId
import java.time.Instant
import java.time.ZoneId

/**
 * Domain entity representing a Pod (deployment instance).
 * A pod is an independent deployment with its own database and infrastructure.
 */
data class Pod(
    val id: PodId,
    val name: String,
    val displayName: String,
    val logoUrl: String?,
    val config: Map<String, Any>,
    val setupCompletedAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /**
     * Whether setup has been completed.
     */
    val isSetupComplete: Boolean get() = setupCompletedAt != null

    /** Where the pod's days begin and end; the default when the config names no known zone. */
    val timeZone: ZoneId
        get() {
            val name = config[TIME_ZONE_KEY] as? String
            return if (name in ZoneId.getAvailableZoneIds()) ZoneId.of(name) else DEFAULT_TIME_ZONE
        }

    /**
     * Update the pod name and auto-generate display name.
     */
    fun withName(
        newName: String,
        now: Instant,
    ): Pod =
        copy(
            name = newName,
            displayName = displayNameFor(newName),
            updatedAt = now,
        )

    /**
     * Update the logo URL.
     */
    fun withLogoUrl(
        newLogoUrl: String?,
        now: Instant,
    ): Pod =
        copy(
            logoUrl = newLogoUrl,
            updatedAt = now,
        )

    /**
     * Mark setup as completed.
     */
    fun markSetupComplete(now: Instant): Pod =
        copy(
            setupCompletedAt = now,
            updatedAt = now,
        )

    companion object {
        private const val TIME_ZONE_KEY = "timezone"
        val DEFAULT_TIME_ZONE: ZoneId = ZoneId.of("Africa/Johannesburg")

        /**
         * Generate display name from pod name.
         */
        fun displayNameFor(name: String): String = "Munserv Pod $name"
    }
}
