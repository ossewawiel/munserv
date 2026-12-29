package com.munserv.shared.config

import com.munserv.MunServApplication
import com.munserv.TestContainersConfig
import com.munserv.shared.ratelimit.AuthLimitProperties
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.assertions.withClue
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.context.TypeExcludeFilter
import org.springframework.boot.context.logging.LoggingApplicationListener
import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource
import org.springframework.core.type.classreading.MetadataReader
import org.springframework.core.type.classreading.MetadataReaderFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

private const val NO_PROFILE = ""
private const val LARGEST_SENSIBLE_LIMIT = 1_000

/**
 * Proves the first half of exit M1-2 of specs/requirements/v1.md, on the app that a pod runs: only the
 * classes of src/main, a working database, and an environment that this test writes itself.
 */
class StartWithSecretExitTest {
    companion object {
        private val database = TestContainersConfig().postgresContainer()
        private val secretOf32Bytes = "k9".repeat(16)

        @JvmStatic
        @BeforeAll
        fun startDatabase() = database.start()

        @JvmStatic
        @AfterAll
        fun stopDatabase() = database.stop()
    }

    /** Keeps the test classes, which share the package of the app, out of its component scan. */
    private class OnlyTheApp : TypeExcludeFilter() {
        private val appClasses =
            MunServApplication::class.java.protectionDomain.codeSource.location
                .toString()

        override fun match(
            metadataReader: MetadataReader,
            metadataReaderFactory: MetadataReaderFactory,
        ): Boolean =
            !metadataReader.resource.url
                .toString()
                .startsWith(appClasses)

        override fun equals(other: Any?): Boolean = other is OnlyTheApp

        override fun hashCode(): Int = OnlyTheApp::class.hashCode()
    }

    /** [variables] is all that the app sees of a machine, so a JWT_SECRET of the real one cannot reach it. */
    private fun environmentOf(variables: Map<String, String>) =
        StandardEnvironment().apply {
            val name = StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME
            propertySources.replace(name, SystemEnvironmentPropertySource(name, variables))
            propertySources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME)
        }

    private fun start(
        profile: String,
        variables: Map<String, String> = emptyMap(),
    ): ConfigurableApplicationContext {
        val builder =
            SpringApplicationBuilder(MunServApplication::class.java)
                .environment(environmentOf(variables))
                .initializers(
                    ApplicationContextInitializer<ConfigurableApplicationContext> {
                        it.beanFactory.registerSingleton("onlyTheApp", OnlyTheApp())
                    },
                )
        // The log levels are global: those of the local profile would stay on for the tests that follow.
        val application = builder.application()
        application.setListeners(application.listeners.filterNot { it is LoggingApplicationListener })
        return builder.run(
            "--spring.profiles.active=$profile",
            "--spring.datasource.url=${database.jdbcUrl}",
            "--spring.datasource.username=${database.username}",
            "--spring.datasource.password=${database.password}",
            "--server.port=0",
        )
    }

    private fun ConfigurableApplicationContext.send(
        path: String,
        body: String? = null,
    ): Int {
        val port = environment.getRequiredProperty("local.server.port")
        val request = HttpRequest.newBuilder(URI.create("http://localhost:$port$path"))
        body?.let { request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(it)) }
        return HttpClient.newHttpClient().use {
            it.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode()
        }
    }

    @Test
    fun `should refuse to start when JWT_SECRET is missing outside the local profile`() {
        listOf(NO_PROFILE, "production").forEach { profile ->
            withClue("profile '$profile'") {
                val failure = shouldThrowAny { start(profile).close() }

                generateSequence(failure) { it.cause }.last().message.orEmpty() shouldContain "JWT_SECRET"
            }
        }
    }

    @Test
    fun `should start and serve when JWT_SECRET of 32 bytes is the one difference`() {
        val app = shouldNotThrowAny { start(NO_PROFILE, mapOf("JWT_SECRET" to secretOf32Bytes)) }

        app.use { it.send("/actuator/health") shouldBe 200 }
    }

    @Test
    fun `should start and serve with the local profile and no JWT_SECRET`() {
        val app = shouldNotThrowAny { start("local") }

        app.use { it.send("/actuator/health") shouldBe 200 }
    }

    @Test
    fun `should answer 429 past the limits that a pod has when it sets none`() {
        start(NO_PROFILE, mapOf("JWT_SECRET" to secretOf32Bytes)).use { app ->
            val limits = app.getBean(AuthLimitProperties::class.java)
            limits.failuresPerAccount shouldBeInRange 1..LARGEST_SENSIBLE_LIMIT
            limits.requestsPerAddress shouldBeInRange 1..LARGEST_SENSIBLE_LIMIT
            val wrongLogin = """{"email":"nobody@example.com","password":"wrongpassword"}"""

            val logins = List(limits.failuresPerAccount + 1) { app.send("/api/v1/auth/admin/login", wrongLogin) }
            val checks = List(limits.requestsPerAddress + 1) { app.send("/api/v1/auth/check-phone?phone=%2B27831234567") }

            logins shouldBe List(limits.failuresPerAccount) { 401 } + 429
            checks shouldBe List(limits.requestsPerAddress) { 200 } + 429
        }
    }
}
