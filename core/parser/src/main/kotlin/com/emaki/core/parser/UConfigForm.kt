package com.emaki.core.parser

/**
 * Builds the urlencoded `uconfig.php` form payload from a parsed page so a single setting
 * (for example a favorite folder name) can be changed without resetting other user options.
 */
object UConfigForm {
    fun build(page: UConfigPage, overrides: Map<String, String> = emptyMap()): List<Pair<String, String>> {
        val pairs = ArrayList<Pair<String, String>>()
        val overridden = HashSet<String>()
        for (field in page.fields) {
            val override = overrides[field.name]
            if (override != null) {
                pairs += field.name to override
                overridden += field.name
                continue
            }
            when (field.type) {
                UConfigFieldType.RADIO, UConfigFieldType.SELECT -> {
                    field.value?.let { pairs += field.name to it }
                }
                UConfigFieldType.CHECKBOX -> {
                    if (field.checked == true) {
                        pairs += field.name to (field.value?.takeIf { it.isNotEmpty() } ?: "on")
                    }
                }
                UConfigFieldType.TEXT, UConfigFieldType.TEXTAREA -> {
                    pairs += field.name to (field.value ?: "")
                }
            }
        }
        for ((name, value) in overrides) {
            if (name !in overridden) pairs += name to value
        }
        if (pairs.none { it.first == "apply" }) pairs += "apply" to "Apply"
        return pairs
    }
}
