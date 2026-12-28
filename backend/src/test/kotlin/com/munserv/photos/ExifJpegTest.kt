package com.munserv.photos

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.exif.ExifSubIFDDirectory
import com.drew.metadata.exif.GpsDirectory
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ExifJpegTest {
    @Test
    fun `should hold the orientation, time, offset and place it was given`() {
        val bytes =
            jpegWithExif(
                width = 40,
                height = 20,
                orientation = 6,
                takenAt = "2026:12:28 09:15:00",
                offset = "+02:00",
                latitude = -26.138,
                longitude = 27.9845,
            )

        val metadata = ImageMetadataReader.readMetadata(bytes.inputStream())

        val ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory::class.java)
        ifd0.getInt(ExifIFD0Directory.TAG_ORIENTATION) shouldBe 6
        val exif = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory::class.java)
        exif.getString(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL) shouldBe "2026:12:28 09:15:00"
        exif.getString(ExifSubIFDDirectory.TAG_TIME_ZONE_ORIGINAL) shouldBe "+02:00"
        val place = requireNotNull(metadata.getFirstDirectoryOfType(GpsDirectory::class.java).geoLocation)
        place.latitude shouldBe (-26.138 plusOrMinus 0.00001)
        place.longitude shouldBe (27.9845 plusOrMinus 0.00001)
    }
}
