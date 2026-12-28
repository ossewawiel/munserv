package com.munserv.shared.config

import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.EnumerablePropertySource
import org.springframework.core.env.PropertySource
import org.springframework.core.io.ClassPathResource

class LoggingProfileConfigTest {
    private val documents: List<PropertySource<*>> =
        YamlPropertySourceLoader().load("application", ClassPathResource("application.yml"))

    private fun isLocalDocument(source: PropertySource<*>): Boolean = source.getProperty("spring.config.activate.on-profile") == "local"

    private fun levels(sources: List<PropertySource<*>>): Map<String, String> =
        sources
            .filterIsInstance<EnumerablePropertySource<*>>()
            .flatMap { source ->
                source.propertyNames
                    .filter { it.startsWith(LEVEL_PREFIX) }
                    .map { it.removePrefix(LEVEL_PREFIX) to source.getProperty(it).toString() }
            }.toMap()

    private fun logCodes(sources: List<PropertySource<*>>): String? =
        sources.firstNotNullOfOrNull { it.getProperty("munserv.otp.log-codes") }?.toString()

    @Test
    fun `should log at INFO or higher when no profile is active`() {
        val base = documents.filterNot(::isLocalDocument)

        val levels = levels(base)

        levels["root"] shouldBe "INFO"
        levels.values.forEach { it.uppercase() shouldBeIn listOf("INFO", "WARN", "ERROR", "OFF") }
        logCodes(base) shouldBeIn listOf(null, "false")
    }

    @Test
    fun `should keep the debug levels and log codes when the local profile is active`() {
        val local = documents.filter(::isLocalDocument)

        levels(local) shouldBe
            mapOf(
                "com.munserv" to "DEBUG",
                "org.hibernate.SQL" to "DEBUG",
                "org.hibernate.orm.jdbc.bind" to "TRACE",
                "org.springframework.web.servlet.DispatcherServlet" to "DEBUG",
            )
        logCodes(local) shouldBe "true"
    }

    private companion object {
        const val LEVEL_PREFIX = "logging.level."
    }
}
