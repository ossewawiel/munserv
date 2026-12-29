package com.munserv.photos.service

import com.munserv.shared.config.PublicAddressProperties
import org.springframework.stereotype.Component

/** Turns the name of a stored file into the link a client loads it from. */
@Component
class PhotoLinks(
    private val address: PublicAddressProperties,
) {
    fun linkTo(fileName: String): String = "${address.base()}$UPLOADS_PATH/$fileName"

    private companion object {
        const val UPLOADS_PATH = "/uploads"
    }
}
