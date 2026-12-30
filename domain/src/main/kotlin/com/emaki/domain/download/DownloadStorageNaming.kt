package com.emaki.domain.download

import java.math.BigInteger
import java.nio.ByteBuffer
import java.util.UUID

/**
 * Deterministic storage folder names for download tasks: a 22-character base62 short UUID derived
 * from the task id, so the on-disk path never exposes sequential task ids. The derivation is
 * stable across releases because persisted page paths depend on it.
 */
object DownloadStorageNaming {
    private const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    private const val FOLDER_LENGTH = 22
    private const val NAME_PREFIX = "emaki.download.task."
    private val RADIX = BigInteger.valueOf(ALPHABET.length.toLong())

    fun folderName(taskId: Long): String {
        val uuid = UUID.nameUUIDFromBytes("$NAME_PREFIX$taskId".toByteArray(Charsets.UTF_8))
        val bytes = ByteBuffer.allocate(16)
            .putLong(uuid.mostSignificantBits)
            .putLong(uuid.leastSignificantBits)
            .array()
        var value = BigInteger(1, bytes)
        val chars = CharArray(FOLDER_LENGTH)
        for (index in FOLDER_LENGTH - 1 downTo 0) {
            val (quotient, remainder) = value.divideAndRemainder(RADIX)
            chars[index] = ALPHABET[remainder.toInt()]
            value = quotient
        }
        return String(chars)
    }

    fun isFolderName(name: String): Boolean =
        name.length == FOLDER_LENGTH && name.all { it in ALPHABET }
}
