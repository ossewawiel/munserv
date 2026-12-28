package com.munserv.photos.service

import com.drew.imaging.ImageProcessingException
import com.drew.imaging.jpeg.JpegMetadataReader
import com.drew.metadata.Metadata
import com.drew.metadata.exif.ExifReader
import java.io.ByteArrayInputStream
import java.io.IOException

/**
 * The EXIF of a JPEG upload, with its orientation, time and place, or null when there is none to read.
 *
 * PNG is left out on purpose: the library unpacks every compressed text part of a PNG without a
 * limit, so a small file can use up the memory of the server. The app sends JPEG.
 */
fun exifOf(bytes: ByteArray): Metadata? {
    if (PhotoFormat.of(bytes) != PhotoFormat.JPEG) return null
    return try {
        JpegMetadataReader.readMetadata(ByteArrayInputStream(bytes), listOf(ExifReader()))
    } catch (e: ImageProcessingException) {
        // Broken metadata does not make the picture unreadable
        null
    } catch (e: IOException) {
        null
    }
}
