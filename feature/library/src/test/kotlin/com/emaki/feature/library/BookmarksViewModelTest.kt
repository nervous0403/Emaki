package com.emaki.feature.library

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.Bookmark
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
class BookmarksViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun bookmark(
        gid: Long,
        title: String = "书签 $gid",
        page: Int = 1,
        createdAt: Long = gid * 1_000L,
    ) = Bookmark(
        gid = gid,
        token = "tok$gid",
        title = title,
        category = GalleryCategory.MANGA,
        uploader = "@uploader$gid",
        page = page,
        createdAt = createdAt,
        updatedAt = createdAt,
    )

    @Test
    fun observesSavedBookmarksAndRemovesWithNotice() = runTest(dispatcher.scheduler) {
        val repo = FakeBookmarksRepository()
        repo.items.value = listOf(bookmark(2L), bookmark(1L))
        val vm = BookmarksViewModel(repo)
        advanceUntilIdle()
        assertEquals(listOf(2L, 1L), vm.uiState.value.items.map { it.gid })

        vm.remove(2L, 1)
        advanceUntilIdle()

        assertEquals(listOf(1L), vm.uiState.value.items.map { it.gid })
        assertEquals(listOf(1L), repo.saved.map { it.gid })
        assertEquals(BookmarksNotice.Removed, vm.uiState.value.notice)
        assertFalse(vm.uiState.value.mutating)

        vm.dismissNotice()
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun removeOnlyDeletesTheSelectedPageBookmark() = runTest(dispatcher.scheduler) {
        val repo = FakeBookmarksRepository()
        repo.items.value = listOf(bookmark(1L, page = 2), bookmark(1L, page = 5), bookmark(2L, page = 1))
        val vm = BookmarksViewModel(repo)
        advanceUntilIdle()

        vm.remove(1L, 2)
        advanceUntilIdle()

        assertEquals(listOf(1L to 5, 2L to 1), vm.uiState.value.items.map { it.gid to it.page })
        assertEquals(listOf(1L to 5, 2L to 1), repo.saved.map { it.gid to it.page })
        assertEquals(BookmarksNotice.Removed, vm.uiState.value.notice)
    }

    @Test
    fun removeFailureKeepsItemAndShowsError() = runTest(dispatcher.scheduler) {
        val repo = FakeBookmarksRepository()
        repo.items.value = listOf(bookmark(1L))
        repo.onRemove = { _, _ -> AppResult.Failure(AppError.Storage(detail = "db")) }
        val vm = BookmarksViewModel(repo)
        advanceUntilIdle()

        vm.remove(1L, 1)
        advanceUntilIdle()

        assertEquals(listOf(1L), vm.uiState.value.items.map { it.gid })
        assertFalse(vm.uiState.value.mutating)
        assertEquals(BookmarksNotice.ActionFailed(AppError.Storage(detail = "db")), vm.uiState.value.notice)
    }

    @Test
    fun clearRequiresConfirmationAndSyncsListAndCount() = runTest(dispatcher.scheduler) {
        val repo = FakeBookmarksRepository()
        repo.items.value = listOf(bookmark(1L), bookmark(2L))
        val vm = BookmarksViewModel(repo)
        advanceUntilIdle()

        vm.openClearConfirm()
        assertTrue(vm.uiState.value.clearConfirmOpen)
        vm.dismissClearConfirm()
        assertFalse(vm.uiState.value.clearConfirmOpen)
        assertEquals(2, repo.saved.size)

        vm.openClearConfirm()
        vm.confirmClear()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.items.isEmpty())
        assertTrue(repo.saved.isEmpty())
        assertFalse(vm.uiState.value.clearConfirmOpen)
        assertFalse(vm.uiState.value.mutating)
        assertEquals(BookmarksNotice.Cleared, vm.uiState.value.notice)
    }

    @Test
    fun clearFailureKeepsBookmarksAndShowsError() = runTest(dispatcher.scheduler) {
        val repo = FakeBookmarksRepository()
        repo.items.value = listOf(bookmark(1L))
        repo.onClear = { AppResult.Failure(AppError.Storage(detail = "db")) }
        val vm = BookmarksViewModel(repo)
        advanceUntilIdle()

        vm.openClearConfirm()
        vm.confirmClear()
        advanceUntilIdle()

        assertEquals(listOf(1L), vm.uiState.value.items.map { it.gid })
        assertFalse(vm.uiState.value.mutating)
        assertEquals(BookmarksNotice.ActionFailed(AppError.Storage(detail = "db")), vm.uiState.value.notice)
    }

    @Test
    fun repositoryWritesFromDetailReflectInListAndRemovalSyncsBothWays() = runTest(dispatcher.scheduler) {
        val repo = FakeBookmarksRepository()
        val vm = BookmarksViewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.items.isEmpty())

        // Simulates the detail screen saving a bookmark into the shared repository.
        repo.save(bookmark(9L, title = "详情加入"))
        advanceUntilIdle()
        assertEquals(listOf(9L), vm.uiState.value.items.map { it.gid })
        assertEquals("详情加入", vm.uiState.value.items.single().title)

        // Removal from the bookmark list updates the shared repository observed by the detail screen.
        vm.remove(9L, 1)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.items.isEmpty())
        assertTrue(repo.saved.isEmpty())
    }
}
