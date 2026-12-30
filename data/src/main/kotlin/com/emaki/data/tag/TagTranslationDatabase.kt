package com.emaki.data.tag

import java.nio.ByteBuffer
import java.util.Base64
import java.util.Locale
import com.emaki.domain.tag.TagTranslations

/**
 * In-memory tag translation database in the EhTagTranslation line format used by EhViewer:
 * a 4-byte big-endian body length followed by UTF-8 lines of `key\rbase64(translation)`.
 * Keys carry EhViewer's namespace prefixes (`f:`, `n:`, `a:`, ...).
 */
class TagTranslationDatabase private constructor(
    private val entries: Map<String, String>,
) : TagTranslations {
    override fun translateTag(namespace: String, tag: String): String? {
        val cleanTag = tag.trim()
        if (cleanTag.isEmpty()) return null
        val prefix = translationPrefix(namespace)
        return entries[prefix + cleanTag]
    }

    override fun translateNamespace(namespace: String): String? {
        val normalized = normalizeNamespace(namespace)
        if (normalized.isEmpty()) return null
        return entries["n:$normalized"]
    }

    private fun translationPrefix(namespace: String): String {
        val raw = namespace.trim()
        val lowered = raw.lowercase(Locale.ROOT)
        if (raw.length <= 3 && PREFIX_TO_NAMESPACE.containsKey("$raw:")) return "$raw:"
        if (raw.length <= 3 && PREFIX_TO_NAMESPACE.containsKey("$lowered:")) return "$lowered:"
        return NAMESPACE_TO_PREFIX[raw] ?: NAMESPACE_TO_PREFIX[lowered] ?: ""
    }

    private fun normalizeNamespace(namespace: String): String {
        val raw = namespace.trim()
        if (raw.isEmpty()) return ""
        val lowered = raw.lowercase(Locale.ROOT)
        PREFIX_TO_NAMESPACE["$raw:"]?.let { return it }
        PREFIX_TO_NAMESPACE["$lowered:"]?.let { return it }
        return if (NAMESPACE_TO_PREFIX.containsKey(lowered)) lowered else raw
    }

    companion object {
        const val ASSET_NAME: String = "tag-translations-zh-rCN"

        val NAMESPACE_TO_PREFIX: Map<String, String> = mapOf(
            "rows" to "n:",
            "artist" to "a:",
            "cosplayer" to "cos:",
            "character" to "c:",
            "female" to "f:",
            "group" to "g:",
            "language" to "l:",
            "location" to "loc:",
            "male" to "m:",
            "misc" to "",
            "mixed" to "x:",
            "other" to "o:",
            "parody" to "p:",
            "reclass" to "r:",
        )

        val PREFIX_TO_NAMESPACE: Map<String, String> = mapOf(
            "n:" to "rows",
            "a:" to "artist",
            "cos:" to "cosplayer",
            "c:" to "character",
            "f:" to "female",
            "g:" to "group",
            "l:" to "language",
            "loc:" to "location",
            "m:" to "male",
            "" to "misc",
            "x:" to "mixed",
            "o:" to "other",
            "p:" to "parody",
            "r:" to "reclass",
        )

        fun parse(bytes: ByteArray): TagTranslationDatabase {
            if (bytes.size < 4) return TagTranslationDatabase(emptyMap())
            val bodyLength = ByteBuffer.wrap(bytes, 0, 4).int
            if (bodyLength <= 0) return TagTranslationDatabase(emptyMap())
            val end = minOf(4 + bodyLength, bytes.size)
            if (end <= 4) return TagTranslationDatabase(emptyMap())
            val body = String(bytes, 4, end - 4, Charsets.UTF_8)
            val entries = HashMap<String, String>(body.count { it == '\n' } + 1)
            body.split('\n').forEach { line ->
                val separator = line.indexOf('\r')
                if (separator <= 0 || separator >= line.length - 1) return@forEach
                val key = line.substring(0, separator)
                val encoded = line.substring(separator + 1)
                val value = runCatching {
                    String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
                }.getOrNull()
                if (!value.isNullOrBlank()) entries[key] = value
            }
            return TagTranslationDatabase(entries)
        }
    }
}
