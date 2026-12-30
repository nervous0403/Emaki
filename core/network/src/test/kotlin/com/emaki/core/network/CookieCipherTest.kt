package com.emaki.core.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieCipherTest {
    @Test
    fun aesGcmCodecRoundTripsWithRandomIvs() {
        val cipher = JvmAesGcmCipher()
        val plaintext = """[{"name":"ipb_member_id","value":"secret-value"}]""".toByteArray()

        val first = cipher.encrypt(plaintext)
        val second = cipher.encrypt(plaintext)
        assertFalse(first.contentEquals(second))
        assertArrayEquals(plaintext, cipher.decrypt(first))
        assertArrayEquals(plaintext, cipher.decrypt(second))
        assertFalse(String(first, Charsets.ISO_8859_1).contains("secret-value"))
        assertFalse(String(first, Charsets.ISO_8859_1).contains("ipb_member_id"))
    }

    @Test
    fun aesGcmCodecDetectsTamperingAndMalformedPayloads() {
        val cipher = JvmAesGcmCipher()
        val encrypted = cipher.encrypt("payload".toByteArray())

        val tampered = encrypted.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x01).toByte()
        assertThrows(CookieStorageException::class.java) { cipher.decrypt(tampered) }
        assertThrows(CookieStorageException::class.java) { cipher.decrypt("not-a-payload".toByteArray()) }
        assertThrows(CookieStorageException::class.java) { cipher.decrypt(byteArrayOf(2, 12) + ByteArray(30)) }
        assertThrows(CookieStorageException::class.java) { cipher.decrypt(byteArrayOf(1, 0) + ByteArray(30)) }
    }

    @Test
    fun androidKeystoreCipherSurfacesUnavailableKeystoreAsStorageException() {
        val cipher = AndroidKeystoreCookieCipher(keyAlias = "emaki_test_unavailable")
        val error = assertThrows(CookieStorageException::class.java) {
            cipher.encrypt("payload".toByteArray())
        }
        assertTrue(error.message!!.contains("Android Keystore"))
        assertThrows(CookieStorageException::class.java) {
            cipher.decrypt(byteArrayOf(1, 12) + ByteArray(16))
        }
    }
}
