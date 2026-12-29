package com.munserv.ai.domain

/** The pod's key at the AI service. It never shows itself in a log or an exception text. */
@JvmInline
value class AiKey(
    val value: String,
) {
    override fun toString(): String = "AiKey(****)"

    /** All of the key that may be shown. */
    val lastFour: String get() = value.takeLast(SHOWN_CHARACTERS)

    companion object {
        private const val SHOWN_CHARACTERS = 4
        private const val PREFIX = "sk-ant-"
        private val LENGTHS = 20..300
        private val VISIBLE_ASCII = '!'..'~'

        /** The key without the blanks around it, or null when it cannot be an AI key. */
        fun parse(input: String): AiKey? {
            val key = input.trim()
            val valid = key.startsWith(PREFIX) && key.length in LENGTHS && key.all { it in VISIBLE_ASCII }
            return if (valid) AiKey(key) else null
        }
    }
}
