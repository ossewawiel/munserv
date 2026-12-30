package com.munserv.photos.domain

import com.fasterxml.jackson.annotation.JsonValue
import com.munserv.shared.types.GeoPoint
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

private const val PLACE_LIMIT_METRES = 250.0
private val TIME_LIMIT_BEFORE_SUBMIT: Duration = Duration.ofHours(24)

// A camera clock that runs fast
private val TIME_LIMIT_AFTER_SUBMIT: Duration = Duration.ofMinutes(10)

enum class PhotoCheckResult(
    @get:JsonValue val wireValue: String,
) {
    MATCHES("matches"),
    DIFFERS("differs"),
    UNKNOWN("unknown"),
}

/**
 * The photo facts compared with the report. A hint and never proof.
 * [minutesBeforeUpload] counts to the moment the member submitted the photo; negative for a photo taken after it.
 */
data class PhotoCheck(
    val place: PhotoCheckResult,
    val time: PhotoCheckResult,
    val distanceMeters: Int?,
    val minutesBeforeUpload: Long?,
)

fun PhotoFacts.checkAgainst(
    issueLocation: GeoPoint,
    submittedAt: Instant,
): PhotoCheck {
    val distance = takenLocation?.distanceTo(issueLocation)
    val age = takenAt?.let { Duration.between(it, submittedAt) }
    return PhotoCheck(
        place = resultOf(distance?.let { it <= PLACE_LIMIT_METRES }),
        time = resultOf(age?.let { it <= TIME_LIMIT_BEFORE_SUBMIT && it.negated() <= TIME_LIMIT_AFTER_SUBMIT }),
        distanceMeters = distance?.roundToInt(),
        minutesBeforeUpload = age?.toMinutes(),
    )
}

private fun resultOf(matches: Boolean?): PhotoCheckResult =
    when (matches) {
        true -> PhotoCheckResult.MATCHES
        false -> PhotoCheckResult.DIFFERS
        null -> PhotoCheckResult.UNKNOWN
    }
