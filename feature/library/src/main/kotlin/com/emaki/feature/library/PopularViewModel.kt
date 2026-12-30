package com.emaki.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.gallery.GallerySummary
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@HiltViewModel
class PopularViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PopularUiState())
    val uiState: StateFlow<PopularUiState> = _uiState.asStateFlow()

    private var activeSource: PopularPagingSource? = null

    val pagingData: Flow<PagingData<GallerySummary>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = PAGE_SIZE,
            prefetchDistance = PREFETCH_DISTANCE,
            enablePlaceholders = false,
        ),
        pagingSourceFactory = {
            PopularPagingSource(
                repository = galleryRepository,
                onPageLoaded = ::onPageLoaded,
                onLoadError = { onLoadError() },
            ).also { source -> activeSource = source }
        },
    ).flow.cachedIn(viewModelScope)

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        activeSource?.invalidate()
    }

    private fun onPageLoaded(page: GalleryListPage) {
        _uiState.update { state ->
            state.copy(
                isRefreshing = false,
                initialLoadCompleted = true,
                headerCount = page.resultCount?.takeIf { it.isNotBlank() } ?: state.headerCount,
                totalPages = page.pagination.totalPages?.takeIf { it > 0 } ?: state.totalPages,
            )
        }
    }

    private fun onLoadError() {
        _uiState.update { it.copy(isRefreshing = false) }
    }

    companion object {
        const val PAGE_SIZE = 25
        const val PREFETCH_DISTANCE = 5
    }
}
