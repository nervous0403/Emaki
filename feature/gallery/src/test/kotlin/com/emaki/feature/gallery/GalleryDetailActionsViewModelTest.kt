package com.emaki.feature.gallery

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeArchiveDownloadController
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeDownloadController
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeUploaderBlockRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.download.DownloadEnqueueResult
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.gallery.ArchiveInfo
import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.ArchiveOptionKind
import com.emaki.domain.gallery.GalleryRating
import com.emaki.domain.gallery.GalleryTorrent
import com.emaki.domain.library.FavoriteFolder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class GalleryDetailActionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun downloadEnqueueBuildsRequestAndReportsDuplicateAndErrors() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            titleJpn = "JP title",
            pageCount = 24,
        )
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val downloads = FakeDownloadRepository()
        var calls = 0
        downloads.onEnqueue = {
            calls += 1
            AppResult.Success(DownloadEnqueueResult(taskId = 42L, alreadyQueued = calls > 1))
        }
        val controller = FakeDownloadController()
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            downloadRepository = downloads,
            downloadController = controller,
        )
        viewModel.load(1L, "tok1")
        advanceUntilIdle()

        viewModel.enqueueDownload()
        advanceUntilIdle()

        val request = downloads.requests.single()
        assertEquals(1L, request.gid)
        assertEquals("tok1", request.token)
        assertEquals("月下的图书馆", request.title)
        assertEquals("JP title", request.titleJpn)
        assertEquals(24, request.pageCount)
        assertEquals(
            listOf("female:glasses", "female:halo", "language:chinese", ":full color"),
            request.tags,
        )
        assertEquals(DetailActionMessage.Enqueued(42L), viewModel.uiState.value.actionMessage)
        assertFalse(viewModel.uiState.value.isSubmitting)
        assertEquals(1, controller.startCalls)

        viewModel.enqueueDownload()
        advanceUntilIdle()
        assertEquals(DetailActionMessage.AlreadyQueued(42L), viewModel.uiState.value.actionMessage)
        assertEquals(2, downloads.requests.size)
        assertEquals(1, controller.startCalls)

        downloads.onEnqueue = { AppResult.Failure(AppError.Timeout) }
        viewModel.enqueueDownload()
        advanceUntilIdle()
        assertEquals(DetailActionMessage.Error(AppError.Timeout), viewModel.uiState.value.actionMessage)
        assertFalse(viewModel.uiState.value.isSubmitting)
        assertEquals(1, controller.startCalls)
    }

    @Test
    fun favoriteGateSuccessUpdatesDetailAndFailureKeepsOverlay() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(isFavorited = false, favoriteCount = 1_204)
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val favorites = FakeFavoritesRepository()
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            favoritesRepository = favorites,
            accountRepository = account,
        )
        viewModel.load(1L, "tok1")
        advanceUntilIdle()

        viewModel.requestFavorite()
        assertEquals(DetailOverlay.LOGIN_REQUIRED, viewModel.uiState.value.overlay)
        assertFalse(viewModel.uiState.value.signedIn)
        assertTrue(favorites.addRequests.isEmpty())

        viewModel.dismissOverlay()
        account.signedIn = true
        viewModel.requestFavorite()
        assertEquals(DetailOverlay.FAVORITE_FOLDERS, viewModel.uiState.value.overlay)
        assertTrue(viewModel.uiState.value.signedIn)

        viewModel.addFavorite(3, "收藏夹 3")
        advanceUntilIdle()

        val saved = favorites.addRequests.single()
        assertEquals(1L, saved.gid)
        assertEquals("tok1", saved.token)
        assertEquals(3, saved.folderIndex)
        val content = viewModel.uiState.value.status as GalleryDetailStatus.Content
        assertTrue(content.detail.isFavorited)
        assertEquals("收藏夹 3", content.detail.favoriteName)
        assertEquals(1_205, content.detail.favoriteCount)
        assertNull(viewModel.uiState.value.overlay)
        assertEquals(DetailActionMessage.Favorited("收藏夹 3"), viewModel.uiState.value.actionMessage)
        val cachedFavorite = repo.cachedDetailUpdates.single()
        assertTrue(cachedFavorite.isFavorited)
        assertEquals("收藏夹 3", cachedFavorite.favoriteName)
        assertEquals(1_205, cachedFavorite.favoriteCount)

        favorites.onAddFavorite = { _, _, _, _ -> AppResult.Failure(AppError.AuthRequired(reason = "favorite")) }
        viewModel.requestFavorite()
        viewModel.addFavorite(0, "收藏夹 0")
        advanceUntilIdle()
        assertEquals(DetailOverlay.FAVORITE_FOLDERS, viewModel.uiState.value.overlay)
        assertEquals(AppError.AuthRequired(reason = "favorite"), viewModel.uiState.value.overlayError)
        assertFalse(viewModel.uiState.value.isSubmitting)
        assertEquals(1, repo.cachedDetailUpdates.size)
    }

    @Test
    fun unfavoriteLongPressConfirmsRemovesAndReportsFailure() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(
            isFavorited = true,
            favoriteName = "收藏夹 0",
            favoriteCount = 1_204,
        )
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val favorites = FakeFavoritesRepository()
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            favoritesRepository = favorites,
            accountRepository = account,
        )
        viewModel.load(1L, "tok1")
        advanceUntilIdle()

        viewModel.requestUnfavorite()
        assertEquals(DetailOverlay.LOGIN_REQUIRED, viewModel.uiState.value.overlay)

        viewModel.dismissOverlay()
        account.signedIn = true
        viewModel.requestUnfavorite()
        assertEquals(DetailOverlay.UNFAVORITE_CONFIRM, viewModel.uiState.value.overlay)
        assertTrue(favorites.removeRequests.isEmpty())

        viewModel.removeFavorite()
        advanceUntilIdle()

        assertEquals(
            listOf(FakeFavoritesRepository.RemoveRequest(1L, "tok1")),
            favorites.removeRequests,
        )
        val updated = (viewModel.uiState.value.status as GalleryDetailStatus.Content).detail
        assertFalse(updated.isFavorited)
        assertNull(updated.favoriteName)
        assertEquals(1_203, updated.favoriteCount)
        assertNull(viewModel.uiState.value.overlay)
        assertEquals(DetailActionMessage.Unfavorited, viewModel.uiState.value.actionMessage)
        assertFalse(repo.cachedDetailUpdates.single().isFavorited)

        viewModel.requestUnfavorite()
        assertNull(viewModel.uiState.value.overlay)

        val failingRepo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ ->
                AppResult.Success(detail.copy(isFavorited = true, favoriteCount = 1_204))
            }
        }
        val failingVm = createDetailViewModel(
            galleryRepository = failingRepo,
            favoritesRepository = favorites,
            accountRepository = account,
        )
        failingVm.load(1L, "tok1")
        advanceUntilIdle()
        favorites.onRemoveFavorite = { _, _ -> AppResult.Failure(AppError.Timeout) }
        failingVm.requestUnfavorite()
        failingVm.removeFavorite()
        advanceUntilIdle()
        assertEquals(DetailOverlay.UNFAVORITE_CONFIRM, failingVm.uiState.value.overlay)
        assertEquals(AppError.Timeout, failingVm.uiState.value.overlayError)
        assertTrue(
            (failingVm.uiState.value.status as GalleryDetailStatus.Content).detail.isFavorited,
        )
        assertFalse(failingVm.uiState.value.isSubmitting)
    }

    @Test
    fun ratingGateSuccessUpdatesRatingAndFailureKeepsOverlay() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(rating = 4.6, ratingCount = 128)
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
            onRate = { _, _, _ -> AppResult.Success(GalleryRating(rating = 4.9, ratingCount = 200)) }
        }
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = createDetailViewModel(galleryRepository = repo, accountRepository = account)
        viewModel.load(1L, "tok1")
        advanceUntilIdle()

        viewModel.requestRating()
        assertEquals(DetailOverlay.LOGIN_REQUIRED, viewModel.uiState.value.overlay)
        assertTrue(repo.rateRequests.isEmpty())

        viewModel.dismissOverlay()
        account.signedIn = true
        viewModel.requestRating()
        assertEquals(DetailOverlay.RATING, viewModel.uiState.value.overlay)

        viewModel.submitRating(4)
        advanceUntilIdle()

        assertEquals(Triple(1L, "tok1", 8), repo.rateRequests.single())
        val content = viewModel.uiState.value.status as GalleryDetailStatus.Content
        assertEquals(4.9, content.detail.rating!!, 0.0001)
        assertEquals(200, content.detail.ratingCount)
        assertNull(viewModel.uiState.value.overlay)
        assertEquals(DetailActionMessage.Rated, viewModel.uiState.value.actionMessage)
        val cachedRated = repo.cachedDetailUpdates.single()
        assertEquals(4.9, cachedRated.rating!!, 0.0001)
        assertEquals(200, cachedRated.ratingCount)

        repo.onRate = { _, _, _ -> AppResult.Failure(AppError.Parse(pageType = "rating")) }
        viewModel.requestRating()
        viewModel.submitRating(2)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.overlayError is AppError.Parse)
        assertEquals(DetailOverlay.RATING, viewModel.uiState.value.overlay)
        assertEquals(4.9, (viewModel.uiState.value.status as GalleryDetailStatus.Content).detail.rating!!, 0.0001)
        assertEquals(1, repo.cachedDetailUpdates.size)
    }

    @Test
    fun overlayOpenDismissAndLinkCopiedTransitions() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail()) }
        }
        val viewModel = createDetailViewModel(galleryRepository = repo)
        viewModel.load(1L, "tok1")
        advanceUntilIdle()

        viewModel.openMore()
        assertEquals(DetailOverlay.MORE, viewModel.uiState.value.overlay)
        viewModel.openCover()
        assertEquals(DetailOverlay.COVER, viewModel.uiState.value.overlay)
        viewModel.dismissOverlay()
        assertNull(viewModel.uiState.value.overlay)

        viewModel.notifyLinkCopied()
        assertEquals(DetailActionMessage.LinkCopied, viewModel.uiState.value.actionMessage)
        viewModel.dismissActionMessage()
        assertNull(viewModel.uiState.value.actionMessage)
    }

    @Test
    fun blockUploaderEmitsEventAndFailureKeepsConfirmDialog() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail(uploader = "@uploader1")) }
        }
        val blockRepo = FakeUploaderBlockRepository()
        val viewModel = createDetailViewModel(galleryRepository = repo, uploaderBlockRepository = blockRepo)
        viewModel.load(1L, "tok1")
        advanceUntilIdle()

        viewModel.requestBlockConfirm()
        assertEquals(DetailOverlay.BLOCK_CONFIRM, viewModel.uiState.value.overlay)
        viewModel.confirmBlockUploader()
        advanceUntilIdle()

        assertEquals("@uploader1", blockRepo.blockRequests.single())
        assertEquals(listOf("@uploader1"), blockRepo.blocked.value)
        assertNull(viewModel.uiState.value.overlay)
        assertEquals(DetailActionMessage.Blocked("@uploader1"), viewModel.uiState.value.actionMessage)
        assertEquals("@uploader1", viewModel.uiState.value.blockedUploaderEvent)
        viewModel.consumeBlockedUploaderEvent()
        assertNull(viewModel.uiState.value.blockedUploaderEvent)

        blockRepo.onBlock = { AppResult.Failure(AppError.Storage(detail = "db")) }
        viewModel.requestBlockConfirm()
        viewModel.confirmBlockUploader()
        advanceUntilIdle()
        assertEquals(DetailOverlay.BLOCK_CONFIRM, viewModel.uiState.value.overlay)
        assertTrue(viewModel.uiState.value.overlayError is AppError.Storage)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun bookmarkToggleSavesRemovesAndReportsError() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(gid = 6, token = "tok6", title = "书签画廊")
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val bookmarks = FakeBookmarksRepository()
        val viewModel = createDetailViewModel(galleryRepository = repo, bookmarksRepository = bookmarks)
        viewModel.load(6L, "tok6")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.bookmarked)

        viewModel.toggleBookmark()
        advanceUntilIdle()

        val saved = bookmarks.saved.single()
        assertEquals(6L, saved.gid)
        assertEquals("tok6", saved.token)
        assertEquals("书签画廊", saved.title)
        assertEquals(detail.uploader, saved.uploader)
        assertEquals(detail.language, saved.language)
        assertEquals(1, saved.page)
        assertEquals(DETAIL_TEST_NOW, saved.createdAt)
        assertEquals(DetailActionMessage.Bookmarked, viewModel.uiState.value.actionMessage)
        assertTrue(viewModel.uiState.value.bookmarked)

        viewModel.toggleBookmark()
        advanceUntilIdle()

        assertTrue(bookmarks.saved.isEmpty())
        assertEquals(DetailActionMessage.BookmarkRemoved, viewModel.uiState.value.actionMessage)
        assertFalse(viewModel.uiState.value.bookmarked)

        bookmarks.onSave = { AppResult.Failure(AppError.Storage(detail = "db")) }
        viewModel.toggleBookmark()
        advanceUntilIdle()
        assertEquals(DetailActionMessage.Error(AppError.Storage(detail = "db")), viewModel.uiState.value.actionMessage)
        assertFalse(viewModel.uiState.value.bookmarked)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun bookmarkedStateFollowsRepositoryFlowForCurrentGallery() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(gid = 6, token = "tok6")
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val bookmarks = FakeBookmarksRepository()
        bookmarks.items.value = listOf(
            com.emaki.domain.library.Bookmark(
                gid = 6L,
                token = "tok6",
                title = "书签画廊",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        val viewModel = createDetailViewModel(galleryRepository = repo, bookmarksRepository = bookmarks)
        viewModel.load(6L, "tok6")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.bookmarked)

        // Another writer (Library bookmark list) removes the entry: detail state follows.
        bookmarks.items.value = emptyList()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.bookmarked)
    }

    @Test
    fun torrentsLoadOnceAndRetryAfterFailure() = runTest(dispatcher.scheduler) {
        val torrent = GalleryTorrent(
            title = "gallery.zip",
            torrentUrl = "https://ehtracker.org/get/1.torrent",
            magnetUrl = "magnet:?xt=urn:btih:abc",
            size = "252.0 MiB",
            seeds = 13,
            downloads = 50,
        )
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail(gid = 2, token = "tok2")) }
            onTorrents = { _, _ -> AppResult.Success(listOf(torrent)) }
        }
        val viewModel = createDetailViewModel(galleryRepository = repo)
        viewModel.load(2L, "tok2")
        advanceUntilIdle()

        viewModel.requestTorrents()
        advanceUntilIdle()
        assertEquals(DetailOverlay.TORRENTS, viewModel.uiState.value.overlay)
        assertEquals(DetailRemoteState.Content(listOf(torrent)), viewModel.uiState.value.torrentsState)
        assertEquals(listOf(2L to "tok2"), repo.torrentRequests)

        viewModel.requestTorrents()
        advanceUntilIdle()
        assertEquals(1, repo.torrentRequests.size)

        val failingRepo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail(gid = 3, token = "tok3")) }
            onTorrents = { _, _ -> AppResult.Failure(AppError.Timeout) }
        }
        val failingVm = createDetailViewModel(galleryRepository = failingRepo)
        failingVm.load(3L, "tok3")
        advanceUntilIdle()
        failingVm.requestTorrents()
        advanceUntilIdle()
        assertEquals(DetailRemoteState.Error(AppError.Timeout), failingVm.uiState.value.torrentsState)

        failingRepo.onTorrents = { _, _ -> AppResult.Success(emptyList()) }
        failingVm.retryTorrents()
        advanceUntilIdle()
        assertEquals(DetailRemoteState.Content(emptyList<GalleryTorrent>()), failingVm.uiState.value.torrentsState)
    }

    @Test
    fun archiveLoadsRetriesAndConfirmStartsDownload() = runTest(dispatcher.scheduler) {
        val original = ArchiveOption(key = "org", label = "Original", size = "145.5 MiB", cost = "Free!")
        val resample = ArchiveOption(key = "res", label = "Resample", size = "28.49 MiB", cost = "Free!")
        val info = ArchiveInfo(gp = 6_982_528, credits = 7_902_714, options = listOf(original, resample))
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail(gid = 4, token = "tok4")) }
            onArchive = { _, _ -> AppResult.Success(info) }
        }
        val archive = FakeArchiveDownloadController()
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            archiveDownloadController = archive,
        )
        viewModel.load(4L, "tok4")
        advanceUntilIdle()

        viewModel.requestArchive()
        advanceUntilIdle()
        assertEquals(DetailOverlay.ARCHIVE, viewModel.uiState.value.overlay)
        assertEquals(DetailRemoteState.Content(info), viewModel.uiState.value.archiveState)

        val label = DownloadLabel(id = 1L, name = "默认", isDefault = true)
        viewModel.confirmArchive(resample, label)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.overlay)
        val request = archive.startRequests.single()
        assertEquals(4L, request.gid)
        assertEquals("tok4", request.token)
        assertEquals("Resample", request.optionLabel)
        assertEquals(ArchiveOptionKind.DIRECT, request.optionKind)
        assertEquals(1L, request.labelId)
        assertEquals("默认", request.labelName)
        assertEquals(
            DetailActionMessage.ArchiveStarted("Resample", "默认"),
            viewModel.uiState.value.actionMessage,
        )

        viewModel.confirmArchive(resample, label)
        advanceUntilIdle()
        assertEquals(
            DetailActionMessage.ArchiveAlreadyActive("Resample"),
            viewModel.uiState.value.actionMessage,
        )
        assertEquals(2, archive.startRequests.size)

        val failingRepo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail(gid = 5, token = "tok5")) }
            onArchive = { _, _ -> AppResult.Failure(AppError.Http(500)) }
        }
        val failingVm = createDetailViewModel(galleryRepository = failingRepo)
        failingVm.load(5L, "tok5")
        advanceUntilIdle()
        failingVm.requestArchive()
        advanceUntilIdle()
        assertEquals(DetailRemoteState.Error(AppError.Http(500)), failingVm.uiState.value.archiveState)

        failingRepo.onArchive = { _, _ -> AppResult.Success(info) }
        failingVm.retryArchive()
        advanceUntilIdle()
        assertEquals(DetailRemoteState.Content(info), failingVm.uiState.value.archiveState)
    }

    @Test
    fun archiveConfirmDuplicateImportAndTaskTransitionsSurfaceMessages() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail(gid = 6, token = "tok6")) }
        }
        val archive = FakeArchiveDownloadController()
        archive.onStart = {
            AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_ALREADY_IMPORTED))
        }
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            archiveDownloadController = archive,
        )
        viewModel.load(6L, "tok6")
        advanceUntilIdle()

        viewModel.confirmArchive(
            ArchiveOption(key = "org", label = "Original", cost = "Free!"),
            DownloadLabel(1L, "默认", true),
        )
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.overlay)
        assertEquals(
            DetailActionMessage.ArchiveAlreadyImported,
            viewModel.uiState.value.actionMessage,
        )

        val queued = ArchiveDownloadTask(
            id = "task-1",
            gid = 6L,
            token = "tok6",
            title = "画廊 06",
            optionKey = "org",
            optionLabel = "Original",
            status = ArchiveDownloadStatus.QUEUED,
            createdAt = 1L,
            updatedAt = 1L,
        )
        archive.tasksFlow.value = listOf(queued)
        advanceUntilIdle()
        assertEquals(listOf(queued), viewModel.uiState.value.archiveTasks)

        val downloading = queued.copy(
            status = ArchiveDownloadStatus.DOWNLOADING,
            downloadedBytes = 50L,
            totalBytes = 100L,
            updatedAt = 2L,
        )
        archive.tasksFlow.value = listOf(downloading)
        advanceUntilIdle()
        assertEquals(0.5f, viewModel.uiState.value.archiveTasks.single().progress)

        val completed = queued.copy(
            status = ArchiveDownloadStatus.COMPLETED,
            importedTaskId = 77L,
            downloadedBytes = 100L,
            totalBytes = 100L,
            updatedAt = 3L,
        )
        archive.tasksFlow.value = listOf(completed)
        advanceUntilIdle()
        assertEquals(
            DetailActionMessage.ArchiveCompleted("画廊 06"),
            viewModel.uiState.value.actionMessage,
        )

        val failed = queued.copy(
            id = "task-2",
            status = ArchiveDownloadStatus.FAILED,
            errorCode = DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE,
            updatedAt = 4L,
        )
        archive.tasksFlow.value = listOf(completed, failed.copy(status = ArchiveDownloadStatus.QUEUED))
        advanceUntilIdle()
        archive.tasksFlow.value = listOf(completed, failed)
        advanceUntilIdle()
        assertEquals(
            DetailActionMessage.ArchiveFailed(DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE),
            viewModel.uiState.value.actionMessage,
        )
        assertEquals(2, viewModel.uiState.value.archiveTasks.size)
    }

    @Test
    fun archiveTaskActionsAndTorrentMessagesDelegateToController() = runTest(dispatcher.scheduler) {
        val archive = FakeArchiveDownloadController()
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(FakeGalleryData.detail(gid = 7, token = "tok7")) }
        }
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            archiveDownloadController = archive,
        )
        viewModel.load(7L, "tok7")
        advanceUntilIdle()
        val task = ArchiveDownloadTask(
            id = "task-7",
            gid = 7L,
            token = "tok7",
            title = "画廊 07",
            optionKey = "res",
            optionLabel = "Resample",
            status = ArchiveDownloadStatus.DOWNLOADING,
            createdAt = 1L,
            updatedAt = 1L,
        )
        archive.tasksFlow.value = listOf(task)
        advanceUntilIdle()

        viewModel.cancelArchiveTask("task-7")
        advanceUntilIdle()
        assertEquals(listOf("task-7"), archive.cancelCalls)
        assertEquals(
            DetailActionMessage.ArchiveTaskCanceled("Resample"),
            viewModel.uiState.value.actionMessage,
        )

        viewModel.retryArchiveTask("task-7")
        advanceUntilIdle()
        assertEquals(listOf("task-7"), archive.retryCalls)
        assertEquals(DetailActionMessage.ArchiveTaskRetried, viewModel.uiState.value.actionMessage)

        viewModel.dismissArchiveTask("task-7")
        assertEquals(listOf("task-7"), archive.dismissCalls)

        viewModel.notifyTorrentLinkRejected()
        assertEquals(DetailActionMessage.TorrentLinkRejected, viewModel.uiState.value.actionMessage)
        viewModel.notifyTorrentOpenFailed()
        assertEquals(DetailActionMessage.TorrentOpenFailed, viewModel.uiState.value.actionMessage)
    }

    @Test
    fun favoriteFoldersAndDownloadLabelsFlowsAreExposed() = runTest(dispatcher.scheduler) {
        val favorites = FakeFavoritesRepository().apply {
            folders.value = listOf(FavoriteFolder(index = 0, name = "Favorites 0", count = 3))
        }
        val downloads = FakeDownloadRepository().apply {
            labelsFlow.value = listOf(
                DownloadLabel(1L, "默认", true),
                DownloadLabel(2L, "待读", false),
            )
        }
        val viewModel = createDetailViewModel(
            favoritesRepository = favorites,
            downloadRepository = downloads,
        )

        assertEquals(listOf("Favorites 0"), viewModel.favoriteFolders.value.map { it.name })
        assertEquals(listOf("默认", "待读"), viewModel.downloadLabels.value.map { it.name })
    }

    @Test
    fun localFavoriteAddsAndRemovesWithoutTouchingOnlineFavorite() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(isFavorited = false, favoriteCount = 1_204)
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val favorites = FakeFavoritesRepository().apply {
            folders.value = listOf(
                FavoriteFolder(index = -1, name = "本地收藏夹", count = 0, isLocal = true),
                FavoriteFolder(index = 0, name = "Favorites 0", count = 3),
            )
        }
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            favoritesRepository = favorites,
        )
        viewModel.load(1L, "tok1")
        advanceUntilIdle()

        viewModel.requestFavorite()
        assertEquals(DetailOverlay.FAVORITE_FOLDERS, viewModel.uiState.value.overlay)

        viewModel.addFavorite(-1, "本地收藏夹")
        advanceUntilIdle()

        val localRequest = favorites.addLocalRequests.single()
        assertEquals(1L, localRequest.gid)
        assertEquals("tok1", localRequest.token)
        assertEquals(-1, localRequest.folderIndex)
        assertEquals("画廊 01", localRequest.summary?.title)
        assertTrue(favorites.addRequests.isEmpty())
        assertTrue(repo.cachedDetailUpdates.isEmpty())
        val afterAdd = viewModel.uiState.value
        assertNull(afterAdd.overlay)
        assertEquals("本地收藏夹", afterAdd.localFavoriteName)
        assertEquals(DetailActionMessage.Favorited("本地收藏夹"), afterAdd.actionMessage)
        val dataAfterAdd = (afterAdd.status as GalleryDetailStatus.Content).detail
        assertFalse(dataAfterAdd.isFavorited)
        assertEquals(1_204, dataAfterAdd.favoriteCount)

        viewModel.requestUnfavorite()
        assertEquals(DetailOverlay.UNFAVORITE_CONFIRM, viewModel.uiState.value.overlay)
        viewModel.removeFavorite()
        advanceUntilIdle()

        assertEquals(listOf(1L), favorites.removeLocalRequests)
        assertTrue(favorites.removeRequests.isEmpty())
        val afterRemove = viewModel.uiState.value
        assertNull(afterRemove.localFavoriteName)
        assertNull(afterRemove.overlay)
        assertEquals(DetailActionMessage.Unfavorited, afterRemove.actionMessage)
    }
}
