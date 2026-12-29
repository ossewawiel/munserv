package com.munserv.photos.service

import com.drew.metadata.Metadata
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.exif.ExifSubIFDDirectory
import com.drew.metadata.exif.GpsDirectory
import com.munserv.photos.domain.PhotoFacts
import com.munserv.shared.types.GeoPoint
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val DATE_TIME = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)
private val DATE = DateTimeFormatter.ofPattern("uuuu:MM:dd").withResolverStyle(ResolverStyle.STRICT)
private const val TIME_STAMP_PARTS = 3
private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
private const val SECONDS_PER_DAY = 86_400

/** Reads the time and place that the camera wrote. What is missing or unreadable stays null. */
@Service
class PhotoFactsReader(
    @Value("\${munserv.photos.camera-time-zone:Africa/Johannesburg}")
    private val cameraZone: ZoneId,
) {
    fun read(bytes: ByteArray): PhotoFacts =
        try {
            exifOf(bytes)?.let { PhotoFacts(takenAt = timeOf(it), takenLocation = placeOf(it)) } ?: PhotoFacts.NONE
        } catch (e: RuntimeException) {
            // The metadata library also reports corrupt data with unchecked exceptions
            PhotoFacts.NONE
        }

    private fun timeOf(metadata: Metadata): Instant? {
        val exif = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory::class.java)
        val original = localTimeOf(exif?.getString(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL))
        val offset = offsetOf(exif?.getString(ExifSubIFDDirectory.TAG_TIME_ZONE_ORIGINAL))
        if (original != null && offset != null) return original.toInstant(offset)

        return gpsTimeOf(metadata)
            ?: (original ?: fileTimeOf(metadata))?.atZone(cameraZone)?.toInstant()
    }

    private fun fileTimeOf(metadata: Metadata): LocalDateTime? =
        localTimeOf(
            metadata
                .getFirstDirectoryOfType(ExifIFD0Directory::class.java)
                ?.getString(ExifIFD0Directory.TAG_DATETIME),
        )

    /** The GPS date and time, which are always UTC. */
    private fun gpsTimeOf(metadata: Metadata): Instant? {
        val gps = metadata.getFirstDirectoryOfType(GpsDirectory::class.java) ?: return null
        val date = dateOf(gps.getString(GpsDirectory.TAG_DATE_STAMP)) ?: return null
        val parts = gps.getRationalArray(GpsDirectory.TAG_TIME_STAMP)?.takeIf { it.size == TIME_STAMP_PARTS } ?: return null
        val (hours, minutes, seconds) = parts.map { it.toDouble() }
        val secondOfDay = hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE + seconds
        if (!(secondOfDay >= 0 && secondOfDay < SECONDS_PER_DAY)) return null
        return date.atTime(LocalTime.ofSecondOfDay(secondOfDay.toLong())).toInstant(ZoneOffset.UTC)
    }

    private fun localTimeOf(text: String?): LocalDateTime? = parsed(text) { LocalDateTime.parse(it, DATE_TIME) }?.takeIf { it.year > 0 }

    private fun dateOf(text: String?): LocalDate? = parsed(text) { LocalDate.parse(it, DATE) }?.takeIf { it.year > 0 }

    private fun offsetOf(text: String?): ZoneOffset? = parsed(text) { ZoneOffset.of(it) }

    private fun <T> parsed(
        text: String?,
        parse: (String) -> T,
    ): T? =
        text?.let {
            try {
                parse(it.trim())
            } catch (e: DateTimeException) {
                null
            }
        }

    /** Phones write 0, 0 when they have no fix. */
    private fun placeOf(metadata: Metadata): GeoPoint? {
        val location =
            metadata.getFirstDirectoryOfType(GpsDirectory::class.java)?.geoLocation?.takeUnless { it.isZero }
                ?: return null
        // NaN and infinity, from a zero denominator, fail these ranges too
        if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return null
        return GeoPoint(latitude = location.latitude, longitude = location.longitude)
    }
}
