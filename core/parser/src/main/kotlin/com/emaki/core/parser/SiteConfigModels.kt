package com.emaki.core.parser

enum class UConfigFieldType {
    RADIO,
    CHECKBOX,
    SELECT,
    TEXT,
    TEXTAREA,
}

data class UConfigOption(
    val value: String,
    val label: String,
    val selected: Boolean = false,
    val disabled: Boolean = false,
)

data class UConfigField(
    val name: String,
    val type: UConfigFieldType,
    val value: String? = null,
    val checked: Boolean? = null,
    val label: String? = null,
    val options: List<UConfigOption> = emptyList(),
)

data class UConfigItem(
    val prompt: String? = null,
    val fields: List<UConfigField> = emptyList(),
)

data class UConfigSection(
    val title: String,
    val anchor: String? = null,
    val items: List<UConfigItem> = emptyList(),
)

data class UConfigPage(val sections: List<UConfigSection>) {
    val fields: List<UConfigField>
        get() = sections.flatMap { it.items }.flatMap { it.fields }

    fun field(name: String): UConfigField? = fields.firstOrNull { it.name == name }

    fun value(name: String): String? = field(name)?.value

    /** Favorite folder names from `favorite_0..favorite_9` inputs, keyed by folder index. */
    fun favoriteFolderNames(): Map<Int, String> =
        (0..9).mapNotNull { index ->
            value("favorite_$index")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { index to it }
        }.toMap()
}

data class TagSetOption(
    val id: Int,
    val name: String,
    val selected: Boolean = false,
)

data class UserTagDto(
    val id: Long,
    val name: String,
    val namespace: String? = null,
    val tag: String,
    val watched: Boolean = false,
    val hidden: Boolean = false,
    val weight: Int = 0,
    val color: String? = null,
)

data class UserTagsPage(
    val tagSets: List<TagSetOption> = emptyList(),
    val selectedTagSet: Int? = null,
    val tagSetEnabled: Boolean = false,
    val tagSetColor: String? = null,
    val tags: List<UserTagDto> = emptyList(),
    val apiUid: Long? = null,
    val apiKey: String? = null,
)
