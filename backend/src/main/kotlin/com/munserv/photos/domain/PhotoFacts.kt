package com.munserv.photos.domain

import com.munserv.shared.types.GeoPoint
import java.time.Instant

/** When and where the camera says a photo was taken. Either can be missing. */
data class PhotoFacts(
    val takenAt: Instant?,
    val takenLocation: GeoPoint?,
) {
    companion object {
        val NONE = PhotoFacts(takenAt = null, takenLocation = null)
    }
}
