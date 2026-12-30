package com.emaki.feature.gallery

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeDownloadController
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.download.DownloadEnqueueResult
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
class GalleryCardActionViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun downloadEnqueuesSummaryIntoDefaultQueue() = runTest(dispatcher.scheduler) {
        val downloads = FakeDownloadRepository()
        val controller = FakeDownloadController()
        val viewModel = GalleryCardActionViewModel(
            downloadRepository = downloads,
            downloadController = controller,
            favoritesRepository = FakeFavoritesRepository(),
            accountRepository = FakeAccountRepository(signedIn = true),
        )
        val summary = FakeGalleryData.summary(index = 3)

        viewModel.download(summary)
        advanceUntilIdle()

        val request = downloads.requests.single()
        assertEquals(summary.gid, request.gid)
        assertEquals(summary.token, request.token)
        assertEquals(summary.title, request.title)
        assertEquals(summary.category, request.category)
        assertEquals(summary.uploader, request.uploader)
        assertEquals(summary.pageCount, request.pageCount)
        assertEquals(summary.tags, request.tags)
        assertEquals(1L, request.labelId)
        assertEquals(GalleryCardMenuMessage.Enqueued, viewModel.message.value)
        assertEquals(1, controller.startCalls)

        viewModel.dismissMessage()
        assertNull(viewModel.message.value)
    }

    @Test
    fun downloadReportsDuplicateAndFailureMessages() = runTest(dispatcher.scheduler) {
        val downloads = FakeDownloadRepository()
        val controller = FakeDownloadController()
        val viewModel = GalleryCardActionViewModel(
            downloadRepository = downloads,
            downloadController = controller,
            favoritesRepository = FakeFavoritesRepository(),
            accountRepository = FakeAccountRepository(signedIn = true),
        )
        val summary = FakeGalleryData.summary(index = 7)

        downloads.onEnqueue = {
            AppResult.Success(DownloadEnqueueResult(taskId = 9L, alreadyQueued = true))
        }
        viewModel.download(summary)
        advanceUntilIdle()
        assertEquals(GalleryCardMenuMessage.AlreadyQueued, viewModel.message.value)
        assertEquals(0, controller.startCalls)

        downloads.onEnqueue = { AppResult.Failure(AppError.Timeout) }
        viewModel.download(summary)
        advanceUntilIdle()
        assertEquals(GalleryCardMenuMessage.Failed(AppError.Timeout), viewModel.message.value)
    }

    @Test
    fun favoriteRequiresSignInAndUsesDefaultFolder() = runTest(dispatcher.scheduler) {
        val favorites = FakeFavoritesRepository()
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = GalleryCardActionViewModel(
            downloadRepository = FakeDownloadRepository(),
            downloadController = FakeDownloadController(),
            favoritesRepository = favorites,
            accountRepository = account,
        )
        val summary = FakeGalleryData.summary(index = 5)

        assertFalse(viewModel.favorite(summary))
        advanceUntilIdle()
        assertTrue(favorites.addRequests.isEmpty())
        assertNull(viewModel.message.value)

        account.signedIn = true
        assertTrue(viewModel.favorite(summary))
        advanceUntilIdle()
        val request = favorites.addRequests.single()
        assertEquals(summary.gid, request.gid)
        assertEquals(summary.token, request.token)
        assertEquals(0, request.folderIndex)
        assertEquals(GalleryCardMenuMessage.Favorited, viewModel.message.value)

        favorites.onAddFavorite = { _, _, _, _ -> AppResult.Failure(AppError.Storage(detail = "db")) }
        assertTrue(viewModel.favorite(summary))
        advanceUntilIdle()
        assertEquals(
            GalleryCardMenuMessage.Failed(AppError.Storage(detail = "db")),
            viewModel.message.value,
        )
    }
}
