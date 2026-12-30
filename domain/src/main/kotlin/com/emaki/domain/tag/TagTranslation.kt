package com.emaki.domain.tag

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** A single tag/namespace translation lookup backed by the bundled tag-translation database. */
interface TagTranslations {
    /** Returns the localized tag name (e.g. `female` + `glasses` -> `眼镜`) when known. */
    fun translateTag(namespace: String, tag: String): String?

    /** Returns the localized namespace name (e.g. `female` -> `女性`) when known. */
    fun translateNamespace(namespace: String): String?
}

object EmptyTagTranslations : TagTranslations {
    override fun translateTag(namespace: String, tag: String): String? = null

    override fun translateNamespace(namespace: String): String? = null
}

interface TagTranslationRepository {
    val translations: Flow<TagTranslations>
}

object EmptyTagTranslationRepository : TagTranslationRepository {
    override val translations: Flow<TagTranslations> = MutableStateFlow(EmptyTagTranslations)
}
