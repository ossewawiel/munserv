package com.munserv.shared.domain

import com.munserv.auth.domain.MemberStatus
import com.munserv.bootstrap.domain.BootstrapStatus
import com.munserv.issues.domain.IssueState
import com.munserv.pod.domain.PodSetupStatus
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.lang.reflect.Modifier
import java.net.URLClassLoader

class SealedStateInitialisationTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("issueStateObjects")
    fun `should list no null entry when this state initialises first`(className: String) {
        freshLoader().use { loader ->
            Class.forName(className, true, loader)
            val issueState = Class.forName(ISSUE_STATE, false, loader)
            val companion = issueState.getDeclaredField("Companion").get(null)
            val entries = companion.javaClass.getMethod("getEntries").invoke(companion) as List<*>

            entries.size shouldBe ISSUE_STATE_COUNT
            entries shouldNotContain null
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("allStateObjects")
    fun `should hold no other state in a static field when this state initialises`(className: String) {
        freshLoader().use { loader ->
            val stateClass = Class.forName(className, true, loader)
            val offenders =
                listOfNotNull(stateClass, stateClass.superclass)
                    .flatMap { type ->
                        type.declaredFields
                            .filter { Modifier.isStatic(it.modifiers) }
                            .filter { field ->
                                field.isAccessible = true
                                (field.get(null) as? Collection<*>)?.isNotEmpty() == true
                            }.map { "${type.name}.${it.name}" }
                    }

            offenders.shouldBeEmpty()
        }
    }

    companion object {
        private const val ISSUE_STATE = "com.munserv.issues.domain.IssueState"
        private const val ISSUE_STATE_COUNT = 7

        private fun freshLoader(): URLClassLoader =
            URLClassLoader(
                listOf(IssueState::class.java, Unit::class.java)
                    .map { it.protectionDomain.codeSource.location }
                    .toTypedArray(),
                ClassLoader.getPlatformClassLoader(),
            )

        private fun objectNames(sealed: Class<*>): List<String> =
            sealed.declaredClasses
                .filter { sealed.isAssignableFrom(it) && it != sealed }
                .filter { type -> type.declaredFields.any { it.name == "INSTANCE" } }
                .map { it.name }

        @JvmStatic
        fun issueStateObjects(): List<String> = objectNames(IssueState::class.java)

        @JvmStatic
        fun allStateObjects(): List<String> =
            listOf(
                IssueState::class.java,
                MemberStatus::class.java,
                BootstrapStatus::class.java,
                PodSetupStatus::class.java,
            ).flatMap { objectNames(it) }
    }
}
