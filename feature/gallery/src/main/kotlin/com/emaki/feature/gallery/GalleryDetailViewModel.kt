package com.emaki.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.download.ArchiveDownloadController
import com.emaki.domain.download.ArchiveDownloadRequest
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.gallery.ArchiveInfo
import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.GalleryTorrent
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoritesRepository
import com.emaki.domain.library.SubscriptionsRepository
import com.emaki.domain.library.UploaderBlockRepository
import com.emaki.domain.settings.EmptySettingsRepository
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslationRepository
import com.emaki.domain.tag.TagTranslationRepository
import com.emaki.domain.tag.TagTranslations
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GalleryDetailViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
    private val downloadRepository: DownloadRepository,
    private val downloadController: DownloadController,
    private val archiveDownloadController: ArchiveDownloadController,
    private val favoritesRepository: FavoritesRepository,
    private val accountRepository: AccountRepository,
    private val uploaderBlockRepository: UploaderBlockRepository,
    private val bookmarksRepository: BookmarksRepository,
    private val subscriptionsRepository: SubscriptionsRepository,
    private val tagTranslationRepository: TagTranslationRepository = EmptyTagTranslationRepository,
    private val clock: Clock = SystemClock,
    settingsRepository: SettingsRepository = EmptySettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GalleryDetailUiState())
    val uiState: StateFlow<GalleryDetailUiState> = _uiState.asStateFlow()

    val tagTranslations: Flow<TagTranslations> = tagTranslationRepository.translations

    val tagDisplayMode: Flow<TagDisplayMode> = settingsRepository.appearance
        .map { it.tagDisplayMode }
        .distinctUntilChanged()

    val favoriteFolders: StateFlow<List<FavoriteFolder>> = favoritesRepository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val downloadLabels: StateFlow<List<DownloadLabel>> = downloadRepository.observeLabels()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var loadJob: Job? = null
    private var localFavoriteJob: Job? = null
    private var torrentsJob: Job? = null
    private var archiveJob: Job? = null
    private var archiveActionJob: Job? = null
    private var bookmarkedGids: Set<Long> = emptySet()
    private var previousArchiveStatuses: Map<String, ArchiveDownloadStatus> = emptyMap()

    init {
        viewModelScope.launch {
            archiveDownloadController.tasks.collect { tasks ->
                onArchiveTasksChanged(tasks)
            }
        }
        viewModelScope.launch {
            bookmarksRepository.observeAll().collect { bookmarks ->
                // The detail button mirrors the page-1 bookmark; other page bookmarks stay untouched.
                bookmarkedGids = bookmarks.filter { it.page == 1 }.mapTo(HashSet()) { it.gid }
                _uiState.update { it.copy(bookmarked = it.gid in bookmarkedGids) }
            }
        }
    }

    /** Shows a cached detail immediately when available, then refreshes it from the network. */
    fun load(gid: Long, token: String) {
        val current = _uiState.value
        if (current.gid == gid && current.token == token) {
            val signedIn = accountRepository.isSignedIn()
            if (current.status is GalleryDetailStatus.Content) {
                if (current.signedIn != signedIn) {
                    _uiState.update { it.copy(signedIn = signedIn) }
                }
                return
            }
            if (loadJob?.isActive == true) return
        }
        loadJob?.cancel()
        archiveActionJob?.cancel()
        val existingArchiveTasks = archiveDownloadController.tasks.value.filter { it.gid == gid }
        previousArchiveStatuses = existingArchiveTasks.associate { it.id to it.status }
        _uiState.value = GalleryDetailUiState(
            gid = gid,
            token = token,
            signedIn = accountRepository.isSignedIn(),
            bookmarked = gid in bookmarkedGids,
            archiveTasks = existingArchiveTasks,
        )
        localFavoriteJob?.cancel()
        localFavoriteJob = viewModelScope.launch {
            favoritesRepository.observeLocalFavorite(gid).collect { name ->
                _uiState.update { state ->
                    if (state.gid == gid && state.token == token) {
                        state.copy(localFavoriteName = name)
                    } else {
                        state
                    }
                }
            }
        }
        loadJob = viewModelScope.launch {
            val cached = (galleryRepository.cachedDetail(gid) as? AppResult.Success)?.value
            if (cached != null && isCurrent(gid, token)) {
                _uiState.update { state ->
                    if (state.gid == gid && state.token == token) {
                        state.copy(status = GalleryDetailStatus.Content(cached, isCached = true))
                    } else {
                        state
                    }
                }
            }
            when (val result = galleryRepository.getDetail(gid, token, forceRefresh = true)) {
                is AppResult.Success -> if (isCurrent(gid, token)) {
                    _uiState.update { state ->
                        if (state.gid == gid && state.token == token) {
                            state.copy(
                                status = GalleryDetailStatus.Content(result.value),
                                isRefreshing = false,
                                refreshError = null,
                            )
                        } else {
                            state
                        }
                    }
                }
                is AppResult.Failure -> if (isCurrent(gid, token)) {
                    _uiState.update { state ->
                        if (state.gid != gid || state.token != token) return@update state
                        when (state.status) {
                            is GalleryDetailStatus.Content -> state.copy(
                                refreshError = result.error,
                                isRefreshing = false,
                            )
                            else -> state.copy(
                                status = GalleryDetailStatus.Error(result.error),
                                isRefreshing = false,
                                refreshError = null,
                            )
                        }
                    }
                }
            }
        }
    }

    fun refresh() {
        val state = _uiState.value
        if (state.gid <= 0 || state.token.isEmpty()) return
        loadJob?.cancel()
        _uiState.update { it.copy(isRefreshing = true, refreshError = null) }
        loadJob = viewModelScope.launch {
            when (val result = galleryRepository.getDetail(state.gid, state.token, forceRefresh = true)) {
                is AppResult.Success -> if (isCurrent(state.gid, state.token)) {
                    _uiState.update { current ->
                        if (current.gid == state.gid && current.token == state.token) {
                            current.copy(
                                status = GalleryDetailStatus.Content(result.value),
                                isRefreshing = false,
                                refreshError = null,
                            )
                        } else {
                            current
                        }
                    }
                }
                is AppResult.Failure -> if (isCurrent(state.gid, state.token)) {
                    _uiState.update { current ->
                        if (current.gid != state.gid || current.token != state.token) return@update current
                        val nextStatus = when (val status = current.status) {
                            is GalleryDetailStatus.Content -> status
                            else -> GalleryDetailStatus.Error(result.error)
                        }
                        current.copy(
                            status = nextStatus,
                            isRefreshing = false,
                            refreshError = if (nextStatus is GalleryDetailStatus.Content) result.error else null,
                        )
                    }
                }
            }
        }
    }

    fun updateDetail(detail: GalleryDetail) {
        val state = _uiState.value
        if (state.gid != detail.gid) return
        _uiState.update {
            it.copy(
                status = GalleryDetailStatus.Content(detail),
                refreshError = null,
            )
        }
    }

    fun openMore() {
        _uiState.update { it.copy(overlay = DetailOverlay.MORE, overlayError = null) }
    }

    fun openCover() {
        _uiState.update { it.copy(overlay = DetailOverlay.COVER, overlayError = null) }
    }

    fun requestFavorite() {
        val signedIn = accountRepository.isSignedIn()
        _uiState.update {
            it.copy(
                signedIn = signedIn,
                overlay = if (signedIn) DetailOverlay.FAVORITE_FOLDERS else DetailOverlay.LOGIN_REQUIRED,
                overlayError = null,
            )
        }
    }

    /** Long-press shortcut on the favorite button: confirm before removing an existing favorite. */
    fun requestUnfavorite() {
        val detail = currentDetail() ?: return
        val favorited = detail.isFavorited || _uiState.value.localFavoriteName != null
        if (!favorited) return
        val signedIn = accountRepository.isSignedIn()
        _uiState.update {
            it.copy(
                signedIn = signedIn,
                overlay = if (signedIn) {
                    DetailOverlay.UNFAVORITE_CONFIRM
                } else {
                    DetailOverlay.LOGIN_REQUIRED
                },
                overlayError = null,
            )
        }
    }

    fun removeFavorite() {
        val detail = currentDetail() ?: return
        val state = _uiState.value
        val localFavoriteName = state.localFavoriteName
        if ((!detail.isFavorited && localFavoriteName == null) || state.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, overlayError = null) }
        viewModelScope.launch {
            if (!detail.isFavorited && localFavoriteName != null) {
                val result = favoritesRepository.removeLocalFavorite(detail.gid)
                if (!isCurrent(detail.gid, detail.token)) return@launch
                when (result) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(
                            localFavoriteName = null,
                            isSubmitting = false,
                            overlay = null,
                            overlayError = null,
                            actionMessage = DetailActionMessage.Unfavorited,
                        )
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(isSubmitting = false, overlayError = result.error)
                    }
                }
                return@launch
            }
            val result = favoritesRepository.removeFavorite(detail.gid, detail.token)
            if (!isCurrent(detail.gid, detail.token)) return@launch
            when (result) {
                is AppResult.Success -> {
                    val updated = detail.copy(
                        isFavorited = false,
                        favoriteName = null,
                        favoriteCount = detail.favoriteCount?.let { (it - 1).coerceAtLeast(0) },
                    )
                    galleryRepository.updateCachedDetail(updated)
                    _uiState.update {
                        it.copy(
                            status = GalleryDetailStatus.Content(updated),
                            isSubmitting = false,
                            overlay = null,
                            overlayError = null,
                            actionMessage = DetailActionMessage.Unfavorited,
                        )
                    }
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, overlayError = result.error)
                }
            }
        }
    }

    fun requestRating() {
        val signedIn = accountRepository.isSignedIn()
        _uiState.update {
            it.copy(
                signedIn = signedIn,
                overlay = if (signedIn) DetailOverlay.RATING else DetailOverlay.LOGIN_REQUIRED,
                overlayError = null,
            )
        }
    }

    fun requestBlockConfirm() {
        val detail = currentDetail() ?: return
        if (detail.uploader.isNullOrBlank()) return
        _uiState.update { it.copy(overlay = DetailOverlay.BLOCK_CONFIRM, overlayError = null) }
    }

    fun requestTorrents() {
        _uiState.update { it.copy(overlay = DetailOverlay.TORRENTS, overlayError = null) }
        if (_uiState.value.torrentsState is DetailRemoteState.Content) return
        loadTorrents()
    }

    fun retryTorrents() = loadTorrents()

    fun requestArchive() {
        _uiState.update { it.copy(overlay = DetailOverlay.ARCHIVE, overlayError = null) }
        if (_uiState.value.archiveState is DetailRemoteState.Content) return
        loadArchive()
    }

    fun retryArchive() = loadArchive()

    fun dismissOverlay() {
        _uiState.update {
            it.copy(overlay = null, tagTarget = null, overlayError = null, isSubmitting = false)
        }
    }

    fun requestTagDialog(namespace: String, tag: String) {
        val cleanTag = tag.trim()
        if (cleanTag.isEmpty()) return
        _uiState.update {
            it.copy(
                overlay = DetailOverlay.TAG,
                tagTarget = TagDialogTarget(namespace = namespace.trim(), tag = cleanTag),
                overlayError = null,
            )
        }
    }

    fun notifyTagCopied() {
        _uiState.update {
            it.copy(
                overlay = null,
                tagTarget = null,
                overlayError = null,
                actionMessage = DetailActionMessage.TagCopied,
            )
        }
    }

    fun watchTag(fullTag: String) {
        val cleanTag = fullTag.trim()
        if (cleanTag.isEmpty() || _uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, overlayError = null) }
        viewModelScope.launch {
            when (val result = subscriptionsRepository.addWatchedTag(cleanTag)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        overlay = null,
                        tagTarget = null,
                        overlayError = null,
                        actionMessage = DetailActionMessage.TagWatched,
                    )
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, overlayError = result.error)
                }
            }
        }
    }

    fun dismissActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    fun notifyLinkCopied() {
        _uiState.update {
            it.copy(
                overlay = null,
                overlayError = null,
                actionMessage = DetailActionMessage.LinkCopied,
            )
        }
    }

    fun notifyTitleCopied(japanese: Boolean) {
        _uiState.update {
            it.copy(
                overlay = null,
                overlayError = null,
                actionMessage = if (japanese) {
                    DetailActionMessage.JapaneseTitleCopied
                } else {
                    DetailActionMessage.EnglishTitleCopied
                },
            )
        }
    }

    fun notifyTorrentLinkCopied() {
        _uiState.update { it.copy(actionMessage = DetailActionMessage.LinkCopied) }
    }

    fun consumeBlockedUploaderEvent() {
        _uiState.update { it.copy(blockedUploaderEvent = null) }
    }

    fun enqueueDownload() {
        val detail = currentDetail() ?: return
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, actionMessage = null) }
        viewModelScope.launch {
            val result = downloadRepository.enqueue(
                DownloadRequest(
                    gid = detail.gid,
                    token = detail.token,
                    title = detail.title,
                    titleJpn = detail.titleJpn,
                    category = detail.category,
                    uploader = detail.uploader,
                    postedAt = detail.postedAt,
                    thumbUrl = detail.thumbUrl,
                    pageCount = detail.pageCount ?: 0,
                    tags = detail.simpleTags,
                ),
            )
            if (!isCurrent(detail.gid, detail.token)) return@launch
            if (result is AppResult.Success && !result.value.alreadyQueued) {
                downloadController.start()
            }
            val message = when (result) {
                is AppResult.Success -> if (result.value.alreadyQueued) {
                    DetailActionMessage.AlreadyQueued(result.value.taskId)
                } else {
                    DetailActionMessage.Enqueued(result.value.taskId)
                }
                is AppResult.Failure -> DetailActionMessage.Error(result.error)
            }
            _uiState.update { it.copy(isSubmitting = false, actionMessage = message) }
        }
    }

    fun addFavorite(folderIndex: Int, folderName: String) {
        val detail = currentDetail() ?: return
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, overlayError = null) }
        viewModelScope.launch {
            if (FavoriteFolderRules.isLocalKey(folderIndex)) {
                val result = favoritesRepository.addLocalFavorite(
                    gid = detail.gid,
                    token = detail.token,
                    folderIndex = folderIndex,
                    summary = detail.toFavoriteSummary(),
                )
                if (!isCurrent(detail.gid, detail.token)) return@launch
                when (result) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(
                            localFavoriteName = folderName,
                            isSubmitting = false,
                            overlay = null,
                            overlayError = null,
                            actionMessage = DetailActionMessage.Favorited(folderName),
                        )
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(isSubmitting = false, overlayError = result.error)
                    }
                }
                return@launch
            }
            val result = favoritesRepository.addFavorite(
                gid = detail.gid,
                token = detail.token,
                folderIndex = folderIndex,
                summary = detail.toFavoriteSummary(),
            )
            if (!isCurrent(detail.gid, detail.token)) return@launch
            when (result) {
                is AppResult.Success -> {
                    val updated = detail.copy(
                        isFavorited = true,
                        favoriteName = folderName,
                        favoriteCount = if (detail.isFavorited) {
                            detail.favoriteCount
                        } else {
                            detail.favoriteCount?.plus(1)
                        },
                    )
                    galleryRepository.updateCachedDetail(updated)
                    _uiState.update {
                        it.copy(
                            status = GalleryDetailStatus.Content(updated),
                            isSubmitting = false,
                            overlay = null,
                            overlayError = null,
                            actionMessage = DetailActionMessage.Favorited(folderName),
                        )
                    }
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, overlayError = result.error)
                }
            }
        }
    }

    fun submitRating(stars: Int) {
        val detail = currentDetail() ?: return
        if (stars !in 1..5 || _uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, overlayError = null) }
        viewModelScope.launch {
            val result = galleryRepository.rateGallery(detail.gid, detail.token, stars * 2)
            if (!isCurrent(detail.gid, detail.token)) return@launch
            when (result) {
                is AppResult.Success -> {
                    val updated = detail.copy(
                        rating = result.value.rating,
                        ratingCount = result.value.ratingCount,
                    )
                    galleryRepository.updateCachedDetail(updated)
                    _uiState.update {
                        it.copy(
                            status = GalleryDetailStatus.Content(updated),
                            isSubmitting = false,
                            overlay = null,
                            overlayError = null,
                            actionMessage = DetailActionMessage.Rated,
                        )
                    }
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, overlayError = result.error)
                }
            }
        }
    }

    fun confirmBlockUploader() {
        val detail = currentDetail() ?: return
        val uploader = detail.uploader?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, overlayError = null) }
        viewModelScope.launch {
            val result = uploaderBlockRepository.block(uploader)
            if (!isCurrent(detail.gid, detail.token)) return@launch
            when (result) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        overlay = null,
                        overlayError = null,
                        actionMessage = DetailActionMessage.Blocked(uploader),
                        blockedUploaderEvent = uploader,
                    )
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, overlayError = result.error)
                }
            }
        }
    }

    fun toggleBookmark() {
        val detail = currentDetail() ?: return
        if (_uiState.value.isSubmitting) return
        val removing = _uiState.value.bookmarked
        _uiState.update { it.copy(isSubmitting = true, actionMessage = null) }
        viewModelScope.launch {
            val result: AppResult<*> = if (removing) {
                bookmarksRepository.remove(detail.gid, 1)
            } else {
                val now = clock.nowEpochMillis()
                bookmarksRepository.save(
                    Bookmark(
                        gid = detail.gid,
                        token = detail.token,
                        title = detail.title,
                        titleJpn = detail.titleJpn,
                        category = detail.category,
                        uploader = detail.uploader,
                        postedAt = detail.postedAt,
                        thumbUrl = detail.thumbUrl,
                        rating = detail.rating,
                        language = detail.language,
                        page = 1,
                        note = null,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
            if (!isCurrent(detail.gid, detail.token)) return@launch
            val message = when {
                result is AppResult.Failure -> DetailActionMessage.Error(result.error)
                removing -> DetailActionMessage.BookmarkRemoved
                else -> DetailActionMessage.Bookmarked
            }
            _uiState.update { state ->
                state.copy(
                    isSubmitting = false,
                    bookmarked = if (result is AppResult.Success) !removing else state.bookmarked,
                    overlay = if (state.overlay == DetailOverlay.MORE) null else state.overlay,
                    actionMessage = message,
                )
            }
        }
    }

    fun confirmArchive(option: ArchiveOption, label: DownloadLabel) {
        val state = _uiState.value
        val gid = state.gid
        val token = state.token
        val detail = currentDetail() ?: return
        if (option.key.isBlank() || !option.enabled || state.isSubmitting) return
        archiveActionJob?.cancel()
        _uiState.update { it.copy(isSubmitting = true, overlayError = null) }
        archiveActionJob = viewModelScope.launch {
            val request = ArchiveDownloadRequest(
                gid = gid,
                token = token,
                title = detail.title,
                optionKey = option.key,
                optionLabel = option.label,
                optionKind = option.kind,
                optionSize = option.size,
                optionCost = option.cost,
                labelId = label.id,
                labelName = label.name,
            )
            when (val result = archiveDownloadController.start(request)) {
                is AppResult.Success -> {
                    if (!isCurrent(gid, token)) return@launch
                    val started = result.value
                    val message = if (started.alreadyActive) {
                        DetailActionMessage.ArchiveAlreadyActive(option.label)
                    } else {
                        DetailActionMessage.ArchiveStarted(option.label, label.name)
                    }
                    _uiState.update {
                        if (it.gid != gid || it.token != token) {
                            it
                        } else {
                            it.copy(
                                isSubmitting = false,
                                overlay = null,
                                overlayError = null,
                                actionMessage = message,
                            )
                        }
                    }
                }
                is AppResult.Failure -> {
                    if (!isCurrent(gid, token)) return@launch
                    val alreadyImported = (result.error as? AppError.Storage)?.detail ==
                        DownloadErrors.ARCHIVE_ALREADY_IMPORTED
                    _uiState.update {
                        if (it.gid != gid || it.token != token) {
                            it
                        } else if (alreadyImported) {
                            it.copy(
                                isSubmitting = false,
                                overlay = null,
                                overlayError = null,
                                actionMessage = DetailActionMessage.ArchiveAlreadyImported,
                            )
                        } else {
                            it.copy(isSubmitting = false, overlayError = result.error)
                        }
                    }
                }
            }
        }
    }

    fun cancelArchiveTask(taskId: String) {
        viewModelScope.launch {
            when (val result = archiveDownloadController.cancel(taskId)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(actionMessage = DetailActionMessage.ArchiveTaskCanceled(result.value.optionLabel))
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(actionMessage = DetailActionMessage.Error(result.error))
                }
            }
        }
    }

    fun retryArchiveTask(taskId: String) {
        viewModelScope.launch {
            when (val result = archiveDownloadController.retry(taskId)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(actionMessage = DetailActionMessage.ArchiveTaskRetried)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(actionMessage = DetailActionMessage.Error(result.error))
                }
            }
        }
    }

    fun dismissArchiveTask(taskId: String) {
        archiveDownloadController.dismiss(taskId)
    }

    fun notifyTorrentLinkRejected() {
        _uiState.update { it.copy(actionMessage = DetailActionMessage.TorrentLinkRejected) }
    }

    fun notifyTorrentOpenFailed() {
        _uiState.update { it.copy(actionMessage = DetailActionMessage.TorrentOpenFailed) }
    }

    private fun onArchiveTasksChanged(tasks: List<ArchiveDownloadTask>) {
        val currentGid = _uiState.value.gid
        val relevant = tasks.filter { it.gid == currentGid }.sortedBy { it.createdAt }
        val transitions = relevant.filter { task ->
            val previous = previousArchiveStatuses[task.id]
            previous != null && previous != task.status
        }
        previousArchiveStatuses = relevant.associate { it.id to it.status }
        val transitionMessage = when {
            transitions.any { it.status == ArchiveDownloadStatus.COMPLETED } -> {
                val task = transitions.last { it.status == ArchiveDownloadStatus.COMPLETED }
                DetailActionMessage.ArchiveCompleted(task.title)
            }
            transitions.any { it.status == ArchiveDownloadStatus.FAILED } -> {
                val task = transitions.last { it.status == ArchiveDownloadStatus.FAILED }
                DetailActionMessage.ArchiveFailed(task.errorCode ?: DownloadErrors.ARCHIVE_DOWNLOAD_FAILED)
            }
            else -> null
        }
        _uiState.update { state ->
            if (state.gid != currentGid) {
                state
            } else {
                state.copy(
                    archiveTasks = relevant,
                    actionMessage = transitionMessage ?: state.actionMessage,
                )
            }
        }
    }

    private fun loadTorrents() {
        val state = _uiState.value
        val gid = state.gid
        val token = state.token
        if (gid <= 0 || token.isEmpty()) return
        torrentsJob?.cancel()
        _uiState.update { it.copy(torrentsState = DetailRemoteState.Loading) }
        torrentsJob = viewModelScope.launch {
            val result = galleryRepository.getTorrents(gid, token)
            if (!isCurrent(gid, token)) return@launch
            val next = when (result) {
                is AppResult.Success -> DetailRemoteState.Content(result.value)
                is AppResult.Failure -> DetailRemoteState.Error(result.error)
            }
            _uiState.update { if (it.gid == gid && it.token == token) it.copy(torrentsState = next) else it }
        }
    }

    private fun loadArchive() {
        val state = _uiState.value
        val gid = state.gid
        val token = state.token
        if (gid <= 0 || token.isEmpty()) return
        archiveJob?.cancel()
        _uiState.update { it.copy(archiveState = DetailRemoteState.Loading) }
        archiveJob = viewModelScope.launch {
            val result = galleryRepository.getArchiveInfo(gid, token)
            if (!isCurrent(gid, token)) return@launch
            val next = when (result) {
                is AppResult.Success -> DetailRemoteState.Content(result.value)
                is AppResult.Failure -> DetailRemoteState.Error(result.error)
            }
            _uiState.update { if (it.gid == gid && it.token == token) it.copy(archiveState = next) else it }
        }
    }

    private fun currentDetail(): GalleryDetail? =
        (_uiState.value.status as? GalleryDetailStatus.Content)?.detail

    private fun GalleryDetail.toFavoriteSummary(): GallerySummary = GallerySummary(
        gid = gid,
        token = token,
        title = title,
        category = category,
        uploader = uploader,
        postedAt = postedAt,
        pageCount = pageCount,
        rating = rating,
        thumbUrl = thumbUrl,
        tags = simpleTags,
    )

    private fun isCurrent(gid: Long, token: String): Boolean {
        val state = _uiState.value
        return state.gid == gid && state.token == token
    }
}
