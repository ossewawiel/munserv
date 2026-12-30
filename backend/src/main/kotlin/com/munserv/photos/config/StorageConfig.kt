package com.munserv.photos.config

import com.munserv.photos.service.PhotoStorageService
import com.munserv.photos.service.PhotoTurns
import com.munserv.photos.service.PhotoValidationService
import com.munserv.photos.service.S3PhotoStorageService
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.http.CacheControl
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import java.time.Duration

/**
 * Configuration for photo storage: the S3 bucket, and the `/uploads` links that serve it.
 */
@Configuration
// Named here because web slice tests take in this class without the application's property scan.
@EnableConfigurationProperties(PhotoStoreProperties::class)
@Import(PhotoTurns::class)
class StorageConfig(
    private val storage: ObjectProvider<PhotoStorageService>,
) : WebMvcConfigurer {
    companion object {
        // An upload makes at most four calls, clean-up included, and may take 20 seconds.
        private val CALL_TIMEOUT: Duration = Duration.ofSeconds(5)

        // A name is used once, so the bytes behind a link never change.
        private val CACHE_AGE: Duration = Duration.ofDays(365)

        /** Opens no connection, so the app starts while the store is down. */
        fun s3Client(properties: PhotoStoreProperties): S3Client =
            S3Client
                .builder()
                .endpointOverride(properties.endpoint)
                .region(Region.of(properties.region))
                .credentialsProvider(
                    StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(properties.accessKey, properties.secretKey),
                    ),
                ).forcePathStyle(properties.pathStyle)
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .overrideConfiguration { it.apiCallTimeout(CALL_TIMEOUT) }
                // Some S3 hosts refuse the checksums that the SDK sends by default.
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build()
    }

    @Bean
    fun photoStoreClient(properties: PhotoStoreProperties): S3Client = s3Client(properties)

    @Bean
    fun photoStorageService(
        photoStoreClient: S3Client,
        properties: PhotoStoreProperties,
        turns: PhotoTurns,
    ): PhotoStorageService = S3PhotoStorageService(photoStoreClient, properties.bucket, turns)

    /**
     * Create the photo validation service bean.
     */
    @Bean
    fun photoValidationService(): PhotoValidationService = PhotoValidationService()

    /**
     * Make a browser that opens an uploaded file save it, not show it.
     * Pictures in a page still show. Spring Security adds `nosniff`.
     */
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(AttachmentInterceptor()).addPathPatterns("/uploads/**")
    }

    private class AttachmentInterceptor : HandlerInterceptor {
        override fun preHandle(
            request: HttpServletRequest,
            response: HttpServletResponse,
            handler: Any,
        ): Boolean {
            val filename = request.requestURI.substringAfterLast('/')
            response.setHeader(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition
                    .attachment()
                    .filename(filename)
                    .build()
                    .toString(),
            )
            return true
        }
    }

    /** Serves the files of the photo store to anyone with the link. */
    override fun addResourceHandlers(registry: ResourceHandlerRegistry) {
        registry
            .addResourceHandler("/uploads/**")
            .setUseLastModified(false)
            .setCacheControl(CacheControl.maxAge(CACHE_AGE).cachePrivate().immutable())
            .resourceChain(false)
            .addResolver(PhotoFileResolver(storage.getObject()))
    }
}
