package com.munserv.ai.service

import com.munserv.ai.domain.AiPicture
import com.munserv.photos.service.PhotoRewriter
import com.munserv.photos.service.PhotoTurns
import com.munserv.photos.service.RewriteResult
import com.munserv.photos.service.photoInputOf
import com.munserv.photos.service.webpFrameFits
import org.springframework.stereotype.Service
import java.time.Duration
import javax.imageio.ImageIO

sealed interface PictureResult {
    data class Made(
        val picture: AiPicture,
    ) : PictureResult

    data object NotAPicture : PictureResult

    /** No turn came free in time. */
    data object Busy : PictureResult
}

/** Makes the small copy of a photo that may leave the pod: a JPEG from the pixels alone. */
@Service
class AiPictureMaker(
    turns: PhotoTurns,
) {
    private val rewriter = PhotoRewriter(turns, WAIT_FOR_TURN, MAX_EDGE)

    fun make(bytes: ByteArray): PictureResult =
        when (val result = rewriter.photo(bytes)) {
            is RewriteResult.Success -> PictureResult.Made(AiPicture(result.image))
            is RewriteResult.Unreadable -> PictureResult.NotAPicture
            is RewriteResult.Busy -> PictureResult.Busy
        }

    /** Width times height, from the header alone. Null when [bytes] are no image that can be read. */
    fun pixelsOf(bytes: ByteArray): Long? =
        runCatching {
            if (!webpFrameFits(bytes)) return null
            photoInputOf(bytes).use { input ->
                ImageIO.getImageReaders(input).asSequence().firstOrNull()?.let { reader ->
                    try {
                        reader.input = input
                        reader.getWidth(0).toLong() * reader.getHeight(0)
                    } finally {
                        reader.dispose()
                    }
                }
            }
        }.getOrNull()

    private companion object {
        const val MAX_EDGE = 1000
        val WAIT_FOR_TURN: Duration = Duration.ofSeconds(2)
    }
}
