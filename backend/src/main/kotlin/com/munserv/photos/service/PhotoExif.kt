package com.munserv.photos.service

import com.drew.imaging.ImageProcessingException
import com.drew.imaging.jpeg.JpegMetadataReader
import com.drew.imaging.tiff.TiffProcessingException
import com.drew.imaging.tiff.TiffReader
import com.drew.lang.RandomAccessReader
import com.drew.metadata.Directory
import com.drew.metadata.Metadata
import com.drew.metadata.exif.ExifDirectoryBase
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.exif.ExifReader
import com.drew.metadata.exif.ExifTiffHandler
import com.drew.metadata.exif.GpsDirectory
import java.io.ByteArrayInputStream
import java.io.IOException

private const val LARGEST_VALUE_BYTES = 64

private val SUB_DIRECTORY_TAGS =
    setOf(ExifIFD0Directory.TAG_EXIF_SUB_IFD_OFFSET, ExifIFD0Directory.TAG_GPS_INFO_OFFSET)

private val WANTED_TAGS =
    setOf(
        ExifDirectoryBase.TAG_ORIENTATION,
        ExifDirectoryBase.TAG_DATETIME,
        ExifDirectoryBase.TAG_DATETIME_ORIGINAL,
        ExifDirectoryBase.TAG_DATETIME_DIGITIZED,
        ExifDirectoryBase.TAG_TIME_ZONE,
        ExifDirectoryBase.TAG_TIME_ZONE_ORIGINAL,
        ExifDirectoryBase.TAG_TIME_ZONE_DIGITIZED,
    )

/**
 * The EXIF of a JPEG upload, with its orientation, time and place, or null when there is none to read.
 *
 * PNG is left out on purpose: the library unpacks every compressed text part of a PNG without a
 * limit, so a small file can use up the memory of the server. The app sends JPEG.
 */
fun exifOf(bytes: ByteArray): Metadata? {
    if (PhotoFormat.of(bytes) != PhotoFormat.JPEG) return null
    return try {
        JpegMetadataReader.readMetadata(ByteArrayInputStream(bytes), listOf(SparingExifReader()))
    } catch (e: ImageProcessingException) {
        // Broken metadata does not make the picture unreadable
        null
    } catch (e: IOException) {
        null
    }
}

/**
 * Reads only the tags the server uses. The library copies the value of every tag, and many tags
 * may point at the same bytes, so a small file can use up the memory of the server.
 */
private class SparingExifReader : ExifReader() {
    override fun extract(
        reader: RandomAccessReader,
        metadata: Metadata,
        readerOffset: Int,
        parentDirectory: Directory?,
    ) {
        val handler = SparingTiffHandler(metadata, parentDirectory, readerOffset)
        // As the library does it: what was read before the broken place is kept
        try {
            TiffReader().processTiff(reader, handler, readerOffset)
        } catch (e: TiffProcessingException) {
            handler.error("Exception processing TIFF data: ${e.message}")
        } catch (e: IOException) {
            handler.error("Exception processing TIFF data: ${e.message}")
        }
    }
}

private class SparingTiffHandler(
    metadata: Metadata,
    parentDirectory: Directory?,
    exifStartOffset: Int,
) : ExifTiffHandler(metadata, parentDirectory, exifStartOffset) {
    override fun tryEnterSubIfd(tagId: Int): Boolean = tagId in SUB_DIRECTORY_TAGS && super.tryEnterSubIfd(tagId)

    /** True says the tag is dealt with, so the library does not read its value. */
    override fun customProcessTag(
        tagOffset: Int,
        processedIfdOffsets: MutableSet<Int>,
        tiffHeaderOffset: Int,
        reader: RandomAccessReader,
        tagId: Int,
        byteCount: Int,
    ): Boolean {
        val wanted = _currentDirectory is GpsDirectory || tagId in WANTED_TAGS
        if (!wanted || byteCount > LARGEST_VALUE_BYTES) return true
        return super.customProcessTag(tagOffset, processedIfdOffsets, tiffHeaderOffset, reader, tagId, byteCount)
    }
}
