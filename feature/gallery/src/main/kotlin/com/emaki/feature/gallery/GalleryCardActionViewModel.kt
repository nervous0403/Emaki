package com.emaki.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.FavoritesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface GalleryCardMenuMessage {
    data object Enqueued : GalleryCardMenuMessage
    data object AlreadyQueued : GalleryCardMenuMessage
    data object Favorited : GalleryCardMenuMessage
    data class Failed(val error: AppError) : GalleryCardMenuMessage
}

/** Handles download and quick-favorite side effects triggered from gallery card long-press menus. */
@HiltViewModel
class GalleryCardActionViewModel @Inject constructor(
    private val downloadRepository: DownloadRepository,
    private val downloadController: DownloadController,
    private val favoritesRepository: FavoritesRepository,
    private val accountRepository: AccountRepository,
) : ViewModel() {
    private val _message = MutableStateFlow<GalleryCardMenuMessage?>(null)
    val message: StateFlow<GalleryCardMenuMessage?> = _message.asStateFlow()

    fun download(summary: GallerySummary) {
        viewModelScope.launch {
            val result = downloadRepository.enqueue(
                DownloadRequest(
                    gid = summary.gid,
                    token = summary.token,
                    title = summary.title,
                    category = summary.category,
                    uploader = summary.uploader,
                    postedAt = summary.postedAt,
                    thumbUrl = summary.thumbUrl,
                    pageCount = summary.pageCount ?: 0,
                    tags = summary.tags,
                ),
            )
            _message.value = when (result) {
                is AppResult.Success -> if (result.value.alreadyQueued) {
                    GalleryCardMenuMessage.AlreadyQueued
                } else {
                    downloadController.start()
                    GalleryCardMenuMessage.Enqueued
                }
                is AppResult.Failure -> GalleryCardMenuMessage.Failed(result.error)
            }
        }
    }

    /** Returns false when signed out so callers can route to login instead of favoriting. */
    fun favorite(summary: GallerySummary): Boolean {
        if (!accountRepository.isSignedIn()) return false
        viewModelScope.launch {
            val result = favoritesRepository.addFavorite(
                gid = summary.gid,
                token = summary.token,
                folderIndex = 0,
                summary = summary,
            )
            _message.value = when (result) {
                is AppResult.Success -> GalleryCardMenuMessage.Favorited
                is AppResult.Failure -> GalleryCardMenuMessage.Failed(result.error)
            }
        }
        return true
    }

    fun dismissMessage() {
        _message.value = null
    }
}
