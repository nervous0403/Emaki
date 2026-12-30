package com.emaki.feature.gallery

import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.TagTranslations

/**
 * Builds gallery search keywords for uploader and tag shortcuts, following the site search syntax:
 * `uploader:<name>` and `namespace:tag` (quoted when the value contains whitespace).
 */
internal fun uploaderSearchQuery(uploader: String): String {
    val name = uploader.trim().removePrefix("@").trim()
    if (name.isEmpty()) return ""
    return "uploader:${quoteSearchValue(name)}"
}

internal fun tagSearchQuery(namespace: String, tag: String): String {
    val cleanNamespace = namespace.trim()
    val cleanTag = tag.trim()
    if (cleanTag.isEmpty()) return ""
    val value = quoteSearchValue(cleanTag)
    return if (cleanNamespace.isEmpty()) value else "$cleanNamespace:$value"
}

/** Turns a list preview tag (`namespace:tag`) into the same quoted search syntax as detail tags. */
internal fun searchQueryFromPreviewTag(rawTag: String): String {
    val trimmed = rawTag.trim()
    if (trimmed.isEmpty()) return ""
    val separator = trimmed.indexOf(':')
    return if (separator > 0) {
        tagSearchQuery(trimmed.substring(0, separator), trimmed.substring(separator + 1))
    } else {
        tagSearchQuery("", trimmed)
    }
}

/** Ehwiki tag definition page used by the tag popup, mirroring EhViewer's "Show definition". */
internal fun tagDefinitionUrl(fullTag: String): String {
    val name = fullTag.substringAfter(':', fullTag).trim().replace(' ', '_')
    return "https://ehwiki.org/wiki/$name"
}

/**
 * Tag chip text for the selected [TagDisplayMode]. ENGLISH keeps the original tag; CHINESE shows
 * the translation and falls back to the original when none exists; BOTH appends the original in
 * parentheses (e.g. `眼镜(glasses)`), also falling back to the original without a translation.
 */
internal fun tagDisplayLabel(
    namespace: String,
    tag: String,
    translations: TagTranslations,
    mode: TagDisplayMode,
): String {
    if (mode == TagDisplayMode.ENGLISH) return tag
    val translated = translations.translateTag(namespace, tag)?.trim()?.takeIf { it.isNotEmpty() && it != tag }
        ?: return tag
    return when (mode) {
        TagDisplayMode.CHINESE -> translated
        TagDisplayMode.BOTH -> "$translated($tag)"
        TagDisplayMode.ENGLISH -> tag
    }
}

/**
 * Tag popup title for the selected [TagDisplayMode]: ENGLISH shows the original `namespace:tag`;
 * CHINESE shows the translated namespace/tag (per-part fallback); BOTH appends the original in
 * parentheses when any part was translated (e.g. `女性:眼镜(female:glasses)`).
 */
internal fun tagDisplayTitle(
    namespace: String,
    tag: String,
    translations: TagTranslations,
    mode: TagDisplayMode,
): String {
    val cleanNamespace = namespace.trim()
    val cleanTag = tag.trim()
    val fullTag = if (cleanNamespace.isEmpty()) cleanTag else "$cleanNamespace:$cleanTag"
    if (mode == TagDisplayMode.ENGLISH) return fullTag
    val namespaceLabel = cleanNamespace
        .takeIf { it.isNotEmpty() }
        ?.let { translations.translateNamespace(it)?.trim()?.takeIf { value -> value.isNotEmpty() } ?: it }
    val tagLabel = translations.translateTag(cleanNamespace, cleanTag)?.trim()?.takeIf { it.isNotEmpty() } ?: cleanTag
    val translated = if (namespaceLabel != null) "$namespaceLabel:$tagLabel" else tagLabel
    return when {
        translated == fullTag -> fullTag
        mode == TagDisplayMode.CHINESE -> translated
        else -> "$translated($fullTag)"
    }
}

private fun quoteSearchValue(value: String): String =
    if (value.any { it.isWhitespace() }) "\"$value\"" else value
