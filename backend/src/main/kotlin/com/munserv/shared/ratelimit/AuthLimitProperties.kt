package com.munserv.shared.ratelimit

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * Limits of the routes under `/api/v1/auth`, set through `MUNSERV_AUTH_LIMIT_*`.
 *
 * [requestsPerAddress] requests from one address to one route fit in one [addressWindow].
 * [failuresPerAccount] tries for one email or phone number may answer `401` in one [accountWindow].
 */
@ConfigurationProperties(prefix = "munserv.auth-limit")
data class AuthLimitProperties(
    val requestsPerAddress: Int = 60,
    val addressWindow: Duration = Duration.ofMinutes(1),
    val failuresPerAccount: Int = 5,
    val accountWindow: Duration = Duration.ofMinutes(15),
)
