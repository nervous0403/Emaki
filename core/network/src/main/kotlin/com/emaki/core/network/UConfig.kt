package com.emaki.core.network

/** Keys used inside the site `uconfig` cookie value (`<code>_<value>` joined by `-`). */
enum class UConfigKey(val code: String) {
    LOAD_FROM_HAH("uh"),
    IMAGE_SIZE("xr"),
    SCALE_WIDTH("rx"),
    SCALE_HEIGHT("ry"),
    GALLERY_TITLE("tl"),
    ARCHIVER_DOWNLOAD("ar"),
    LAYOUT_MODE("dm"),
    POPULAR("prn"),
    DEFAULT_CATEGORIES("cats"),
    FAVORITES_SORT("fs"),
    EXCLUDED_NAMESPACES("xns"),
    EXCLUDED_LANGUAGES("xl"),
    RESULT_COUNT("rc"),
    MOUSE_OVER("lt"),
    PREVIEW_SIZE("ts"),
    PREVIEW_ROW("tr"),
    COMMENTS_SORT("cs"),
    COMMENTS_VOTES("sc"),
    TAGS_SORT("to"),
    SHOW_GALLERY_INDEX("pn"),
    HAH_CLIENT_IP_PORT("hp"),
    HAH_CLIENT_PASSKEY("hk"),
    ENABLE_TAG_FLAGGING("tf"),
    ALWAYS_ORIGINAL("oi"),
    MULTI_PAGE("qb"),
    MULTI_PAGE_STYLE("ms"),
    MULTI_PAGE_THUMB("mt"),
    ;

    companion object {
        fun fromCode(code: String): UConfigKey? = entries.firstOrNull { it.code == code }
    }
}

/**
 * Parsed `uconfig` cookie field. Unknown codes are preserved so read-modify-write
 * round trips stay lossless; [values] keeps the original cookie order.
 */
data class UConfig(val values: Map<String, String> = emptyMap()) {
    operator fun get(key: UConfigKey): String? = values[key.code]

    fun get(code: String): String? = values[code]

    fun with(key: UConfigKey, value: String): UConfig = with(key.code, value)

    fun with(code: String, value: String): UConfig {
        val updated = LinkedHashMap(values)
        updated[code] = value
        return UConfig(updated)
    }

    fun serialize(): String = values.entries.joinToString("-") { (code, value) -> "${code}_$value" }

    companion object {
        val EMPTY = UConfig()

        fun parse(raw: String?): UConfig {
            if (raw.isNullOrBlank()) return EMPTY
            val parsed = LinkedHashMap<String, String>()
            for (segment in raw.split('-')) {
                val separator = segment.indexOf('_')
                if (separator <= 0) continue
                parsed[segment.substring(0, separator)] = segment.substring(separator + 1)
            }
            return UConfig(parsed)
        }
    }
}
