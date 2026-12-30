package com.emaki.data.tag

import android.content.Context
import com.emaki.domain.tag.TagTranslationRepository
import com.emaki.domain.tag.TagTranslations
import com.emaki.domain.tag.EmptyTagTranslations
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Loads the bundled EhTagTranslation database off the main thread and exposes it reactively. */
class TagTranslationRepositoryImpl(
    context: Context,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : TagTranslationRepository {
    private val appContext = context.applicationContext
    private val _translations = MutableStateFlow<TagTranslations>(EmptyTagTranslations)
    override val translations: StateFlow<TagTranslations> = _translations.asStateFlow()

    init {
        scope.launch(ioDispatcher) {
            val loaded = runCatching {
                appContext.assets.open(TagTranslationDatabase.ASSET_NAME).use { input ->
                    TagTranslationDatabase.parse(input.readBytes())
                }
            }.getOrNull()
            if (loaded != null) _translations.value = loaded
        }
    }
}
