package com.munserv.shared.types

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val MEAN_EARTH_RADIUS_METRES = 6_371_008.8

/**
 * Represents a geographic point with latitude and longitude.
 * Uses WGS84 coordinate system (EPSG:4326).
 *
 * @property latitude The latitude in degrees (-90 to 90)
 * @property longitude The longitude in degrees (-180 to 180)
 */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
) {
    init {
        require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90" }
        require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180" }
    }

    /** Metres along the great circle to [other] (haversine). */
    fun distanceTo(other: GeoPoint): Double {
        val latitudeHalf = Math.toRadians(other.latitude - latitude) / 2
        val longitudeHalf = Math.toRadians(other.longitude - longitude) / 2
        val haversine =
            sin(latitudeHalf).pow(2) +
                cos(Math.toRadians(latitude)) * cos(Math.toRadians(other.latitude)) * sin(longitudeHalf).pow(2)
        return 2 * MEAN_EARTH_RADIUS_METRES * asin(sqrt(haversine))
    }

    companion object {
        /**
         * Creates a GeoPoint from a coordinate pair.
         * Note: Many geographic systems use (longitude, latitude) order (e.g., GeoJSON).
         */
        fun fromLonLat(
            longitude: Double,
            latitude: Double,
        ): GeoPoint = GeoPoint(latitude = latitude, longitude = longitude)
    }
}
