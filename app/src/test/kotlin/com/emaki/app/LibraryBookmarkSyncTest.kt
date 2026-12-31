package com.emaki.app

import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeArchiveDownloadController
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeDownloadController
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeSubscriptionsRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeUploaderBlockRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.feature.gallery.GalleryDetailViewModel
import com.emaki.feature.library.BookmarksViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Verifies the detail bookmark toggle and the Library bookmark list stay in sync through their shared repository. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryBookmarkSyncTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun detailBookmarkToggleSyncsWithLibraryBookmarkListBothWays() = runTest(dispatcher.scheduler) {
        val detail = FakeGalleryData.detail(gid = 5L, token = "tok5", title = "同步画廊")
        val galleryRepo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val bookmarksRepo = FakeBookmarksRepository()
        val detailViewModel = GalleryDetailViewModel(
            galleryRepository = galleryRepo,
            downloadRepository = FakeDownloadRepository(),
            downloadController = FakeDownloadController(),
            archiveDownloadController = FakeArchiveDownloadController(),
            favoritesRepository = FakeFavoritesRepository(),
            accountRepository = FakeAccountRepository(signedIn = true),
            uploaderBlockRepository = FakeUploaderBlockRepository(),
            bookmarksRepository = bookmarksRepo,
            subscriptionsRepository = FakeSubscriptionsRepository(),
        )
        val bookmarksViewModel = BookmarksViewModel(bookmarksRepo)
        detailViewModel.load(5L, "tok5")
        advanceUntilIdle()
        assertFalse(detailViewModel.uiState.value.bookmarked)
        assertTrue(bookmarksViewModel.uiState.value.items.isEmpty())

        // Detail adds the bookmark: the Library bookmark tab list and count pick it up.
        detailViewModel.toggleBookmark()
        advanceUntilIdle()
        assertTrue(detailViewModel.uiState.value.bookmarked)
        assertEquals(listOf(5L), bookmarksViewModel.uiState.value.items.map { it.gid })
        assertEquals("同步画廊", bookmarksViewModel.uiState.value.items.single().title)

        // Removing from the Library bookmark list clears the detail button state.
        bookmarksViewModel.remove(5L, 1)
        advanceUntilIdle()
        assertTrue(bookmarksViewModel.uiState.value.items.isEmpty())
        assertFalse(detailViewModel.uiState.value.bookmarked)
        assertTrue(bookmarksRepo.saved.isEmpty())
    }
}
