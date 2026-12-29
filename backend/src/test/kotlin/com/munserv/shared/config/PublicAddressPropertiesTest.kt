package com.munserv.shared.config

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class PublicAddressPropertiesTest {
    @Test
    fun `should drop a slash at the end`() {
        PublicAddressProperties("https://ward42.example.org/").base() shouldBe "https://ward42.example.org"
    }

    @Test
    fun `should keep an address without a slash at the end`() {
        PublicAddressProperties("http://localhost:8080").base() shouldBe "http://localhost:8080"
    }

    @ParameterizedTest
    @ValueSource(strings = ["ftp://x", "ward42", "", "http://", "https://ward 42"])
    fun `should refuse an address that is not http or https and name the setting`(address: String) {
        val error = shouldThrow<IllegalArgumentException> { PublicAddressProperties(address) }

        error.message shouldBe "PUBLIC_BASE_URL must be an http or https address"
    }
}
