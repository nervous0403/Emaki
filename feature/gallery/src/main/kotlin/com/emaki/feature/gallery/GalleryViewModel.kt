package com.emaki.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.emaki.domain.gallery.EmptyGalleryMarkerRepository
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryMarkerRepository
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.settings.EmptySettingsRepository
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslationRepository
import com.emaki.domain.tag.TagTranslationRepository
import com.emaki.domain.tag.TagTranslations
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

private data class GalleryPagingRequest(
    val channel: GalleryChannel,
    val initialPage: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GalleryViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
    tagTranslationRepository: TagTranslationRepository = EmptyTagTranslationRepository,
    markerRepository: GalleryMarkerRepository = EmptyGalleryMarkerRepository,
    settingsRepository: SettingsRepository = EmptySettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    val tagTranslations: Flow<TagTranslations> = tagTranslationRepository.translations

    val tagDisplayMode: Flow<TagDisplayMode> = settingsRepository.appearance
        .map { it.tagDisplayMode }
        .distinctUntilChanged()

    val cardMarkers: StateFlow<GalleryMarkers> = markerRepository.observeMarkers()
        .stateIn(viewModelScope, SharingStarted.Eagerly, GalleryMarkers())

    private val request = MutableStateFlow(GalleryPagingRequest(GalleryChannel.HOME, initialPage = 0))
    private var activeSource: GalleryPagingSource? = null
    private var activeChannel: GalleryChannel? = null

    val pagingData: Flow<PagingData<GallerySummary>> = request
        .flatMapLatest { current ->
            if (!current.channel.supportsPaging) {
                activeSource = null
                activeChannel = null
                flowOf(PagingData.empty())
            } else {
                Pager(
                    config = PagingConfig(
                        pageSize = PAGE_SIZE,
                        initialLoadSize = PAGE_SIZE,
                        prefetchDistance = PREFETCH_DISTANCE,
                        enablePlaceholders = false,
                    ),
                    pagingSourceFactory = {
                        GalleryPagingSource(
                            channel = current.channel,
                            initialPage = current.initialPage,
                            repository = galleryRepository,
                            onPageLoaded = { page -> onPageLoaded(current.channel, page) },
                            onLoadError = { onLoadError(current.channel) },
                        ).also { source ->
                            activeSource = source
                            activeChannel = current.channel
                        }
                    },
                ).flow
            }
        }
        .cachedIn(viewModelScope)

    fun selectChannel(channel: GalleryChannel) {
        if (_uiState.value.channel == channel) return
        _uiState.value = GalleryUiState(channel = channel)
        activeSource = null
        activeChannel = null
        request.value = GalleryPagingRequest(channel, initialPage = 0)
    }

    fun refresh() {
        val state = _uiState.value
        if (!state.channel.supportsPaging) return
        _uiState.update { it.copy(isRefreshing = true) }
        activeSource?.takeIf { activeChannel == state.channel }?.invalidate()
    }

    /** Jumps to the 1-based [page]; rejects non-positive and out-of-range pages. */
    fun jumpToPage(page: Int): Boolean {
        val state = _uiState.value
        if (!state.channel.supportsPaging || page < 1) return false
        val totalPages = state.totalPages
        if (totalPages != null && totalPages > 0 && page > totalPages) return false
        _uiState.update { it.copy(isRefreshing = false, initialLoadCompleted = false) }
        request.value = GalleryPagingRequest(state.channel, initialPage = page - 1)
        return true
    }

    private fun onPageLoaded(channel: GalleryChannel, page: GalleryListPage) {
        _uiState.update { state ->
            if (state.channel != channel) return@update state
            state.copy(
                isRefreshing = false,
                initialLoadCompleted = true,
                headerCount = page.resultCount?.takeIf { it.isNotBlank() } ?: state.headerCount,
                totalPages = page.pagination.totalPages?.takeIf { it > 0 } ?: state.totalPages,
            )
        }
    }

    private fun onLoadError(channel: GalleryChannel) {
        _uiState.update { state ->
            if (state.channel == channel) state.copy(isRefreshing = false) else state
        }
    }

    private companion object {
        const val PAGE_SIZE = 25
        const val PREFETCH_DISTANCE = 5
    }
}
