package com.munserv.ai.domain

import com.fasterxml.jackson.annotation.JsonValue
import java.util.UUID

@JvmInline
value class AiCallId(
    val value: UUID,
)

/** What came of a call, as it is kept. */
enum class AiCallResult(
    val wireValue: String,
) {
    ANSWER("answer"),
    NO_ANSWER("no_answer"),
    KEY_REFUSED("key_refused"),
    NO_CREDIT("no_credit"),
    BUSY("busy"),
    FAILED("failed"),
}

/** What the pod chief learns from a test of the key. */
enum class AiKeyTestResult(
    @get:JsonValue val wireValue: String,
) {
    WORKS("works"),
    NO_KEY("no_key"),
    KEY_UNREADABLE("key_unreadable"),
    REFUSED("refused"),
    NO_CREDIT("no_credit"),
    LIMIT_REACHED("limit_reached"),
    UNREACHABLE("unreachable"),
}
