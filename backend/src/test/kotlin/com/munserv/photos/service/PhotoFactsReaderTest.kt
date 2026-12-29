package com.munserv.photos.service

import com.munserv.photos.domain.PhotoFacts
import com.munserv.photos.jpegWithExif
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId

class PhotoFactsReaderTest {
    private val reader = PhotoFactsReader(ZoneId.of("Africa/Johannesburg"))

    private fun jpeg(
        takenAt: String? = null,
        offset: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
    ) = jpegWithExif(80, 40, takenAt = takenAt, offset = offset, latitude = latitude, longitude = longitude)

    @Test
    fun `should read the time with its offset`() {
        val facts = reader.read(jpeg(takenAt = "2026:03:10 14:30:00", offset = "+05:00"))

        facts.takenAt shouldBe Instant.parse("2026-03-10T09:30:00Z")
    }

    @Test
    fun `should read a time without an offset as South African time`() {
        val facts = reader.read(jpeg(takenAt = "2026:03:10 14:30:00"))

        facts.takenAt shouldBe Instant.parse("2026-03-10T12:30:00Z")
    }

    @Test
    fun `should read a place in the southern and eastern half`() {
        val place = requireNotNull(reader.read(jpeg(latitude = -26.135, longitude = 27.98)).takenLocation)

        place.latitude shouldBe (-26.135 plusOrMinus 0.00001)
        place.longitude shouldBe (27.98 plusOrMinus 0.00001)
    }

    @Test
    fun `should give no facts when there is no EXIF data`() {
        reader.read(jpeg()) shouldBe PhotoFacts.NONE
    }

    @Test
    fun `should give no place for zero zero`() {
        reader.read(jpeg(latitude = 0.0, longitude = 0.0)).takenLocation shouldBe null
    }

    @Test
    fun `should give no time for an unset camera clock`() {
        reader.read(jpeg(takenAt = "0000:00:00 00:00:00")).takenAt shouldBe null
    }

    @Test
    fun `should give no facts for bytes that are not an image`() {
        reader.read("not an image".toByteArray()) shouldBe PhotoFacts.NONE
    }
}
