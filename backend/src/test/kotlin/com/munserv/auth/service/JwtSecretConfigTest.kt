package com.munserv.auth.service

import com.munserv.shared.types.MemberId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration
import org.springframework.boot.convert.ApplicationConversionService
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.boot.test.context.assertj.AssertableApplicationContext
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import java.time.Clock
import java.util.UUID
import java.util.function.Supplier

class JwtSecretConfigTest {
    // The empty profile list keeps a SPRING_PROFILES_ACTIVE of the machine out of the test.
    private val runner =
        ApplicationContextRunner()
            .withInitializer(ConfigDataApplicationContextInitializer())
            // A running app converts "PT15M" to a Duration; the bare runner needs to be told how.
            .withInitializer { it.beanFactory.conversionService = ApplicationConversionService.getSharedInstance() }
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration::class.java))
            .withBean(Clock::class.java, Supplier { Clock.systemUTC() })
            .withUserConfiguration(JwtService::class.java)
            .withPropertyValues("spring.profiles.active=")

    private val memberId = MemberId(UUID.randomUUID())

    @BeforeEach
    fun setUp() {
        Assumptions.assumeTrue(System.getenv("JWT_SECRET") == null)
    }

    private fun failureMessages(context: AssertableApplicationContext): String {
        val failure = context.startupFailure.shouldNotBeNull()
        return generateSequence(failure) { it.cause }.joinToString("\n") { it.message.orEmpty() }
    }

    private fun tokenOf(context: AssertableApplicationContext): String =
        context.getBean(JwtService::class.java).generateAccessToken(memberId, "member")

    private fun accepts(
        secret: String,
        token: String,
    ): Boolean = JwtService(secret).validateToken(token).isValid

    @Test
    fun `should not start when no profile is active and JWT_SECRET is missing`() {
        runner.run { context -> failureMessages(context) shouldContain "JWT_SECRET" }
    }

    @Test
    fun `should not start when JWT_SECRET is shorter than 32 bytes`() {
        val shortSecret = "x7Qp".repeat(7) + "abc"

        runner.withPropertyValues("JWT_SECRET=$shortSecret").run { context ->
            val messages = failureMessages(context)
            messages shouldContain "JWT_SECRET must be at least 32 bytes long"
            messages shouldNotContain shortSecret
        }
    }

    @Test
    fun `should sign with JWT_SECRET when it is set`() {
        val secret = "a-secret-of-this-pod-with-32-bytes-or-more"

        runner.withPropertyValues("JWT_SECRET=$secret").run { context ->
            val token = tokenOf(context)

            accepts(secret, token) shouldBe true
            accepts("a-secret-of-another-pod-with-32-bytes-or-more", token) shouldBe false
        }
    }

    @Test
    fun `should start with the development value when the local profile is active`() {
        runner.withPropertyValues("spring.profiles.active=local").run { context ->
            accepts("local-development-only-token-secret-not-for-a-pod", tokenOf(context)) shouldBe true
        }
    }

    @Test
    fun `should refuse a secret of 31 bytes and take one of 32`() {
        shouldThrow<IllegalArgumentException> { JwtService("a".repeat(31)) }
        JwtService("a".repeat(32)).generateAccessToken(memberId, "member").isNotBlank() shouldBe true
    }
}
