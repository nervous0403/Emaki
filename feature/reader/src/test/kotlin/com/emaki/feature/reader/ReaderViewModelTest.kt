package com.emaki.feature.reader

import android.app.Application
import android.view.KeyEvent
import androidx.lifecycle.SavedStateHandle
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeReaderPageSource
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.reader.OriginalImage
import com.emaki.domain.reader.PageImageMime
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageSpread
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class ReaderViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun successBitmapPage(
        galleryGid: Long,
        page: com.emaki.domain.reader.ReaderPage,
        target: PageTargetSize,
    ) = staticContentPage(galleryGid, page, target)

    @Test
    fun offlinePageListSurfacesOfflineInfoAndSkipsMetadataNetworkLookup() = runTest(dispatcher.scheduler) {
        val offlineSource = FakeReaderPageSource(
            onPageList = { ref ->
                AppResult.Success(
                    ReaderPageList(
                        gallery = ref,
                        pages = (0 until 3).map { index ->
                            ReaderPage(
                                index = index,
                                imageUrl = "/files/downloads/import_x/page_000${index + 1}.jpg",
                            )
                        },
                        offline = ReaderOfflineInfo(availablePages = 3, totalPages = 8),
                    ),
                )
            },
            onResolvePage = { _, page ->
                AppResult.Success(ReaderPageAddress.LocalFile(page.imageUrl.orEmpty()))
            },
        )
        val harness = ReaderTestHarness(source = offlineSource)
        harness.open()
        advanceUntilIdle()

        val state = harness.viewModel.uiState.value
        assertTrue(state.pagesState is ReaderPagesState.Ready)
        assertEquals(3, state.pageCount)
        assertEquals(ReaderOfflineInfo(availablePages = 3, totalPages = 8), state.offlineInfo)
        assertTrue(state.offlineInfo!!.partial)
        assertTrue(state.pageState is ReaderPageUiState.Ready)
        assertTrue(
            "offline lists must not trigger gallery metadata lookups",
            harness.galleryRepository.detailRequests.isEmpty(),
        )
    }

    @Test
    fun offlinePagesRecordHistoryCoverFromDownloadTask() = runTest(dispatcher.scheduler) {
        val offlineSource = FakeReaderPageSource(
            onPageList = { ref ->
                AppResult.Success(
                    ReaderPageList(
                        gallery = ref,
                        pages = listOf(ReaderPage(index = 0, imageUrl = "/files/downloads/task_7/page_0001.jpg")),
                        offline = ReaderOfflineInfo(availablePages = 1, totalPages = 1),
                    ),
                )
            },
            onResolvePage = { _, page ->
                AppResult.Success(ReaderPageAddress.LocalFile(page.imageUrl.orEmpty()))
            },
        )
        val downloads = com.emaki.core.testing.FakeDownloadRepository().apply {
            tasksFlow.value = listOf(
                com.emaki.domain.download.DownloadTask(
                    id = 7L,
                    gid = 1L,
                    token = "tok1",
                    title = "月下的图书馆",
                    category = GalleryCategory.DOUJINSHI,
                    uploader = "@aoi",
                    thumbUrl = "https://example.invalid/cover.jpg",
                    status = com.emaki.domain.download.DownloadTaskStatus.COMPLETED,
                    pageCount = 1,
                ),
            )
        }
        val harness = ReaderTestHarness(source = offlineSource, downloadRepository = downloads)
        harness.open()
        advanceUntilIdle()

        val recorded = harness.recorder.recorded.last()
        assertEquals("https://example.invalid/cover.jpg", recorded.thumbUrl)
        assertEquals(GalleryCategory.DOUJINSHI, recorded.category)
        assertEquals("@aoi", recorded.uploader)
        assertEquals("月下的图书馆", recorded.title)
        assertTrue(
            "offline metadata must come from the download task, not the network",
            harness.galleryRepository.detailRequests.isEmpty(),
        )
    }

    @Test
    fun completeOfflineListIsNotPartialAndClearsInfoOnReload() = runTest(dispatcher.scheduler) {
        var offline = true
        val source = FakeReaderPageSource(
            onPageList = { ref ->
                AppResult.Success(
                    ReaderPageList(
                        gallery = ref,
                        pages = (0 until 2).map { index ->
                            ReaderPage(index = index, imageUrl = "/files/downloads/task_1/page_000${index + 1}.jpg")
                        },
                        offline = if (offline) ReaderOfflineInfo(2, 2) else null,
                    ),
                )
            },
            onResolvePage = { _, page -> AppResult.Success(ReaderPageAddress.LocalFile(page.imageUrl.orEmpty())) },
        )
        val harness = ReaderTestHarness(source = source)
        harness.open()
        advanceUntilIdle()
        val first = harness.viewModel.uiState.value.offlineInfo
        assertEquals(ReaderOfflineInfo(2, 2), first)
        assertFalse(first!!.partial)

        offline = false
        harness.viewModel.retryList()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.offlineInfo)
    }

    @Test
    fun enterLoadsPagesResumesHistoryAndRecordsMetadata() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 10, historyReadPage = 5)
        harness.galleryRepository.onDetail = { gid, token, _ ->
            AppResult.Success(fakeDetail(gid, token, pageCount = 10))
        }
        harness.open()
        advanceUntilIdle()

        val state = harness.viewModel.uiState.value
        assertTrue(state.pagesState is ReaderPagesState.Ready)
        assertEquals(10, state.pageCount)
        assertEquals(4, state.currentIndex)
        assertTrue(state.pageState is ReaderPageUiState.Ready)
        assertEquals("月下的图书馆", state.pageTitle)
        assertEquals(Triple(1L, "tok1", false), harness.galleryRepository.detailRequests.last())
        assertEquals(PageTargetSize(800, 3200), harness.loader.loadRequests.last().target)
        assertEquals(4, harness.loader.loadRequests.last().page.index)

        val recorded = harness.recorder.recorded.last()
        assertEquals(1L, recorded.gid)
        assertEquals(5, recorded.readPage)
        assertEquals(10, recorded.totalPages)
        assertEquals("月下的图书馆", recorded.title)
        assertEquals(GalleryCategory.DOUJINSHI, recorded.category)
        assertEquals("@aoi", recorded.uploader)
    }

    @Test
    fun explicitStartPageAndSavedStateControlTheInitialPage() = runTest(dispatcher.scheduler) {
        val explicit = ReaderTestHarness.withPages(pages = 10, historyReadPage = 2)
        explicit.open(startPage = 7)
        advanceUntilIdle()
        assertEquals(6, explicit.viewModel.uiState.value.currentIndex)
        assertEquals(6, explicit.savedStateHandle.get<Int>("reader_page_1"))

        val clamped = ReaderTestHarness.withPages(pages = 5)
        clamped.open(startPage = 99)
        advanceUntilIdle()
        assertEquals(4, clamped.viewModel.uiState.value.currentIndex)

        val restoredHandle = SavedStateHandle(mapOf("reader_page_1" to 8))
        val restored = ReaderTestHarness.withPages(
            pages = 10,
            historyReadPage = 2,
            savedStateHandle = restoredHandle,
        )
        restored.open(startPage = 3)
        advanceUntilIdle()
        assertEquals(8, restored.viewModel.uiState.value.currentIndex)
    }

    @Test
    fun newReaderRequestHonorsStartPageWhileKnownRequestKeepsProgress() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 10)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.goToPage(4)
        advanceUntilIdle()
        assertEquals(4, viewModel.uiState.value.currentIndex)

        viewModel.exit()
        viewModel.enter(1L, "tok1", "月下的图书馆", startPage = 8, requestId = 101L)
        advanceUntilIdle()
        assertEquals(7, viewModel.uiState.value.currentIndex)
        assertEquals(7, harness.savedStateHandle.get<Int>("reader_page_1"))
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)

        viewModel.goToPage(9)
        advanceUntilIdle()
        assertEquals(9, viewModel.uiState.value.currentIndex)
        viewModel.enter(1L, "tok1", "月下的图书馆", startPage = 8, requestId = 101L)
        advanceUntilIdle()
        assertEquals(9, viewModel.uiState.value.currentIndex)

        viewModel.enter(1L, "tok1", "月下的图书馆", startPage = 3, requestId = 102L)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.currentIndex)

        viewModel.enter(1L, "tok1", "月下的图书馆", startPage = null, requestId = 103L)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.currentIndex)

        val restoredHandle = SavedStateHandle(
            mapOf<String, Any>("reader_page_1" to 9, "reader_request_id" to 101L),
        )
        val restored = ReaderTestHarness.withPages(pages = 10, savedStateHandle = restoredHandle)
        restored.viewModel.enter(1L, "tok1", "月下的图书馆", startPage = 3, requestId = 101L)
        advanceUntilIdle()
        assertEquals(9, restored.viewModel.uiState.value.currentIndex)
    }

    @Test
    fun pageNavigationLoadsPagesRecordsProgressAndClampsAtEdges() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 4)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel

        assertEquals(0, viewModel.uiState.value.currentIndex)
        assertTrue(viewModel.uiState.value.isFirstPage)
        assertEquals(1, harness.recorder.recorded.last().readPage)

        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.currentIndex)
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
        assertEquals(1, harness.savedStateHandle.get<Int>("reader_page_1"))
        assertEquals(2, harness.recorder.recorded.last().readPage)
        assertEquals(1, harness.loader.loadRequests.last().page.index)

        viewModel.previousPage()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.currentIndex)
        viewModel.previousPage()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.currentIndex)

        viewModel.confirmJump(4)
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.currentIndex)
        assertTrue(viewModel.uiState.value.isLastPage)
        assertEquals(4, harness.recorder.recorded.last().readPage)
        val pageThreeLoads = harness.loader.loadRequests.count { it.page.index == 3 }
        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.currentIndex)
        assertEquals(pageThreeLoads, harness.loader.loadRequests.count { it.page.index == 3 })

        viewModel.goToPage(99)
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.currentIndex)
        viewModel.goToPage(-5)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.currentIndex)
    }

    @Test
    fun neighborPagesLoadOnRequest() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel

        viewModel.requestNeighborPage(1)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.neighborPageStates[1] is ReaderPageUiState.Ready)
        assertTrue(harness.loader.loadRequests.any { it.page.index == 1 && it.target == PageTargetSize(800, 3200) })
    }

    @Test
    fun settingChangesPersistAndApplyImmediately() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel

        assertEquals(1, harness.loader.prefetchRequests.size)
        assertEquals(PageTargetSize(800, 3200), harness.loader.loadRequests.last().target)
        val loadsBefore = harness.loader.loadRequests.size

        viewModel.setPageTurningMode(PageTurningMode.VERTICAL)
        viewModel.setDirection(ReadingDirection.LEFT_TO_RIGHT)
        viewModel.setKeepScreenOn(false)
        viewModel.setShowStatusBar(false)
        viewModel.setVolumeKeysTurnPage(true)
        viewModel.setBrightness(150)
        advanceUntilIdle()

        val persisted = harness.settingsRepository.current.reading
        assertEquals(PageTurningMode.VERTICAL, persisted.pageTurningMode)
        assertEquals(ReadingDirection.LEFT_TO_RIGHT, persisted.direction)
        assertFalse(persisted.keepScreenOn)
        assertFalse(persisted.showStatusBar)
        assertTrue(persisted.volumeKeysTurnPage)
        assertEquals(100, persisted.brightnessPercent)
        assertEquals(persisted, viewModel.uiState.value.reading)

        viewModel.setScaleMode(PageScaleMode.FIT_HEIGHT)
        advanceUntilIdle()
        assertEquals(PageScaleMode.FIT_HEIGHT, harness.settingsRepository.current.reading.scaleMode)
        assertEquals(PageScaleMode.FIT_HEIGHT, viewModel.uiState.value.reading.scaleMode)
        assertEquals(PageTargetSize(6400, 1600), harness.loader.loadRequests.last().target)
        assertEquals(loadsBefore + 1, harness.loader.loadRequests.size)
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)

        val cancelsBefore = harness.loader.cancelPrefetchCalls
        viewModel.setPreloadNextPage(false)
        advanceUntilIdle()
        assertTrue(harness.loader.cancelPrefetchCalls > cancelsBefore)
        assertFalse(viewModel.uiState.value.reading.preloadNextPage)
        val prefetchesBefore = harness.loader.prefetchRequests.size
        viewModel.setPreloadNextPage(true)
        advanceUntilIdle()
        assertEquals(prefetchesBefore + 1, harness.loader.prefetchRequests.size)
    }

    @Test
    fun volumeKeysTurnPageOnlyWhenEnabledAndActive() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 4)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel

        assertFalse(viewModel.shouldConsumeVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(viewModel.handleVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(0, viewModel.uiState.value.currentIndex)

        viewModel.setVolumeKeysTurnPage(true)
        advanceUntilIdle()
        assertTrue(viewModel.shouldConsumeVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(viewModel.handleVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.currentIndex)
        assertTrue(viewModel.handleVolumeKey(KeyEvent.KEYCODE_VOLUME_UP))
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.currentIndex)
        assertTrue(viewModel.handleVolumeKey(KeyEvent.KEYCODE_VOLUME_UP))
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.currentIndex)
        assertFalse(viewModel.handleVolumeKey(KeyEvent.KEYCODE_BACK))
        assertFalse(viewModel.shouldConsumeVolumeKey(KeyEvent.KEYCODE_BACK))

        viewModel.exit()
        assertFalse(viewModel.shouldConsumeVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(viewModel.handleVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
    }

    @Test
    fun bookmarkToggleSavesAndRemovesWithMetadata() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.galleryRepository.onDetail = { gid, token, _ ->
            AppResult.Success(fakeDetail(gid, token, pageCount = 5))
        }
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.goToPage(2)
        advanceUntilIdle()

        viewModel.toggleBookmark()
        advanceUntilIdle()
        val saved = harness.bookmarksRepository.items.value.single()
        assertEquals(1L, saved.gid)
        assertEquals("tok1", saved.token)
        assertEquals("月下的图书馆", saved.title)
        assertEquals("月下の図書館", saved.titleJpn)
        assertEquals(GalleryCategory.DOUJINSHI, saved.category)
        assertEquals("@aoi", saved.uploader)
        assertEquals(3, saved.page)
        assertEquals(BookmarkColor.PRIMARY, saved.color)
        assertNull(saved.note)
        assertEquals(1_700_000_000_000L, saved.createdAt)
        assertTrue(viewModel.uiState.value.bookmarked)
        assertEquals(ReaderNotice.Bookmarked, viewModel.uiState.value.notice)
        assertFalse(viewModel.uiState.value.bookmarkBusy)

        viewModel.dismissNotice()
        assertNull(viewModel.uiState.value.notice)

        viewModel.toggleBookmark()
        advanceUntilIdle()
        assertTrue(harness.bookmarksRepository.items.value.isEmpty())
        assertFalse(viewModel.uiState.value.bookmarked)
        assertEquals(ReaderNotice.BookmarkRemoved, viewModel.uiState.value.notice)

        harness.bookmarksRepository.onSave = { AppResult.Failure(AppError.Storage("disk")) }
        viewModel.toggleBookmark()
        advanceUntilIdle()
        val notice = viewModel.uiState.value.notice
        assertTrue(notice is ReaderNotice.ActionFailed)
        assertEquals(AppError.Storage("disk"), (notice as ReaderNotice.ActionFailed).error)
        assertFalse(viewModel.uiState.value.bookmarked)
        assertFalse(viewModel.uiState.value.bookmarkBusy)
    }

    @Test
    fun bookmarksArePerPageAndToggleRemovesOnlyCurrentPage() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel

        viewModel.goToPage(1)
        advanceUntilIdle()
        viewModel.toggleBookmark()
        advanceUntilIdle()
        viewModel.goToPage(2)
        advanceUntilIdle()
        viewModel.toggleBookmark()
        advanceUntilIdle()

        assertEquals(listOf(2, 3), harness.bookmarksRepository.items.value.map { it.page }.sorted())
        assertTrue(viewModel.uiState.value.bookmarked)

        viewModel.goToPage(0)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.bookmarked)
        viewModel.goToPage(1)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.bookmarked)

        viewModel.toggleBookmark()
        advanceUntilIdle()
        assertEquals(listOf(3), harness.bookmarksRepository.items.value.map { it.page })
        assertFalse(viewModel.uiState.value.bookmarked)
        assertEquals(ReaderNotice.BookmarkRemoved, viewModel.uiState.value.notice)

        viewModel.goToPage(2)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.bookmarked)
    }

    @Test
    fun bookmarkEditorEditsColorAndNoteAndCreatesForUnbookmarkedPage() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.goToPage(2)
        advanceUntilIdle()

        viewModel.openBookmarkEditor()
        assertEquals(ReaderOverlay.BOOKMARK_EDITOR, viewModel.uiState.value.overlay)
        val draft = viewModel.uiState.value.bookmarkDraft
        assertNotNull(draft)
        assertEquals(3, draft!!.page)
        assertTrue(draft.isNew)

        viewModel.updateBookmarkDraftColor(BookmarkColor.AMBER)
        viewModel.updateBookmarkDraftNote("  重要页  ")
        viewModel.saveBookmarkDraft()
        advanceUntilIdle()

        val created = harness.bookmarksRepository.items.value.single()
        assertEquals(3, created.page)
        assertEquals(BookmarkColor.AMBER, created.color)
        assertEquals("重要页", created.note)
        assertNull(viewModel.uiState.value.overlay)
        assertNull(viewModel.uiState.value.bookmarkDraft)
        assertEquals(ReaderNotice.Bookmarked, viewModel.uiState.value.notice)
        assertTrue(viewModel.uiState.value.bookmarked)

        viewModel.openBookmarkEditor()
        val existingDraft = viewModel.uiState.value.bookmarkDraft
        assertNotNull(existingDraft)
        assertFalse(existingDraft!!.isNew)
        assertEquals(BookmarkColor.AMBER, existingDraft.color)
        assertEquals("重要页", existingDraft.note)

        viewModel.updateBookmarkDraftColor(BookmarkColor.PLUM)
        viewModel.updateBookmarkDraftNote("修改后的备注")
        viewModel.saveBookmarkDraft()
        advanceUntilIdle()

        val updated = harness.bookmarksRepository.items.value.single()
        assertEquals(3, updated.page)
        assertEquals(BookmarkColor.PLUM, updated.color)
        assertEquals("修改后的备注", updated.note)
        assertEquals(created.createdAt, updated.createdAt)
        assertEquals(ReaderNotice.BookmarkUpdated, viewModel.uiState.value.notice)
    }

    @Test
    fun bookmarkEditorDismissDiscardsDraftAndSaveFailureKeepsEditorOpen() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel

        viewModel.openBookmarkEditor()
        viewModel.updateBookmarkDraftNote("discard me")
        viewModel.dismissOverlay()
        assertNull(viewModel.uiState.value.overlay)
        assertNull(viewModel.uiState.value.bookmarkDraft)
        assertTrue(harness.bookmarksRepository.items.value.isEmpty())

        harness.bookmarksRepository.onSave = { AppResult.Failure(AppError.Storage("disk")) }
        viewModel.openBookmarkEditor()
        viewModel.saveBookmarkDraft()
        advanceUntilIdle()
        assertEquals(ReaderOverlay.BOOKMARK_EDITOR, viewModel.uiState.value.overlay)
        assertEquals(AppError.Storage("disk"), viewModel.uiState.value.bookmarkDraft?.error)
        assertFalse(viewModel.uiState.value.bookmarkDraft?.saving ?: true)
    }

    @Test
    fun exitFlushesProgressAndReEnterKeepsStateWhileNewGalleryReloads() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.goToPage(2)
        advanceUntilIdle()
        val listRequests = harness.source.pageListRequests.size

        viewModel.exit()
        advanceUntilIdle()
        assertEquals(1, harness.recorder.flushCalls)
        assertTrue(harness.loader.cancelPrefetchCalls >= 1)

        viewModel.enter(1L, "tok1", "月下的图书馆")
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.currentIndex)
        assertEquals(listRequests, harness.source.pageListRequests.size)
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
        assertTrue(viewModel.uiState.value.hudVisible)

        viewModel.enter(2L, "tok2", "另一个画廊")
        advanceUntilIdle()
        assertEquals(2L, viewModel.uiState.value.gid)
        assertEquals(listRequests + 1, harness.source.pageListRequests.size)
        assertEquals(0, viewModel.uiState.value.currentIndex)
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
    }

    @Test
    fun guideAutoShowsOncePersistsSeenAndCanBeReShown() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 3)
        harness.open()
        advanceUntilIdle()
        assertTrue(harness.viewModel.uiState.value.guideVisible)

        val hudBefore = harness.viewModel.uiState.value.hudVisible
        harness.viewModel.onTapZone(ReaderTapZone.CENTER)
        assertEquals(hudBefore, harness.viewModel.uiState.value.hudVisible)

        harness.viewModel.dismissGuide()
        advanceUntilIdle()
        assertFalse(harness.viewModel.uiState.value.guideVisible)
        assertTrue(harness.settingsRepository.current.onboarding.readerGuideSeen)
        harness.viewModel.exit()
        harness.viewModel.enter(1L, "tok1", "月下的图书馆")
        advanceUntilIdle()
        assertFalse(harness.viewModel.uiState.value.guideVisible)
        harness.viewModel.enter(2L, "tok2", "另一个画廊")
        advanceUntilIdle()
        assertFalse(harness.viewModel.uiState.value.guideVisible)

        val persisted = ReaderTestHarness.withPages(pages = 3, settingsRepository = harness.settingsRepository)
        persisted.open()
        advanceUntilIdle()
        assertFalse(persisted.viewModel.uiState.value.guideVisible)

        val fresh = ReaderTestHarness.withPages(pages = 3)
        fresh.open()
        advanceUntilIdle()
        assertTrue(fresh.viewModel.uiState.value.guideVisible)

        fresh.viewModel.dismissGuide()
        advanceUntilIdle()
        fresh.viewModel.openSettings()
        fresh.viewModel.showGuide()
        advanceUntilIdle()
        val state = fresh.viewModel.uiState.value
        assertTrue(state.guideVisible)
        assertNull(state.overlay)
        assertTrue(fresh.settingsRepository.current.onboarding.readerGuideSeen)
        fresh.viewModel.onTapZone(ReaderTapZone.CENTER)
        assertTrue(fresh.viewModel.uiState.value.guideVisible)
    }

    @Test
    fun originalImageExportHandlesSuccessFallbackFailureAndCancel() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        viewModel.goToPage(2)
        advanceUntilIdle()

        viewModel.openPageMenu()
        viewModel.saveOriginal()
        advanceUntilIdle()
        var state = viewModel.uiState.value
        assertNull(state.overlay)
        assertTrue(state.exportBusy)
        val request = state.exportRequest!!
        assertEquals(ReaderExportAction.SAVE_ORIGINAL, request.action)
        assertEquals(3, request.pageNumber)
        assertArrayEquals(byteArrayOf(1, 2, 3), request.bytes)
        assertEquals("image/jpeg", request.mimeType)
        assertEquals("emaki_1_3.jpg", request.fileName)
        assertFalse(request.fellBackToStandard)
        assertEquals(3, harness.originalImageLoader.requests.last().second.pageNumber)

        viewModel.shareOriginal()
        advanceUntilIdle()
        assertEquals(1, harness.originalImageLoader.requests.size)

        viewModel.clearExportRequest()
        assertNull(viewModel.uiState.value.exportRequest)
        assertTrue(viewModel.uiState.value.exportBusy)
        viewModel.onExportResult(ReaderExportOutcome.Saved(viaPicker = false))
        state = viewModel.uiState.value
        assertFalse(state.exportBusy)
        assertEquals(ReaderNotice.Saved(viaPicker = false, fellBack = false), state.notice)
        viewModel.dismissNotice()

        harness.originalImageLoader.onLoad = { _, _ ->
            AppResult.Success(
                OriginalImage(
                    bytes = byteArrayOf(9, 8),
                    mimeType = PageImageMime.PNG,
                    isOriginal = false,
                    originalError = AppError.Http(404),
                ),
            )
        }
        viewModel.openPageMenu()
        viewModel.shareOriginal()
        advanceUntilIdle()
        state = viewModel.uiState.value
        val fallbackRequest = state.exportRequest!!
        assertEquals(ReaderExportAction.SHARE_ORIGINAL, fallbackRequest.action)
        assertEquals("image/png", fallbackRequest.mimeType)
        assertEquals("emaki_1_3.png", fallbackRequest.fileName)
        assertTrue(fallbackRequest.fellBackToStandard)
        assertEquals(AppError.Http(404), fallbackRequest.fallbackError)
        viewModel.clearExportRequest()
        viewModel.onExportResult(ReaderExportOutcome.Shared)
        state = viewModel.uiState.value
        assertEquals(ReaderNotice.Shared(fellBack = true, fallbackError = AppError.Http(404)), state.notice)
        viewModel.dismissNotice()

        harness.originalImageLoader.onLoad = { _, _ -> AppResult.Failure(AppError.Offline) }
        viewModel.openPageMenu()
        viewModel.saveOriginal()
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertFalse(state.exportBusy)
        assertNull(state.exportRequest)
        assertEquals(ReaderNotice.ActionFailed(AppError.Offline), state.notice)
        viewModel.dismissNotice()

        harness.originalImageLoader.onLoad = { _, _ ->
            AppResult.Success(OriginalImage(byteArrayOf(1), PageImageMime.JPEG, isOriginal = true))
        }
        viewModel.saveOriginal()
        advanceUntilIdle()
        viewModel.clearExportRequest()
        viewModel.onExportResult(ReaderExportOutcome.Cancelled)
        state = viewModel.uiState.value
        assertFalse(state.exportBusy)
        assertNull(state.notice)

        viewModel.saveOriginal()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.exportRequest)
        viewModel.exit()
        assertFalse(viewModel.uiState.value.exportBusy)
        assertNull(viewModel.uiState.value.exportRequest)
    }

    @Test
    fun cacheLimitSyncsToDiskCacheAndBackgroundCancelsThenResumesLoads() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val mib = 1024L * 1024L
        assertEquals(listOf(256L * mib), harness.diskCache.maxBytesHistory)

        harness.viewModel.setCacheLimitMb(512)
        advanceUntilIdle()
        assertEquals(512L * mib, harness.diskCache.maxBytes)
        assertEquals(512L * mib, harness.diskCache.maxBytesHistory.last())
        harness.viewModel.setCacheLimitMb(4096)
        advanceUntilIdle()
        assertEquals(1024L * mib, harness.diskCache.maxBytes)

        harness.viewModel.dismissGuide()
        var loadAttempts = 0
        var cancelledLoads = 0
        harness.loader.onLoad = { _, _, _ ->
            loadAttempts += 1
            try {
                awaitCancellation()
            } catch (cancelled: CancellationException) {
                cancelledLoads += 1
                throw cancelled
            }
        }
        harness.viewModel.goToPage(1)
        advanceUntilIdle()
        assertEquals(1, harness.viewModel.uiState.value.currentIndex)
        assertTrue(harness.viewModel.uiState.value.pageState is ReaderPageUiState.Loading)
        assertEquals(1, loadAttempts)

        val cancelsBefore = harness.loader.cancelPrefetchCalls
        harness.viewModel.onAppBackgrounded()
        advanceUntilIdle()
        assertTrue(harness.loader.cancelPrefetchCalls > cancelsBefore)
        assertEquals(1, cancelledLoads)
        assertTrue(harness.viewModel.uiState.value.pageState is ReaderPageUiState.Loading)

        harness.loader.onLoad = { gallery, page, target -> successBitmapPage(gallery.gid, page, target) }
        val prefetchesBefore = harness.loader.prefetchRequests.size
        harness.viewModel.onAppForegrounded()
        advanceUntilIdle()
        val resumed = harness.viewModel.uiState.value
        assertTrue(resumed.pageState is ReaderPageUiState.Ready)
        assertEquals(1, resumed.currentIndex)
        assertEquals(2, harness.loader.loadRequests.count { it.page.index == 1 })
        assertEquals(prefetchesBefore + 1, harness.loader.prefetchRequests.size)
    }

    @Test
    fun listAndPageErrorsSurfaceAndRetry() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 4)
        harness.source.onPageList = { AppResult.Failure(AppError.Offline) }
        harness.open()
        advanceUntilIdle()
        val failedList = harness.viewModel.uiState.value.pagesState
        assertTrue(failedList is ReaderPagesState.Error)
        assertEquals(AppError.Offline, (failedList as ReaderPagesState.Error).error)

        harness.source.onPageList = fakePageList(4)
        harness.viewModel.retryList()
        advanceUntilIdle()
        assertTrue(harness.viewModel.uiState.value.pagesState is ReaderPagesState.Ready)
        assertTrue(harness.viewModel.uiState.value.pageState is ReaderPageUiState.Ready)

        harness.loader.onLoad = { _, _, _ -> PageLoadResult.Failure(AppError.Decode("bad")) }
        harness.viewModel.goToPage(1)
        advanceUntilIdle()
        val pageError = harness.viewModel.uiState.value.pageState
        assertTrue(pageError is ReaderPageUiState.Error)
        assertEquals(AppError.Decode("bad"), (pageError as ReaderPageUiState.Error).error)

        harness.loader.onLoad = { gallery, page, target ->
            successBitmapPage(gallery.gid, page, target)
        }
        harness.viewModel.retryPage()
        advanceUntilIdle()
        assertTrue(harness.viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
        assertEquals(1, harness.viewModel.uiState.value.currentIndex)

        val empty = ReaderTestHarness.withPages(pages = 0)
        empty.open()
        advanceUntilIdle()
        assertTrue(empty.viewModel.uiState.value.pagesState is ReaderPagesState.Empty)
    }

    @Test
    fun hudOverlayTapZonesAndJumpBehavePerSettings() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 6)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()

        assertTrue(viewModel.uiState.value.hudVisible)
        viewModel.hideHud()
        assertFalse(viewModel.uiState.value.hudVisible)
        viewModel.showHud()
        assertTrue(viewModel.uiState.value.hudVisible)

        viewModel.openSettings()
        assertEquals(ReaderOverlay.SETTINGS, viewModel.uiState.value.overlay)
        viewModel.hideHud()
        assertTrue(viewModel.uiState.value.hudVisible)
        viewModel.dismissOverlay()
        assertNull(viewModel.uiState.value.overlay)

        viewModel.toggleHud()
        assertFalse(viewModel.uiState.value.hudVisible)
        viewModel.toggleHud()
        assertTrue(viewModel.uiState.value.hudVisible)

        viewModel.onTapZone(ReaderTapZone.LEFT)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.currentIndex)
        viewModel.onTapZone(ReaderTapZone.CENTER)
        assertFalse(viewModel.uiState.value.hudVisible)
        viewModel.onTapZone(ReaderTapZone.CENTER)
        assertTrue(viewModel.uiState.value.hudVisible)

        viewModel.setDirection(ReadingDirection.LEFT_TO_RIGHT)
        advanceUntilIdle()
        viewModel.onTapZone(ReaderTapZone.RIGHT)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.currentIndex)
        viewModel.onTapZone(ReaderTapZone.LEFT)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.currentIndex)

        viewModel.openJump()
        assertEquals(ReaderOverlay.JUMP, viewModel.uiState.value.overlay)
        viewModel.confirmJump(5)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.overlay)
        assertEquals(4, viewModel.uiState.value.currentIndex)

        viewModel.openPageMenu()
        assertEquals(ReaderOverlay.PAGE_MENU, viewModel.uiState.value.overlay)
        viewModel.openJump()
        assertEquals(ReaderOverlay.JUMP, viewModel.uiState.value.overlay)
        viewModel.openBrightness()
        assertEquals(ReaderOverlay.BRIGHTNESS, viewModel.uiState.value.overlay)
        viewModel.dismissOverlay()
        assertNull(viewModel.uiState.value.overlay)

        viewModel.openSettings()
        viewModel.onTapZone(ReaderTapZone.LEFT)
        advanceUntilIdle()
        assertEquals(4, viewModel.uiState.value.currentIndex)
        assertEquals(ReaderOverlay.SETTINGS, viewModel.uiState.value.overlay)
    }

    @Test
    fun rotationReloadsAtNewTargetAndRestoresPageWithPersistedSettings() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 8)
        harness.open(viewportWidth = 800, viewportHeight = 1600)
        advanceUntilIdle()
        harness.viewModel.goToPage(3)
        advanceUntilIdle()

        // E9-05: rotating an 800dp landscape window crosses the 600dp spread threshold, so the
        // reader reloads as a spread pair aligned to the current spread start.
        harness.viewModel.onViewportSizeChanged(1600, 800, 800, 400)
        advanceUntilIdle()
        var rotated = harness.viewModel.uiState.value
        assertEquals(3, rotated.currentIndex)
        assertTrue(rotated.spreadEnabled)
        assertEquals(4, rotated.secondaryPageIndex)
        assertFalse(rotated.spreadThumbsVisible)
        val rotatedTarget = ReaderSpreadLayout.pageTargetSize(1600, 800, 800, 400, PageScaleMode.FIT_WIDTH)
        assertEquals(PageTargetSize(800, 3200), rotatedTarget)
        assertEquals(rotatedTarget, harness.loader.loadRequests.last().target)
        assertTrue(rotated.pageState is ReaderPageUiState.Ready)
        assertTrue(rotated.secondaryPageState is ReaderPageUiState.Ready)

        // Rotating back to portrait collapses to single-page paging and reloads at the new target.
        harness.viewModel.onViewportSizeChanged(800, 1600, 400, 800)
        advanceUntilIdle()
        rotated = harness.viewModel.uiState.value
        assertFalse(rotated.spreadEnabled)
        assertNull(rotated.secondaryPageIndex)
        assertEquals(3, rotated.currentIndex)
        val portraitTarget = ReaderDisplayPolicy.targetSize(800, 1600, PageScaleMode.FIT_WIDTH)
        assertEquals(portraitTarget, harness.loader.loadRequests.last().target)

        val persisted = ReadingSettings(
            pageTurningMode = PageTurningMode.VERTICAL,
            scaleMode = PageScaleMode.FIT_HEIGHT,
            direction = ReadingDirection.LEFT_TO_RIGHT,
            brightnessPercent = 35,
            keepScreenOn = false,
            showStatusBar = false,
            volumeKeysTurnPage = true,
            preloadNextPage = false,
        )
        val restored = ReaderTestHarness.withPages(
            pages = 8,
            settings = persisted,
            savedStateHandle = SavedStateHandle(mapOf("reader_page_1" to 4)),
        )
        restored.open()
        advanceUntilIdle()
        assertEquals(4, restored.viewModel.uiState.value.currentIndex)
        assertEquals(persisted, restored.viewModel.uiState.value.reading)
        assertEquals(
            ReaderDisplayPolicy.targetSize(800, 1600, PageScaleMode.FIT_HEIGHT),
            restored.loader.loadRequests.last().target,
        )
    }

    @Test
    fun preloadSettingControlsNeighborPrefetch() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(
            pages = 4,
            settings = ReadingSettings(preloadNextPage = false),
        )
        harness.open()
        advanceUntilIdle()
        assertTrue(harness.viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
        assertTrue(harness.loader.prefetchRequests.isEmpty())

        harness.viewModel.setPreloadNextPage(true)
        advanceUntilIdle()
        val request = harness.loader.prefetchRequests.single()
        assertEquals(listOf(0, 1, 2, 3), request.pageIndices)
        assertEquals(0, request.currentIndex)
        assertEquals(PageSpread.SINGLE, request.spread)
        assertEquals(PageTargetSize(800, 3200), request.target)
        assertNotNull(request.gallery)
    }

    @Test
    fun expandedSpreadLoadsPairAlignsNavigationAndWritesSpreadStartProgress() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 24)
        harness.open(
            startPage = 12,
            viewportWidth = 1280,
            viewportHeight = 800,
            viewportWidthDp = 1280,
            viewportHeightDp = 800,
        )
        advanceUntilIdle()
        val viewModel = harness.viewModel
        val state = viewModel.uiState.value
        assertTrue(state.spreadEnabled)
        assertEquals(11, state.currentIndex)
        assertEquals(ReaderSpread(listOf(11, 12)), state.currentSpread)
        assertEquals(12, state.secondaryPageIndex)
        assertTrue(state.pageState is ReaderPageUiState.Ready)
        assertTrue(state.secondaryPageState is ReaderPageUiState.Ready)
        val spreadTarget = ReaderSpreadLayout.pageTargetSize(1280, 800, 1280, 800, PageScaleMode.FIT_WIDTH)
        assertEquals(PageTargetSize(640, 2560), spreadTarget)
        assertEquals(spreadTarget, harness.loader.loadRequests.last { it.page.index == 11 }.target)
        assertEquals(spreadTarget, harness.loader.loadRequests.last { it.page.index == 12 }.target)
        assertEquals(12, harness.recorder.recorded.last().readPage)
        assertEquals(11, harness.savedStateHandle.get<Int>("reader_page_1"))
        val prefetch = harness.loader.prefetchRequests.last()
        assertEquals(PageSpread.DOUBLE, prefetch.spread)
        assertEquals(11, prefetch.currentIndex)
        assertEquals(spreadTarget, prefetch.target)

        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(13, viewModel.uiState.value.currentIndex)
        assertEquals(14, viewModel.uiState.value.secondaryPageIndex)
        assertEquals(14, harness.recorder.recorded.last().readPage)
        viewModel.previousPage()
        advanceUntilIdle()
        assertEquals(11, viewModel.uiState.value.currentIndex)

        viewModel.goToPage(12)
        advanceUntilIdle()
        assertEquals(11, viewModel.uiState.value.currentIndex)
        viewModel.confirmJump(13)
        advanceUntilIdle()
        assertEquals(11, viewModel.uiState.value.currentIndex)
        viewModel.goToPage(22)
        advanceUntilIdle()
        assertEquals(21, viewModel.uiState.value.currentIndex)
        assertEquals(22, viewModel.uiState.value.secondaryPageIndex)
        assertEquals(22, harness.recorder.recorded.last().readPage)

        viewModel.goToPage(24)
        advanceUntilIdle()
        assertEquals(23, viewModel.uiState.value.currentIndex)
        assertNull(viewModel.uiState.value.secondaryPageIndex)
        assertTrue(viewModel.uiState.value.isLastPage)
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
        assertEquals(24, harness.recorder.recorded.last().readPage)
        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(23, viewModel.uiState.value.currentIndex)

        viewModel.goToPage(0)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.currentIndex)
        assertNull(viewModel.uiState.value.secondaryPageIndex)
        assertTrue(viewModel.uiState.value.isFirstPage)
        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.currentIndex)
        assertEquals(2, viewModel.uiState.value.secondaryPageIndex)
    }

    @Test
    fun spreadRestoresHistoryToAlignedSpreadStart() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 24, historyReadPage = 13)
        harness.open(
            viewportWidth = 1280,
            viewportHeight = 800,
            viewportWidthDp = 1280,
            viewportHeightDp = 800,
        )
        advanceUntilIdle()
        assertEquals(11, harness.viewModel.uiState.value.currentIndex)
        assertEquals(12, harness.viewModel.uiState.value.secondaryPageIndex)
        assertEquals(ReaderSpread(listOf(11, 12)), harness.viewModel.uiState.value.currentSpread)
        assertEquals(12, harness.recorder.recorded.last().readPage)
    }

    @Test
    fun spreadFallsBackToSingleOnNarrowWindowSettingChangeOrFallbackAndRestores() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 24)
        harness.open(
            startPage = 12,
            viewportWidth = 2560,
            viewportHeight = 1600,
            viewportWidthDp = 1280,
            viewportHeightDp = 800,
        )
        advanceUntilIdle()
        val viewModel = harness.viewModel
        val spreadTarget = PageTargetSize(1280, 5120)
        assertEquals(spreadTarget, harness.loader.loadRequests.last { it.page.index == 11 }.target)
        assertTrue(viewModel.uiState.value.spreadEnabled)

        viewModel.onViewportSizeChanged(800, 1600, 400, 800)
        advanceUntilIdle()
        var state = viewModel.uiState.value
        assertFalse(state.spreadEnabled)
        assertNull(state.secondaryPageIndex)
        assertNull(state.secondaryPageState)
        assertEquals(11, state.currentIndex)
        assertTrue(state.pageState is ReaderPageUiState.Ready)
        val phoneTarget = ReaderDisplayPolicy.targetSize(800, 1600, PageScaleMode.FIT_WIDTH)
        assertEquals(phoneTarget, harness.loader.loadRequests.last { it.page.index == 11 }.target)
        assertEquals(PageSpread.SINGLE, harness.loader.prefetchRequests.last().spread)
        assertEquals(12, harness.recorder.recorded.last().readPage)

        viewModel.onViewportSizeChanged(2560, 1600, 1280, 800)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertTrue(state.spreadEnabled)
        assertEquals(11, state.currentIndex)
        assertEquals(12, state.secondaryPageIndex)
        assertTrue(state.secondaryPageState is ReaderPageUiState.Ready)
        assertEquals(spreadTarget, harness.loader.loadRequests.last { it.page.index == 11 }.target)

        viewModel.setPageTurningMode(PageTurningMode.HORIZONTAL)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertFalse(state.spreadEnabled)
        assertEquals(PageTurningMode.HORIZONTAL, state.reading.pageTurningMode)
        assertEquals(11, state.currentIndex)
        assertNull(state.secondaryPageIndex)
        val expandedSingleTarget = ReaderDisplayPolicy.targetSize(2560, 1600, PageScaleMode.FIT_WIDTH)
        assertEquals(expandedSingleTarget, harness.loader.loadRequests.last { it.page.index == 11 }.target)

        viewModel.setPageTurningMode(PageTurningMode.DOUBLE_PAGE)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertTrue(state.spreadEnabled)
        assertEquals(12, state.secondaryPageIndex)
        assertTrue(state.secondaryPageState is ReaderPageUiState.Ready)

        viewModel.setSpreadFallback(true)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertTrue(state.spreadFallback)
        assertFalse(state.spreadEnabled)
        assertEquals(11, state.currentIndex)
        assertNull(state.secondaryPageIndex)
        assertTrue(state.pageState is ReaderPageUiState.Ready)

        viewModel.setSpreadFallback(false)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertFalse(state.spreadFallback)
        assertTrue(state.spreadEnabled)
        assertEquals(12, state.secondaryPageIndex)
        assertTrue(state.secondaryPageState is ReaderPageUiState.Ready)

        viewModel.setDirection(ReadingDirection.LEFT_TO_RIGHT)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertTrue(state.spreadEnabled)
        assertEquals(listOf(11, 12), state.currentSpread?.displayOrder(state.reading.direction))
    }

    @Test
    fun spreadSecondaryPageFailureIsIsolatedAndRetryReloadsThePair() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 24)
        harness.loader.onLoad = { gallery, page, target ->
            if (page.index == 12) {
                PageLoadResult.Failure(AppError.Decode("secondary"))
            } else {
                successBitmapPage(gallery.gid, page, target)
            }
        }
        harness.open(
            startPage = 12,
            viewportWidth = 1280,
            viewportHeight = 800,
            viewportWidthDp = 1280,
            viewportHeightDp = 800,
        )
        advanceUntilIdle()
        val viewModel = harness.viewModel
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
        val secondary = viewModel.uiState.value.secondaryPageState
        assertTrue(secondary is ReaderPageUiState.Error)
        assertEquals(AppError.Decode("secondary"), (secondary as ReaderPageUiState.Error).error)

        harness.loader.onLoad = { gallery, page, target -> successBitmapPage(gallery.gid, page, target) }
        viewModel.retryPage()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.pageState is ReaderPageUiState.Ready)
        assertTrue(viewModel.uiState.value.secondaryPageState is ReaderPageUiState.Ready)
        assertEquals(11, viewModel.uiState.value.currentIndex)
        assertEquals(12, viewModel.uiState.value.secondaryPageIndex)

        viewModel.setPageTurningMode(PageTurningMode.VERTICAL)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.spreadEnabled)
        assertNull(viewModel.uiState.value.secondaryPageIndex)
        assertNull(viewModel.uiState.value.secondaryPageState)
    }

    @Test
    fun animationPolicyRequiresActiveForegroundUnobstructedPlayback() {
        assertTrue(ReaderAnimationPolicy.shouldPlay(true, true, false, false, false))
        assertFalse(ReaderAnimationPolicy.shouldPlay(false, true, false, false, false))
        assertFalse(ReaderAnimationPolicy.shouldPlay(true, false, false, false, false))
        assertFalse(ReaderAnimationPolicy.shouldPlay(true, true, true, false, false))
        assertFalse(ReaderAnimationPolicy.shouldPlay(true, true, false, true, false))
        assertFalse(ReaderAnimationPolicy.shouldPlay(true, true, false, false, true))
    }

    @Test
    fun animatedPageAutoPlaysAndTogglePausesWithoutLosingPreference() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 3)
        val controller = RecordingAnimationController()
        val handle = fakeAnimatedHandle(controller = controller)
        harness.loader.onLoad = { gallery, page, target ->
            if (page.index == 0) animatedContentPage(gallery.gid, page, target, handle)
            else successBitmapPage(gallery.gid, page, target)
        }
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        advanceUntilIdle()

        var state = viewModel.uiState.value
        val ready = state.pageState as ReaderPageUiState.Ready
        assertSame(handle, ready.animation)
        assertFalse(ready.firstFrameOnly)
        assertTrue(state.hasPlayableAnimation)
        assertTrue(state.animationPlaying)

        viewModel.toggleAnimation()
        state = viewModel.uiState.value
        assertTrue(state.animationPaused)
        assertFalse(state.animationPlaying)
        viewModel.toggleAnimation()
        assertTrue(viewModel.uiState.value.animationPlaying)

        // Overlays pause playback but keep the play preference; dismissing resumes.
        viewModel.openSettings()
        assertFalse(viewModel.uiState.value.animationPlaying)
        assertTrue(viewModel.uiState.value.hasPlayableAnimation)
        viewModel.dismissOverlay()
        assertTrue(viewModel.uiState.value.animationPlaying)
    }

    @Test
    fun pageTurnStopsPreviousAnimationAndAutoPlaysNextAnimatedPage() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 3)
        val firstController = RecordingAnimationController()
        val secondController = RecordingAnimationController()
        val first = fakeAnimatedHandle(controller = firstController)
        val second = fakeAnimatedHandle(controller = secondController)
        harness.loader.onLoad = { gallery, page, target ->
            when (page.index) {
                0 -> animatedContentPage(gallery.gid, page, target, first)
                1 -> animatedContentPage(gallery.gid, page, target, second)
                else -> successBitmapPage(gallery.gid, page, target)
            }
        }
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        advanceUntilIdle()
        viewModel.toggleAnimation()
        assertTrue(viewModel.uiState.value.animationPaused)

        viewModel.goToPage(1)
        advanceUntilIdle()
        assertTrue("leaving the animated page must stop it", firstController.stops >= 1)
        val state = viewModel.uiState.value
        assertFalse(state.animationPaused)
        assertTrue(state.hasPlayableAnimation)
        assertTrue(state.animationPlaying)
        assertSame(second, (state.pageState as ReaderPageUiState.Ready).animation)

        viewModel.goToPage(2)
        advanceUntilIdle()
        assertTrue(secondController.stops >= 1)
        assertFalse(viewModel.uiState.value.hasPlayableAnimation)
        assertFalse(viewModel.uiState.value.animationPlaying)
    }

    @Test
    fun backgroundAndExitStopAnimationsWhileForegroundRestoresState() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 2)
        val controller = RecordingAnimationController()
        val handle = fakeAnimatedHandle(controller = controller)
        harness.loader.onLoad = { gallery, page, target ->
            if (page.index == 0) animatedContentPage(gallery.gid, page, target, handle)
            else successBitmapPage(gallery.gid, page, target)
        }
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.animationPlaying)

        viewModel.onAppBackgrounded()
        assertFalse(viewModel.uiState.value.foreground)
        assertFalse(viewModel.uiState.value.animationPlaying)
        assertTrue(controller.stops >= 1)

        viewModel.onAppForegrounded()
        assertTrue(viewModel.uiState.value.foreground)
        assertTrue(viewModel.uiState.value.animationPlaying)

        val stopsBeforeExit = controller.stops
        viewModel.exit()
        assertFalse(viewModel.uiState.value.animationPlaying)
        assertTrue(controller.stops > stopsBeforeExit)
        assertEquals(0, controller.releases)
    }

    @Test
    fun animatedSpreadDrivesBothPagesTogether() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(
            pages = 6,
            settings = ReadingSettings(pageTurningMode = PageTurningMode.DOUBLE_PAGE),
        )
        val primary = RecordingAnimationController()
        val secondary = RecordingAnimationController()
        val primaryHandle = fakeAnimatedHandle(controller = primary)
        val secondaryHandle = fakeAnimatedHandle(controller = secondary)
        harness.loader.onLoad = { gallery, page, target ->
            when (page.index) {
                1 -> animatedContentPage(gallery.gid, page, target, primaryHandle)
                2 -> animatedContentPage(gallery.gid, page, target, secondaryHandle)
                else -> successBitmapPage(gallery.gid, page, target)
            }
        }
        harness.open(
            startPage = 2,
            viewportWidth = 1280,
            viewportHeight = 800,
            viewportWidthDp = 1280,
            viewportHeightDp = 800,
        )
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        advanceUntilIdle()
        var state = viewModel.uiState.value
        assertTrue(state.spreadEnabled)
        assertEquals(1, state.currentIndex)
        assertEquals(2, state.secondaryPageIndex)
        assertSame(primaryHandle, (state.pageState as ReaderPageUiState.Ready).animation)
        assertSame(secondaryHandle, (state.secondaryPageState as ReaderPageUiState.Ready).animation)
        assertTrue(state.hasPlayableAnimation)
        assertTrue(state.animationPlaying)

        viewModel.toggleAnimation()
        state = viewModel.uiState.value
        assertFalse(state.animationPlaying)

        viewModel.goToPage(4)
        advanceUntilIdle()
        assertTrue(primary.stops >= 1)
        assertTrue(secondary.stops >= 1)
        assertFalse(viewModel.uiState.value.hasPlayableAnimation)
    }

    @Test
    fun firstFrameOnlyAnimatedPageShowsFallbackWithoutPlayback() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 2)
        harness.loader.onLoad = { gallery, page, target ->
            animatedContentPage(gallery.gid, page, target, animation = null)
        }
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        advanceUntilIdle()
        val ready = viewModel.uiState.value.pageState as ReaderPageUiState.Ready
        assertTrue(ready.firstFrameOnly)
        assertNull(ready.animation)
        assertTrue(viewModel.uiState.value.hasFirstFrameOnlyAnimation)
        assertFalse(viewModel.uiState.value.hasPlayableAnimation)
        assertFalse(viewModel.uiState.value.animationPlaying)

        // Toggling is a no-op when only the first frame is available.
        viewModel.toggleAnimation()
        assertFalse(viewModel.uiState.value.animationPaused)

        harness.loader.onLoad = { gallery, page, target -> successBitmapPage(gallery.gid, page, target) }
        viewModel.retryPage()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasFirstFrameOnlyAnimation)
        assertFalse(viewModel.uiState.value.hasPlayableAnimation)
    }

    @Test
    fun autoTurnAdvancesAtIntervalAndHudTogglePausesAndResumes() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(
            pages = 5,
            settings = ReadingSettings(autoTurnEnabled = true, autoTurnIntervalSeconds = 3),
        )
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel

        // The first-run guide blocks auto turn until dismissed.
        assertTrue(viewModel.uiState.value.guideVisible)
        assertFalse(viewModel.uiState.value.autoTurnActive)
        assertFalse(viewModel.uiState.value.autoTurnToggleVisible)
        viewModel.dismissGuide()
        runCurrent()
        var state = viewModel.uiState.value
        assertTrue(state.autoTurnActive)
        assertTrue(state.autoTurnToggleVisible)
        assertEquals(0, state.currentIndex)

        // No turn before the interval elapses; exactly one turn right at the boundary.
        advanceTimeBy(2_999)
        runCurrent()
        assertEquals(0, viewModel.uiState.value.currentIndex)
        advanceTimeBy(1)
        runCurrent()
        state = viewModel.uiState.value
        assertEquals(1, state.currentIndex)
        assertTrue(state.pageState is ReaderPageUiState.Ready)
        assertTrue(state.autoTurnActive)

        // HUD pause stops the countdown until resumed.
        viewModel.toggleAutoTurn()
        runCurrent()
        state = viewModel.uiState.value
        assertTrue(state.autoTurnPaused)
        assertFalse(state.autoTurnActive)
        assertTrue(state.autoTurnToggleVisible)
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.currentIndex)
        viewModel.toggleAutoTurn()
        runCurrent()
        assertTrue(viewModel.uiState.value.autoTurnActive)
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(2, viewModel.uiState.value.currentIndex)

        // Reaching the last page stops the countdown and hides the toggle.
        viewModel.goToPage(3)
        runCurrent()
        advanceTimeBy(3_000)
        runCurrent()
        state = viewModel.uiState.value
        assertEquals(4, state.currentIndex)
        assertTrue(state.isLastPage)
        assertFalse(state.autoTurnActive)
        assertFalse(state.autoTurnToggleVisible)
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(4, viewModel.uiState.value.currentIndex)

        // Overlays suspend auto turn temporarily and resume it on dismissal.
        viewModel.goToPage(0)
        runCurrent()
        viewModel.openSettings()
        runCurrent()
        assertFalse(viewModel.uiState.value.autoTurnActive)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(0, viewModel.uiState.value.currentIndex)
        viewModel.dismissOverlay()
        runCurrent()
        assertTrue(viewModel.uiState.value.autoTurnActive)
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.currentIndex)
    }

    @Test
    fun autoTurnSettingPersistsClampsIntervalAndDisablingClearsPause() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 5)
        harness.open()
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.autoTurnActive)
        assertFalse(viewModel.uiState.value.autoTurnToggleVisible)

        viewModel.setAutoTurnEnabled(true)
        runCurrent()
        assertTrue(viewModel.uiState.value.reading.autoTurnEnabled)
        assertTrue(harness.settingsRepository.current.reading.autoTurnEnabled)
        assertTrue(viewModel.uiState.value.autoTurnActive)

        viewModel.setAutoTurnIntervalSeconds(1)
        runCurrent()
        assertEquals(2, viewModel.uiState.value.reading.autoTurnIntervalSeconds)
        assertEquals(2, harness.settingsRepository.current.reading.autoTurnIntervalSeconds)
        viewModel.setAutoTurnIntervalSeconds(999)
        runCurrent()
        assertEquals(60, viewModel.uiState.value.reading.autoTurnIntervalSeconds)

        viewModel.toggleAutoTurn()
        runCurrent()
        assertTrue(viewModel.uiState.value.autoTurnPaused)
        assertFalse(viewModel.uiState.value.autoTurnActive)

        // Disabling resets the HUD pause; re-enabling runs again and restarts with the new interval.
        viewModel.setAutoTurnEnabled(false)
        runCurrent()
        assertFalse(viewModel.uiState.value.reading.autoTurnEnabled)
        assertFalse(viewModel.uiState.value.autoTurnPaused)
        assertFalse(viewModel.uiState.value.autoTurnActive)
        viewModel.setAutoTurnEnabled(true)
        runCurrent()
        assertTrue(viewModel.uiState.value.autoTurnActive)
        assertFalse(viewModel.uiState.value.autoTurnPaused)

        viewModel.setAutoTurnIntervalSeconds(10)
        runCurrent()
        advanceTimeBy(9_999)
        runCurrent()
        assertEquals(0, viewModel.uiState.value.currentIndex)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.currentIndex)

        viewModel.exit()
        assertFalse(viewModel.uiState.value.autoTurnPaused)
    }

    @Test
    fun spreadThumbnailsDecodeVisiblePagesAndShiftWithPages() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 60)
        harness.open(
            startPage = 12,
            viewportWidth = 1280,
            viewportHeight = 800,
            viewportWidthDp = 1280,
            viewportHeightDp = 800,
        )
        advanceUntilIdle()
        val viewModel = harness.viewModel
        viewModel.dismissGuide()
        advanceUntilIdle()
        var state = viewModel.uiState.value
        assertTrue(state.spreadEnabled)
        assertTrue(state.spreadThumbsVisible)
        assertTrue("landscape tablet shows more than five spreads", state.thumbnails.size > 10)
        // Spread 6 is current; the bar fits 11 spreads (1..11) and each pair shows both pages.
        assertEquals((1..22).toSet(), harness.thumbnailLoader.requests.map { it.first }.toSet())
        assertTrue(harness.thumbnailLoader.requests.all { it.second == ReaderThumbnailPolicy.DECODE_TARGET })
        assertEquals((1..22).toSet(), state.thumbnails.keys)

        val before = harness.thumbnailLoader.requests.size
        viewModel.nextPage()
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertEquals(13, state.currentIndex)
        // Only the newly exposed pair is decoded; cached pages stay.
        assertEquals(before + 2, harness.thumbnailLoader.requests.size)
        assertTrue(state.thumbnails.containsKey(23))
        assertTrue(state.thumbnails.containsKey(24))

        // Hidden HUD withholds thumbnail work; showing it again decodes only missing pages.
        val loaded = harness.thumbnailLoader.requests.size
        viewModel.hideHud()
        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(loaded, harness.thumbnailLoader.requests.size)
        viewModel.showHud()
        advanceUntilIdle()
        assertTrue(harness.thumbnailLoader.requests.size > loaded)

        // Leaving the reader releases the thumbnail cache.
        viewModel.exit()
        assertTrue(viewModel.uiState.value.thumbnails.isEmpty())
    }

    @Test
    fun singlePageModeLoadsVisibleThumbnailsAndHidesWithHud() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 8)
        harness.open()
        advanceUntilIdle()
        val state = harness.viewModel.uiState.value
        assertFalse(state.spreadEnabled)
        assertTrue(state.spreadThumbsVisible)
        val expected = ReaderThumbnailPolicy.visiblePageIndices(
            currentIndex = 0,
            pageCount = 8,
            maxVisible = ReaderThumbnailPolicy.visibleItemCount(400, spread = false),
        ).toList()
        assertEquals(expected.toSet(), harness.thumbnailLoader.requests.map { it.first }.toSet())
        assertEquals(expected.toSet(), state.thumbnails.keys)

        val loaded = harness.thumbnailLoader.requests.size
        harness.viewModel.hideHud()
        harness.viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(loaded, harness.thumbnailLoader.requests.size)
        assertTrue(harness.viewModel.uiState.value.thumbnails.isNotEmpty())
    }

    @Test
    fun landscapePhoneSpreadsWithoutThumbStripAndWithoutThumbnailWork() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 24)
        harness.open(
            startPage = 12,
            viewportWidth = 1688,
            viewportHeight = 780,
            viewportWidthDp = 844,
            viewportHeightDp = 390,
        )
        advanceUntilIdle()
        val state = harness.viewModel.uiState.value
        assertTrue(state.spreadEnabled)
        assertEquals(11, state.currentIndex)
        assertEquals(12, state.secondaryPageIndex)
        assertFalse(state.spreadThumbsVisible)
        assertTrue(harness.thumbnailLoader.requests.isEmpty())
        assertTrue(state.thumbnails.isEmpty())
    }

    @Test
    fun spreadThumbnailCacheIsBoundedByMemoryBudgetAndProtectsVisibleStrip() = runTest(dispatcher.scheduler) {
        val harness = ReaderTestHarness.withPages(pages = 48)
        val twoMiB = 2L * 1024 * 1024
        harness.thumbnailLoader.onLoad = { _, page, target ->
            AppResult.Success(FakeReaderThumbnailLoader.thumbnailPage(page.index, target, byteSize = twoMiB))
        }
        harness.open(
            startPage = 12,
            viewportWidth = 1280,
            viewportHeight = 800,
            viewportWidthDp = 1280,
            viewportHeightDp = 800,
        )
        advanceUntilIdle()
        val viewModel = harness.viewModel
        // Visible strip pages (both pages of 11 spreads) exceed the 4 MiB budget together but are never evicted.
        assertEquals((1..22).toSet(), viewModel.uiState.value.thumbnails.keys)

        // Jumping to the tail makes the old strip evictable: least recently used non-visible
        // entries leave until the cache fits the budget again (only the visible set may exceed it).
        viewModel.goToPage(46)
        advanceUntilIdle()
        assertEquals(45, viewModel.uiState.value.currentIndex)
        assertEquals((27..47).toSet(), viewModel.uiState.value.thumbnails.keys)
        assertEquals(43, harness.thumbnailLoader.requests.size)
    }
}
