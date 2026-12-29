package com.munserv.ai.repository

import com.munserv.ai.domain.AiAccount
import com.munserv.ai.domain.CallOverLimit
import com.munserv.ai.domain.DailyAiLimit
import com.munserv.ai.domain.SealedBytes
import com.munserv.ai.domain.StoredAiKey
import com.munserv.shared.types.PodId
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate

/** The `ai_accounts` table. It gets the key encrypted only, never as it was typed. */
@Repository
class AiAccountRepository(
    private val jdbc: NamedParameterJdbcTemplate,
) {
    /** The account of the pod; a pod that never saved anything has the default one. */
    fun find(podId: PodId): AiAccount =
        jdbc
            .query("SELECT * FROM ai_accounts WHERE pod_id = :podId", mapOf("podId" to podId.value)) { row, _ ->
                AiAccount(podId, keyOf(row), DailyAiLimit(row.getLong("daily_limit_nano_usd")), overLimitOf(row))
            }.firstOrNull() ?: AiAccount(podId, null, DailyAiLimit.DEFAULT)

    fun saveKey(
        podId: PodId,
        key: StoredAiKey,
    ) {
        jdbc.update(
            """
            INSERT INTO ai_accounts (pod_id, key_ciphertext, key_nonce, key_last_four, key_saved_at)
            VALUES (:podId, :ciphertext, :nonce, :lastFour, :savedAt)
            ON CONFLICT (pod_id) DO UPDATE SET
                key_ciphertext = EXCLUDED.key_ciphertext,
                key_nonce = EXCLUDED.key_nonce,
                key_last_four = EXCLUDED.key_last_four,
                key_saved_at = EXCLUDED.key_saved_at,
                key_refused_at = NULL
            """,
            mapOf(
                "podId" to podId.value,
                "ciphertext" to key.sealed.ciphertext,
                "nonce" to key.sealed.nonce,
                "lastFour" to key.lastFour,
                "savedAt" to Timestamp.from(key.savedAt),
            ),
        )
    }

    fun removeKey(podId: PodId) {
        jdbc.update(
            """
            UPDATE ai_accounts SET key_ciphertext = NULL, key_nonce = NULL, key_last_four = NULL,
                key_saved_at = NULL, key_refused_at = NULL
            WHERE pod_id = :podId
            """,
            mapOf("podId" to podId.value),
        )
    }

    fun saveDailyLimit(
        podId: PodId,
        limit: DailyAiLimit,
    ) {
        jdbc.update(
            """
            INSERT INTO ai_accounts (pod_id, daily_limit_nano_usd) VALUES (:podId, :limit)
            ON CONFLICT (pod_id) DO UPDATE SET daily_limit_nano_usd = EXCLUDED.daily_limit_nano_usd
            """,
            mapOf("podId" to podId.value, "limit" to limit.nanoUsd),
        )
    }

    /**
     * Marks or clears the refusal of one key. The nonce is new with each save, so a late answer
     * about an earlier key changes nothing.
     */
    fun setKeyRefused(
        podId: PodId,
        key: SealedBytes,
        refusedAt: Instant?,
    ) {
        jdbc.update(
            "UPDATE ai_accounts SET key_refused_at = :refusedAt WHERE pod_id = :podId AND key_nonce = :nonce",
            mapOf("podId" to podId.value, "nonce" to key.nonce, "refusedAt" to refusedAt?.let(Timestamp::from)),
        )
    }

    /** Keeps the call that did not fit, in place of an earlier one. */
    fun saveOverLimit(
        podId: PodId,
        call: CallOverLimit,
    ) {
        jdbc.update(
            "UPDATE ai_accounts SET limit_refused_day = :day, limit_refused_nano_usd = :highest WHERE pod_id = :podId",
            mapOf("podId" to podId.value, "day" to call.day, "highest" to call.highestNanoUsd),
        )
    }

    /** The limit, with the account locked until the transaction ends; null when the pod has no account. */
    fun lockDailyLimit(podId: PodId): DailyAiLimit? =
        jdbc
            .query(
                "SELECT daily_limit_nano_usd FROM ai_accounts WHERE pod_id = :podId FOR UPDATE",
                mapOf("podId" to podId.value),
            ) { row, _ -> DailyAiLimit(row.getLong("daily_limit_nano_usd")) }
            .firstOrNull()

    private fun overLimitOf(row: ResultSet): CallOverLimit? {
        val day = row.getObject("limit_refused_day", LocalDate::class.java) ?: return null
        return CallOverLimit(day, row.getLong("limit_refused_nano_usd"))
    }

    private fun keyOf(row: ResultSet): StoredAiKey? {
        val ciphertext = row.getBytes("key_ciphertext") ?: return null
        return StoredAiKey(
            sealed = SealedBytes(ciphertext, row.getBytes("key_nonce")),
            lastFour = row.getString("key_last_four"),
            savedAt = row.getTimestamp("key_saved_at").toInstant(),
            refusedAt = row.getTimestamp("key_refused_at")?.toInstant(),
        )
    }
}
