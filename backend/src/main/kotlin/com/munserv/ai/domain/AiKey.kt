package com.munserv.ai.domain

/** The pod's key at the AI service. It never shows itself in a log or an exception text. */
@JvmInline
value class AiKey(
    val value: String,
) {
    override fun toString(): String = "AiKey(****)"
}
