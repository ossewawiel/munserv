package com.munserv.shared.ratelimit

import com.munserv.auth.domain.PhoneNumber
import com.munserv.shared.api.ErrorBody
import com.munserv.shared.api.ErrorCodes
import com.munserv.shared.api.ErrorResponse
import com.munserv.shared.api.validationError
import jakarta.servlet.FilterChain
import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.server.PathContainer
import org.springframework.http.server.RequestPath
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.Clock

private const val AUTH_PATH = "/api/v1/auth/"
private const val MAX_BODY_BYTES = 8 * 1024

/**
 * Stops guessing on the auth routes: a limit per address, and a limit on failed tries per account.
 *
 * Not a bean, so that it runs only where [com.munserv.shared.config.SecurityConfig] puts it.
 */
class AuthRateLimitFilter(
    private val properties: AuthLimitProperties,
    private val objectMapper: ObjectMapper,
    clock: Clock,
) : OncePerRequestFilter() {
    private val addresses = WindowCounter(properties.addressWindow, clock)
    private val accounts = WindowCounter(properties.accountWindow, clock)

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.method == HttpMethod.OPTIONS.name() || !decodedPath(request).startsWith(AUTH_PATH)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val path = decodedPath(request)
        val addressKey = "$path|${request.remoteAddr}"
        if (addresses.take(addressKey) > properties.requestsPerAddress) {
            writeTooManyRequests(response, addresses.secondsLeft(addressKey))
            return
        }

        val body = request.inputStream.readNBytes(MAX_BODY_BYTES + 1)
        if (body.size > MAX_BODY_BYTES) {
            write(response, HttpStatus.BAD_REQUEST, validationError("The request body is too large"))
            return
        }

        // A body the filter cannot read as the controller does would have no account limit.
        val json = runCatching { objectMapper.readTree(body) }.getOrNull()
        if (json == null || !isUtf8(request.contentType)) {
            write(response, HttpStatus.BAD_REQUEST, validationError("The request body must be JSON in UTF-8"))
            return
        }

        // Taken before the chain, so that parallel tries cannot pass together.
        val keys = accountValues(json).map { "$path|${sha256(it)}" }
        val overLimit = keys.filter { accounts.take(it) > properties.failuresPerAccount }
        if (overLimit.isNotEmpty()) {
            (keys - overLimit.toSet()).forEach(accounts::giveBack)
            writeTooManyRequests(response, overLimit.maxOf(accounts::secondsLeft))
            return
        }

        runCatching { filterChain.doFilter(RepeatableBodyRequest(request, body), response) }
            .onFailure { keys.forEach(accounts::giveBack) }
            .getOrThrow()
        settle(keys, response.status)
    }

    /** A success clears the count, a `401` keeps it, and any other answer was no guess. */
    private fun settle(
        keys: List<String>,
        status: Int,
    ) {
        when {
            HttpStatus.Series.resolve(status) == HttpStatus.Series.SUCCESSFUL -> keys.forEach(accounts::clear)
            status != HttpStatus.UNAUTHORIZED.value() -> keys.forEach(accounts::giveBack)
        }
    }

    /** The path as the controllers match it, so that an encoded letter is no way around a limit. */
    private fun decodedPath(request: HttpServletRequest): String =
        RequestPath
            .parse(request.requestURI, request.contextPath)
            .pathWithinApplication()
            .elements()
            .joinToString("") { if (it is PathContainer.PathSegment) it.valueToMatch() else it.value() }

    /** No charset means UTF-8. A type or charset that cannot be read counts as another one. */
    private fun isUtf8(contentType: String?): Boolean =
        contentType.isNullOrBlank() ||
            runCatching { MediaType.parseMediaType(contentType).charset ?: Charsets.UTF_8 }.getOrNull() == Charsets.UTF_8

    /**
     * The email and the phone number of the body, each in one spelling. Both count when both are
     * there: a route ignores the field it does not know, so one field must not hide the other.
     */
    private fun accountValues(json: JsonNode): List<String> {
        fun text(field: String): String? =
            json
                .get(field)
                ?.takeIf { it.isValueNode && !it.isNull }
                ?.asString()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        return listOfNotNull(
            text("email")?.lowercase(),
            text("phone")?.let { phone -> runCatching { PhoneNumber.fromString(phone).value }.getOrDefault(phone) },
        )
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).toHexString()

    private fun writeTooManyRequests(
        response: HttpServletResponse,
        retryAfterSeconds: Long,
    ) {
        response.setHeader(HttpHeaders.RETRY_AFTER, retryAfterSeconds.toString())
        val error =
            ErrorBody(
                ErrorCodes.TOO_MANY_REQUESTS,
                "Too many tries. Wait a few minutes and try again.",
                mapOf("retryAfterSeconds" to retryAfterSeconds),
            )
        write(response, HttpStatus.TOO_MANY_REQUESTS, ErrorResponse(error))
    }

    private fun write(
        response: HttpServletResponse,
        status: HttpStatus,
        body: ErrorResponse,
    ) {
        response.status = status.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = Charsets.UTF_8.name()
        objectMapper.writeValue(response.writer, body)
    }
}

/** Gives the body that the filter has read to whoever reads it next. */
private class RepeatableBodyRequest(
    request: HttpServletRequest,
    private val body: ByteArray,
) : HttpServletRequestWrapper(request) {
    override fun getInputStream(): ServletInputStream {
        val source = ByteArrayInputStream(body)
        return object : ServletInputStream() {
            override fun read(): Int = source.read()

            override fun read(
                buffer: ByteArray,
                offset: Int,
                length: Int,
            ): Int = source.read(buffer, offset, length)

            override fun isFinished(): Boolean = source.available() == 0

            override fun isReady(): Boolean = true

            override fun setReadListener(listener: ReadListener): Unit =
                throw UnsupportedOperationException("The body is read without a listener")
        }
    }

    override fun getReader(): BufferedReader = inputStream.bufferedReader(charset(characterEncoding ?: Charsets.UTF_8.name()))
}
