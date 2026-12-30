package com.emaki.feature.library

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeSubscriptionsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.library.SubscriptionTag
import com.emaki.domain.library.SubscriptionsPage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class SubscriptionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun tag(
        namespace: String,
        name: String,
        weight: Int = 0,
        siteTagId: Long? = 100L,
    ) = SubscriptionTag(
        namespace = namespace,
        tag = name.substringAfter(':', name),
        siteTagId = siteTagId,
        name = name,
        weight = weight,
    )

    private fun watchedPage(
        page: Int,
        count: Int = 2,
        hasNext: Boolean = false,
        prefix: String = "订阅",
        hasWatchedTags: Boolean = true,
        resultCount: String? = null,
    ): SubscriptionsPage = SubscriptionsPage(
        galleries = if (count == 0) {
            emptyList()
        } else {
            (1..count).map { offset ->
                FakeGalleryData.summary(page * 25 + offset, prefix = prefix)
            }
        },
        pagination = PageInfo(
            currentPage = page + 1,
            totalPages = if (hasNext) page + 2 else page + 1,
            nextUrl = if (hasNext) "https://example.invalid/watched?page=${page + 1}" else null,
        ),
        hasWatchedTags = hasWatchedTags,
        resultCount = resultCount,
    )

    @Test
    fun signedOutUserSeesGuidanceAndLoadsAfterLogin() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(listOf(tag("language", "language:chinese", 10))) },
            watchedHandler = { page -> AppResult.Success(watchedPage(page, count = 2, resultCount = "12")) },
        )
        val vm = SubscriptionsViewModel(repo, account)
        vm.start()
        advanceUntilIdle()

        val signedOut = vm.uiState.value
        assertTrue(signedOut.accountResolved)
        assertFalse(signedOut.signedIn)
        assertTrue(signedOut.galleries.isEmpty())
        assertEquals(0, repo.refreshTagCalls)
        assertTrue(repo.watchedRequests.isEmpty())

        account.setAccountInfo(AccountInfo(status = AccountStatus.SIGNED_IN, hasStoredCookies = true))
        advanceUntilIdle()

        val signedIn = vm.uiState.value
        assertTrue(signedIn.signedIn)
        assertEquals(listOf("language:chinese"), signedIn.tags.map { it.name })
        assertEquals(2, signedIn.galleries.size)
        assertEquals("12", signedIn.headerCount)
        assertEquals(listOf(0), repo.watchedRequests)
        assertEquals(1, repo.refreshTagCalls)
    }

    @Test
    fun refreshLoadsGroupedTagsAndWatchedFeed() = runTest(dispatcher.scheduler) {
        val tags = listOf(
            tag("language", "language:chinese", 10, 3437L),
            tag("artist", "artist:aoi", 8, 1001L),
            tag("artist", "artist:kaze", 5, 1002L),
        )
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(tags) },
            watchedHandler = { page -> AppResult.Success(watchedPage(page, count = 2, hasNext = true, resultCount = "36")) },
        )
        val vm = SubscriptionsViewModel(repo, FakeAccountRepository(signedIn = true))
        vm.start()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.accountResolved)
        assertTrue(state.signedIn)
        assertFalse(state.initialLoading)
        assertFalse(state.isRefreshing)
        assertNull(state.refreshError)
        assertEquals(3, state.tags.size)
        assertEquals(listOf("language", "artist"), state.tagGroups.map { it.namespace })
        assertEquals(listOf("artist:aoi", "artist:kaze"), state.tagGroups[1].tags.map { it.name })
        assertEquals(2, state.galleries.size)
        assertEquals("36", state.headerCount)
        assertEquals(2, state.totalPages)
        assertTrue(state.hasMore)

        vm.refresh()
        advanceUntilIdle()
        assertEquals(2, repo.refreshTagCalls)
        assertEquals(listOf(0, 0), repo.watchedRequests)
        assertEquals(2, vm.uiState.value.galleries.size)
    }

    @Test
    fun loadMoreAppendsDedupedPagesAndMapsErrors() = runTest(dispatcher.scheduler) {
        val pageOne = SubscriptionsPage(
            galleries = listOf(
                FakeGalleryData.summary(2, prefix = "订阅"),
                FakeGalleryData.summary(3, prefix = "订阅"),
                FakeGalleryData.summary(4, prefix = "订阅"),
            ),
            pagination = PageInfo(currentPage = 2, totalPages = 2),
            resultCount = "36",
        )
        var pageOneResult: AppResult<SubscriptionsPage> = AppResult.Success(pageOne)
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(emptyList()) },
            watchedHandler = { page ->
                if (page == 0) {
                    AppResult.Success(watchedPage(page = 0, count = 2, hasNext = true, resultCount = "36"))
                } else {
                    pageOneResult
                }
            },
        )
        val vm = SubscriptionsViewModel(repo, FakeAccountRepository(signedIn = true))
        vm.start()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.galleries.map { it.gid })

        pageOneResult = AppResult.Failure(AppError.Timeout)
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.galleries.size)
        assertTrue(vm.uiState.value.appendError is AppError.Timeout)
        assertFalse(vm.uiState.value.appendLoading)

        pageOneResult = AppResult.Success(pageOne)
        vm.loadMore()
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(listOf(1L, 2L, 3L, 4L), state.galleries.map { it.gid })
        assertNull(state.appendError)
        assertFalse(state.hasMore)
        assertEquals(1, state.currentPage)
        assertEquals(listOf(0, 1, 1), repo.watchedRequests)
    }

    @Test
    fun addTagValidatesInputAndSubmitsTrimmedName() = runTest(dispatcher.scheduler) {
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(emptyList()) },
            addWatchedTagHandler = { name -> AppResult.Success(listOf(tag("artist", name, 10, 1001L))) },
            watchedHandler = { page -> AppResult.Success(watchedPage(page, count = 0, hasWatchedTags = false)) },
        )
        val vm = SubscriptionsViewModel(repo, FakeAccountRepository(signedIn = true))
        vm.start()
        advanceUntilIdle()

        vm.openAddDialog()
        assertNotNull(vm.uiState.value.addDialog)
        vm.submitAddTag()
        assertEquals(TagNameError.EMPTY, vm.uiState.value.addDialog?.error)
        assertTrue(repo.addRequests.isEmpty())

        vm.onTagNameChange("a".repeat(101))
        vm.submitAddTag()
        assertEquals(TagNameError.TOO_LONG, vm.uiState.value.addDialog?.error)
        assertTrue(repo.addRequests.isEmpty())

        vm.onTagNameChange("  artist:aoi  ")
        assertNull(vm.uiState.value.addDialog?.error)
        vm.submitAddTag()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(listOf("artist:aoi"), repo.addRequests)
        assertNull(state.addDialog)
        assertFalse(state.mutating)
        assertEquals(listOf("artist:aoi"), state.tags.map { it.name })
        assertEquals(SubscriptionsNotice.Subscribed("artist:aoi"), state.notice)
    }

    @Test
    fun addTagFailureKeepsDialogWithInlineErrorAndAuthRequirementSignsOut() = runTest(dispatcher.scheduler) {
        var result: AppResult<List<SubscriptionTag>> = AppResult.Failure(AppError.Parse(pageType = "user_tags"))
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(emptyList()) },
            addWatchedTagHandler = { result },
            watchedHandler = { page -> AppResult.Success(watchedPage(page, count = 0)) },
        )
        val vm = SubscriptionsViewModel(repo, FakeAccountRepository(signedIn = true))
        vm.start()
        advanceUntilIdle()
        vm.openAddDialog()
        vm.onTagNameChange("artist:aoi")
        vm.submitAddTag()
        advanceUntilIdle()

        val failed = vm.uiState.value
        assertFalse(failed.mutating)
        assertNotNull(failed.addDialog)
        assertTrue(failed.addDialog?.serverError is AppError.Parse)
        assertNull(failed.notice)

        result = AppResult.Failure(AppError.AuthRequired())
        vm.submitAddTag()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.signedIn)
        assertNull(vm.uiState.value.addDialog)
        assertTrue(vm.uiState.value.tags.isEmpty())
    }

    @Test
    fun removeTagUpdatesMirrorAndNoticeAndFailureKeepsTags() = runTest(dispatcher.scheduler) {
        val initialTag = tag("language", "language:chinese", 10, 3437L)
        var removeResult: AppResult<List<SubscriptionTag>> = AppResult.Success(emptyList())
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(listOf(initialTag)) },
            removeWatchedTagHandler = { removeResult },
            watchedHandler = { page -> AppResult.Success(watchedPage(page, count = 1)) },
        )
        val vm = SubscriptionsViewModel(repo, FakeAccountRepository(signedIn = true))
        vm.start()
        advanceUntilIdle()
        assertEquals(listOf("language:chinese"), vm.uiState.value.tags.map { it.name })

        removeResult = AppResult.Failure(AppError.Http(500))
        vm.removeTag(initialTag)
        advanceUntilIdle()
        assertEquals(listOf("language:chinese"), vm.uiState.value.tags.map { it.name })
        assertTrue(vm.uiState.value.notice is SubscriptionsNotice.ActionFailed)
        assertFalse(vm.uiState.value.mutating)

        removeResult = AppResult.Success(emptyList())
        vm.removeTag(initialTag)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.tags.isEmpty())
        assertEquals(SubscriptionsNotice.Unsubscribed("language:chinese"), vm.uiState.value.notice)
        assertEquals(listOf(initialTag, initialTag), repo.removeRequests.take(2))
    }

    @Test
    fun refreshFailureKeepsExistingContentAndAuthRequiredReturnsToGuidance() = runTest(dispatcher.scheduler) {
        var watchedResult: AppResult<SubscriptionsPage> = AppResult.Success(watchedPage(0, count = 2))
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(listOf(tag("language", "language:chinese"))) },
            watchedHandler = { watchedResult },
        )
        val vm = SubscriptionsViewModel(repo, FakeAccountRepository(signedIn = true))
        vm.start()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.galleries.size)

        watchedResult = AppResult.Failure(AppError.Timeout)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.galleries.size)
        assertTrue(vm.uiState.value.refreshError is AppError.Timeout)
        assertFalse(vm.uiState.value.isRefreshing)

        watchedResult = AppResult.Failure(AppError.AuthRequired())
        vm.refresh()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.signedIn)
        assertTrue(vm.uiState.value.galleries.isEmpty())
        assertTrue(vm.uiState.value.tags.isEmpty())
        assertNull(vm.uiState.value.refreshError)
    }

    @Test
    fun emptyWatchedFeedFlagsNoWatchedTagsAndDismissesNotice() = runTest(dispatcher.scheduler) {
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(emptyList()) },
            watchedHandler = { page -> AppResult.Success(watchedPage(page, count = 0, hasWatchedTags = false)) },
        )
        val vm = SubscriptionsViewModel(repo, FakeAccountRepository(signedIn = true))
        vm.start()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.hasWatchedTags)
        assertTrue(state.galleries.isEmpty())
        assertTrue(state.tags.isEmpty())
        assertFalse(state.initialLoading)

        vm.dismissNotice()
        assertNull(vm.uiState.value.notice)
    }
}
