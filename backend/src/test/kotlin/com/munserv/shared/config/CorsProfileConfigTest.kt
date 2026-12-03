package com.munserv.shared.config

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.PropertySource
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.io.ClassPathResource

class CorsProfileConfigTest {
    private val documents: List<PropertySource<*>> =
        YamlPropertySourceLoader().load("application", ClassPathResource("application.yml"))

    @BeforeEach
    fun setUp() {
        Assumptions.assumeTrue(System.getenv("CORS_ALLOWED_ORIGIN_PATTERNS") == null)
    }

    private fun isLocalDocument(source: PropertySource<*>): Boolean = source.getProperty("spring.config.activate.on-profile") == "local"

    private fun bind(sources: List<PropertySource<*>>): CorsProperties {
        val env = StandardEnvironment()
        sources.forEach { env.propertySources.addLast(it) }
        return Binder.get(env).bind("munserv.cors", CorsProperties::class.java).orElse(CorsProperties()) ?: CorsProperties()
    }

    @Test
    fun `should allow localhost and loopback when the local profile is active`() {
        val local = documents.filter(::isLocalDocument)
        val base = documents.filterNot(::isLocalDocument)

        bind(local + base).patterns() shouldBe listOf("http://localhost:*", "http://127.0.0.1:*")
    }

    @Test
    fun `should keep no cross-origin pattern when no profile is active`() {
        bind(documents.filterNot(::isLocalDocument)).patterns().shouldBeEmpty()
    }
}
