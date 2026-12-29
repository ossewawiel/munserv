package com.munserv.ai

import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import org.junit.jupiter.api.Test
import java.io.File

class AiBoundaryTest {
    @Test
    fun `should let only AiCalls ask the AI service`() {
        val naming =
            File("src/main/kotlin")
                .walk()
                .filter { it.extension == "kt" && Regex("\\bAiAdvisor\\b").containsMatchIn(it.readText()) }
                .map { it.name }
                .toList()

        naming shouldContainExactlyInAnyOrder listOf("AiAdvisor.kt", "ClaudeAdvisor.kt", "AiCalls.kt")
    }
}
