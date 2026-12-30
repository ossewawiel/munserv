package com.munserv.ai.service

import com.munserv.ai.domain.AiPicture
import com.munserv.photos.service.PhotoRewriter
import com.munserv.photos.service.RewriteResult
import org.springframework.stereotype.Service
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

/** Makes the small copy of a photo that may leave the pod: a JPEG from the pixels alone. */
@Service
class AiPictureMaker {
    private val rewriter = PhotoRewriter(maxEdge = MAX_EDGE)

    /** Null when [bytes] are no image that can be read. */
    fun make(bytes: ByteArray): AiPicture? =
        when (val result = rewriter.photo(bytes)) {
            is RewriteResult.Success -> AiPicture(result.image)
            is RewriteResult.Unreadable -> null
        }

    /** Width times height, from the header alone. Null when [bytes] are no image that can be read. */
    fun pixelsOf(bytes: ByteArray): Long? =
        runCatching {
            ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { input ->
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
    }
}
