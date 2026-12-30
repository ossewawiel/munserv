package com.munserv.photos.config

import com.munserv.photos.service.PhotoFileResult
import com.munserv.photos.service.PhotoStorageService
import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.io.ByteArrayResource
import org.springframework.core.io.Resource
import org.springframework.web.servlet.resource.ResourceResolver
import org.springframework.web.servlet.resource.ResourceResolverChain
import java.io.IOException

/** Finds the file behind `/uploads/<file name>` in the photo store. */
class PhotoFileResolver(
    private val storage: PhotoStorageService,
) : ResourceResolver {
    private companion object {
        val FILE_NAME = Regex("[A-Za-z0-9-]+\\.(jpg|jpeg|png|webp)")
    }

    override fun resolveResource(
        request: HttpServletRequest?,
        requestPath: String,
        locations: List<Resource>,
        chain: ResourceResolverChain,
    ): Resource? {
        if (!FILE_NAME.matches(requestPath)) return null
        return when (val file = storage.read(requestPath)) {
            is PhotoFileResult.Found -> NamedResource(file.bytes, requestPath)

            PhotoFileResult.NotFound -> null

            // The resolver has no result to give; the global handler answers 500.
            is PhotoFileResult.StorageError -> throw IOException(file.message)
        }
    }

    override fun resolveUrlPath(
        resourcePath: String,
        locations: List<Resource>,
        chain: ResourceResolverChain,
    ): String? = null

    /** Spring sets the content type from the file name. */
    private class NamedResource(
        bytes: ByteArray,
        private val name: String,
    ) : ByteArrayResource(bytes) {
        override fun getFilename(): String = name
    }
}
