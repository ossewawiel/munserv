package com.munserv.ai.domain

import com.fasterxml.jackson.annotation.JsonValue
import com.munserv.shared.types.PodId
import java.math.BigDecimal
import java.time.Instant

/** An encrypted AI key with the nonce it was encrypted with. */
class SealedBytes(
    val ciphertext: ByteArray,
    val nonce: ByteArray,
)

/** What the pod keeps of its AI key. */
class StoredAiKey(
    val sealed: SealedBytes,
    val lastFour: String,
    val savedAt: Instant,
    /** When the service refused this key; null again after a test that works. */
    val refusedAt: Instant? = null,
)

/** The most a pod spends on AI in a day, in billionths of a US dollar. */
@JvmInline
value class DailyAiLimit(
    val nanoUsd: Long,
) {
    fun toUsd(): BigDecimal = BigDecimal.valueOf(nanoUsd, NANO_SCALE).setScale(CENT_SCALE)

    companion object {
        private const val NANO_SCALE = 9
        private const val CENT_SCALE = 2
        private val LOWEST_USD = BigDecimal("0.10")
        private val HIGHEST_USD = BigDecimal("100.00")

        val DEFAULT = DailyAiLimit(1_000_000_000)

        /** Null when [usd] is outside $0.10 to $100.00, or has a part of a cent. */
        fun of(usd: BigDecimal): DailyAiLimit? {
            // The range first: it is cheap for a number with a huge exponent
            val allowed = usd >= LOWEST_USD && usd <= HIGHEST_USD && usd.stripTrailingZeros().scale() <= CENT_SCALE
            return if (allowed) DailyAiLimit(usd.movePointRight(NANO_SCALE).longValueExact()) else null
        }
    }
}

/** A pod's own account at the AI provider. */
data class AiAccount(
    val podId: PodId,
    val key: StoredAiKey?,
    val dailyLimit: DailyAiLimit,
)

enum class AiKeyState(
    @get:JsonValue val wireValue: String,
) {
    NONE("none"),
    READY("ready"),
    UNREADABLE("unreadable"),
}
