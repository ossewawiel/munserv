package com.munserv.ai.service

import com.munserv.ai.domain.AiPicture
import com.munserv.photos.service.PhotoRewriter
import com.munserv.photos.service.RewriteResult
import org.springframework.stereotype.Service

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

    private companion object {
        const val MAX_EDGE = 1000
    }
}
