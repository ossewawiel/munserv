package com.munserv.ai.repository

import com.munserv.ai.domain.AiCallId
import com.munserv.ai.domain.AiCallResult
import com.munserv.ai.domain.AiHelper
import com.munserv.ai.domain.AiUsage
import com.munserv.shared.types.PodId
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.UUID

/** The `ai_calls` table. It names no member, issue or photo. */
@Repository
class AiCallRepository(
    private val jdbc: NamedParameterJdbcTemplate,
) {
    /** What the day's calls have cost; a call without a known cost counts with all that was set aside. */
    fun spentNanoUsd(
        podId: PodId,
        day: LocalDate,
    ): Long =
        jdbc
            .query(
                "SELECT COALESCE(SUM(COALESCE(cost_nano_usd, reserved_nano_usd)), 0) AS spent " +
                    "FROM ai_calls WHERE pod_id = :podId AND day = :day",
                mapOf("podId" to podId.value, "day" to day),
            ) { row, _ -> row.getLong("spent") }
            .single()

    fun setAside(
        podId: PodId,
        helper: AiHelper,
        model: String,
        day: LocalDate,
        reservedNanoUsd: Long,
    ): AiCallId {
        val id = AiCallId(UUID.randomUUID())
        jdbc.update(
            """
            INSERT INTO ai_calls (id, pod_id, helper, model, day, reserved_nano_usd)
            VALUES (:id, :podId, :helper, :model, :day, :reserved)
            """,
            mapOf(
                "id" to id.value,
                "podId" to podId.value,
                "helper" to helper.wireValue,
                "model" to model,
                "day" to day,
                "reserved" to reservedNanoUsd,
            ),
        )
        return id
    }

    /** [costNanoUsd] is null when the cost is unknown, and [usage] when the service told none. */
    fun settle(
        id: AiCallId,
        result: AiCallResult,
        costNanoUsd: Long?,
        usage: AiUsage?,
    ) {
        jdbc.update(
            """
            UPDATE ai_calls SET result = :result, cost_nano_usd = :cost,
                input_tokens = :inputTokens, output_tokens = :outputTokens
            WHERE id = :id
            """,
            mapOf(
                "id" to id.value,
                "result" to result.wireValue,
                "cost" to costNanoUsd,
                "inputTokens" to usage?.inputTokens,
                "outputTokens" to usage?.outputTokens,
            ),
        )
    }
}
