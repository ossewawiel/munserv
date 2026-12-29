package com.munserv.photos.domain

import com.munserv.shared.types.GeoPoint
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Instant

private const val METRES_PER_DEGREE_OF_LATITUDE = 111_195.08

class PhotoCheckTest {
    private val issueLocation = GeoPoint(-26.0, 28.0)
    private val uploadedAt = Instant.parse("2026-03-10T12:00:00Z")

    private fun metresNorth(metres: Double) = GeoPoint(-26.0 + metres / METRES_PER_DEGREE_OF_LATITUDE, 28.0)

    @ParameterizedTest
    @CsvSource("0, MATCHES, 0", "249, MATCHES, 249", "251, DIFFERS, 251", "1000, DIFFERS, 1000")
    fun `should compare the place with a 250 m limit`(
        metres: Double,
        expected: PhotoCheckResult,
        distance: Int,
    ) {
        val check = PhotoFacts(null, metresNorth(metres)).checkAgainst(issueLocation, uploadedAt)

        check.place shouldBe expected
        check.distanceMeters shouldBe distance
    }

    @ParameterizedTest
    @CsvSource(
        "2026-03-09T12:00:00Z, MATCHES, 1440",
        "2026-03-09T11:59:59Z, DIFFERS, 1440",
        "2026-03-10T12:10:00Z, MATCHES, -10",
        "2026-03-10T12:10:01Z, DIFFERS, -10",
    )
    fun `should compare the time with 24 hours before and 10 minutes after the upload`(
        takenAt: String,
        expected: PhotoCheckResult,
        minutes: Long,
    ) {
        val check = PhotoFacts(Instant.parse(takenAt), null).checkAgainst(issueLocation, uploadedAt)

        check.time shouldBe expected
        check.minutesBeforeUpload shouldBe minutes
    }

    @Test
    fun `should answer unknown for each missing fact`() {
        val check = PhotoFacts.NONE.checkAgainst(issueLocation, uploadedAt)

        check shouldBe PhotoCheck(PhotoCheckResult.UNKNOWN, PhotoCheckResult.UNKNOWN, null, null)
    }

    @Test
    fun `should spell the results as wire values`() {
        PhotoCheckResult.entries.map { it.wireValue } shouldBe listOf("matches", "differs", "unknown")
    }
}
