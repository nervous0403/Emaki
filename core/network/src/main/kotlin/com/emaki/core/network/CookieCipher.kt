package com.emaki.core.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class CookieStorageException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

interface CookieCipher {
    /** Encrypts [plaintext] with authenticated encryption (AES-GCM). */
    fun encrypt(plaintext: ByteArray): ByteArray

    /** Decrypts a payload produced by [encrypt]; throws [CookieStorageException] on failure. */
    fun decrypt(ciphertext: ByteArray): ByteArray
}

internal object AesGcmCodec {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128
    private const val FORMAT_VERSION: Byte = 1
    private const val HEADER_BYTES = 2

    fun encrypt(key: SecretKey, plaintext: ByteArray): ByteArray {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plaintext)
            return ByteArray(HEADER_BYTES + iv.size + encrypted.size).also { output ->
                output[0] = FORMAT_VERSION
                output[1] = iv.size.toByte()
                System.arraycopy(iv, 0, output, HEADER_BYTES, iv.size)
                System.arraycopy(encrypted, 0, output, HEADER_BYTES + iv.size, encrypted.size)
            }
        } catch (e: CookieStorageException) {
            throw e
        } catch (e: Exception) {
            throw CookieStorageException("Failed to encrypt cookie payload", e)
        }
    }

    fun decrypt(key: SecretKey, payload: ByteArray): ByteArray {
        try {
            if (payload.size <= HEADER_BYTES || payload[0] != FORMAT_VERSION) {
                throw CookieStorageException("Unsupported cookie payload format")
            }
            val ivLength = payload[1].toInt() and 0xFF
            if (ivLength <= 0 || payload.size <= HEADER_BYTES + ivLength) {
                throw CookieStorageException("Malformed cookie payload")
            }
            val iv = payload.copyOfRange(HEADER_BYTES, HEADER_BYTES + ivLength)
            val ciphertext = payload.copyOfRange(HEADER_BYTES + ivLength, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            return cipher.doFinal(ciphertext)
        } catch (e: CookieStorageException) {
            throw e
        } catch (e: Exception) {
            throw CookieStorageException("Failed to decrypt cookie payload", e)
        }
    }
}

/**
 * AES-GCM cipher backed by an Android Keystore key. The key never leaves the
 * Keystore and every encryption uses a provider-generated random IV.
 */
class AndroidKeystoreCookieCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : CookieCipher {
    override fun encrypt(plaintext: ByteArray): ByteArray = AesGcmCodec.encrypt(loadOrCreateKey(), plaintext)

    override fun decrypt(ciphertext: ByteArray): ByteArray = AesGcmCodec.decrypt(loadOrCreateKey(), ciphertext)

    private fun loadOrCreateKey(): SecretKey {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) return existing
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .build()
            generator.init(spec)
            return generator.generateKey()
        } catch (e: Exception) {
            throw CookieStorageException("Android Keystore unavailable for cookie encryption", e)
        }
    }

    companion object {
        const val DEFAULT_KEY_ALIAS = "emaki_cookie_store_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_SIZE_BITS = 256
    }
}
