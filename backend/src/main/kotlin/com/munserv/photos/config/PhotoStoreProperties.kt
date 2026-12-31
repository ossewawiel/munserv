package com.munserv.photos.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI

/**
 * The S3 bucket that holds the photos, set through the `S3_*` variables.
 *
 * Not a data class: its `toString` would print the keys.
 */
@ConfigurationProperties(prefix = "munserv.photo-store")
class PhotoStoreProperties(
    val endpoint: URI,
    val region: String,
    val bucket: String,
    val accessKey: String,
    val secretKey: String,
    val pathStyle: Boolean,
)
