package com.munserv.ai.service

import com.munserv.ai.domain.AiKey
import com.munserv.ai.domain.SealedBytes
import com.munserv.shared.types.PodId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.util.Base64
import java.util.UUID

class KeyCipherTest {
    private val cipher = KeyCipher(secretOf('a'))
    private val pod = PodId(UUID.randomUUID())
    private val key = AiKey("sk-ant-test-0000000000000000wXyZ")

    private fun secretOf(
        filler: Char,
        length: Int = 32,
    ): String = Base64.getEncoder().encodeToString(filler.toString().repeat(length).toByteArray())

    private fun encrypted(): EncryptResult.Encrypted = cipher.encrypt(key, pod).shouldBeInstanceOf<EncryptResult.Encrypted>()

    @Test
    fun `should give the key back when the secret and the pod are the same`() {
        cipher.decrypt(encrypted().sealed, pod) shouldBe DecryptResult.Decrypted(key)
    }

    @Test
    fun `should use a new nonce each time`() {
        val first = encrypted().sealed
        val second = encrypted().sealed

        first.nonce.toList() shouldNotBe second.nonce.toList()
        first.ciphertext.toList() shouldNotBe second.ciphertext.toList()
    }

    @Test
    fun `should be unreadable with another secret, another pod or one changed byte`() {
        val sealed = encrypted().sealed
        val changed = sealed.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }

        KeyCipher(secretOf('b')).decrypt(sealed, pod) shouldBe DecryptResult.Unreadable
        cipher.decrypt(sealed, PodId(UUID.randomUUID())) shouldBe DecryptResult.Unreadable
        cipher.decrypt(SealedBytes(changed, sealed.nonce), pod) shouldBe DecryptResult.Unreadable
    }

    @Test
    fun `should answer NoSecret without a secret`() {
        val without = KeyCipher("")

        without.hasSecret shouldBe false
        without.encrypt(key, pod) shouldBe EncryptResult.NoSecret
        without.decrypt(encrypted().sealed, pod) shouldBe DecryptResult.NoSecret
    }

    @Test
    fun `should refuse a secret that is not 32 bytes in Base64`() {
        listOf(secretOf('a', 16), secretOf('a', 33), "not base64 at all!").forEach { secret ->
            val failure = shouldThrow<IllegalArgumentException> { KeyCipher(secret) }

            failure.message shouldContain "AI_KEY_SECRET"
            failure.message shouldNotContain secret
        }
    }
}
