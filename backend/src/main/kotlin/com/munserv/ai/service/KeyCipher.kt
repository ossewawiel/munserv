package com.munserv.ai.service

import com.munserv.ai.domain.AiKey
import com.munserv.ai.domain.SealedBytes
import com.munserv.shared.types.PodId
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

sealed interface EncryptResult {
    data class Encrypted(
        val sealed: SealedBytes,
    ) : EncryptResult

    data object NoSecret : EncryptResult
}

sealed interface DecryptResult {
    data class Decrypted(
        val key: AiKey,
    ) : DecryptResult

    data object NoSecret : DecryptResult

    /** Another secret, another pod, or changed bytes. */
    data object Unreadable : DecryptResult
}

/** AES-256-GCM with `AI_KEY_SECRET`, which is not in the database. The pod id is the additional data. */
@Component
class KeyCipher(
    @Value("\${munserv.ai.key-secret:}") encodedSecret: String,
) {
    private val secret: SecretKeySpec? = encodedSecret.takeIf { it.isNotBlank() }?.let { secretOf(it.trim()) }
    private val random = SecureRandom()

    val hasSecret: Boolean get() = secret != null

    fun encrypt(
        key: AiKey,
        podId: PodId,
    ): EncryptResult {
        val secret = secret ?: return EncryptResult.NoSecret
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = cipherFor(Cipher.ENCRYPT_MODE, secret, nonce, podId)
        return EncryptResult.Encrypted(SealedBytes(cipher.doFinal(key.value.toByteArray()), nonce))
    }

    fun decrypt(
        sealed: SealedBytes,
        podId: PodId,
    ): DecryptResult {
        val secret = secret ?: return DecryptResult.NoSecret
        return try {
            val cipher = cipherFor(Cipher.DECRYPT_MODE, secret, sealed.nonce, podId)
            DecryptResult.Decrypted(AiKey(String(cipher.doFinal(sealed.ciphertext))))
        } catch (e: GeneralSecurityException) {
            DecryptResult.Unreadable
        }
    }

    private fun cipherFor(
        mode: Int,
        secret: SecretKeySpec,
        nonce: ByteArray,
        podId: PodId,
    ): Cipher =
        Cipher.getInstance(TRANSFORMATION).apply {
            init(mode, secret, GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(podId.value.toString().toByteArray())
        }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val SECRET_BYTES = 32
        const val NONCE_BYTES = 12
        const val TAG_BITS = 128
        const val BAD_SECRET =
            "AI_KEY_SECRET must be 32 bytes in Base64. Make one with `openssl rand -base64 32`, or leave it unset."

        /** Stops the start with [BAD_SECRET], which never quotes what was set. */
        fun secretOf(encoded: String): SecretKeySpec {
            val bytes = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
            require(bytes != null && bytes.size == SECRET_BYTES) { BAD_SECRET }
            return SecretKeySpec(bytes, "AES")
        }
    }
}
