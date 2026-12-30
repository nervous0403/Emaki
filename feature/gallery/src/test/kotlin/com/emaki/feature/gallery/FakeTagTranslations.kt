package com.emaki.feature.gallery

import com.emaki.domain.tag.TagTranslationRepository
import com.emaki.domain.tag.TagTranslations
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal object FakeTagTranslations : TagTranslations {
    private val namespaces = mapOf(
        "female" to "女性",
        "language" to "语言",
        "other" to "其他",
    )
    private val tags = mapOf(
        ("female" to "glasses") to "眼镜",
        ("female" to "halo") to "光环",
        ("language" to "chinese") to "汉语",
        ("other" to "full color") to "全彩",
    )

    override fun translateTag(namespace: String, tag: String): String? = tags[namespace to tag]

    override fun translateNamespace(namespace: String): String? = namespaces[namespace]
}

internal class FakeTagTranslationRepository(
    private val value: TagTranslations = FakeTagTranslations,
) : TagTranslationRepository {
    override val translations: Flow<TagTranslations> = MutableStateFlow(value)
}
