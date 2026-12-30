package com.emaki.feature.library

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.testing.FakeHistoryRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryGroupKind
import com.emaki.domain.library.ReadingProgress
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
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
class HistoryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val shanghai = ZoneId.of("Asia/Shanghai")

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private class FixedClock(var now: Long) : Clock {
        override fun nowEpochMillis(): Long = now
    }

    private fun localMillis(text: String): Long =
        LocalDateTime.parse(text).atZone(shanghai).toInstant().toEpochMilli()

    private fun entry(
        gid: Long,
        lastReadAt: Long,
        title: String = "作品 $gid",
        uploader: String = "@uploader$gid",
        readPage: Int = 0,
        totalPages: Int = 0,
        category: GalleryCategory = GalleryCategory.DOUJINSHI,
    ) = HistoryEntry(
        gid = gid,
        token = "tok$gid",
        title = title,
        category = category,
        uploader = uploader,
        readPage = readPage,
        totalPages = totalPages,
        lastReadAt = lastReadAt,
    )

    private fun now(): Long = localMillis("2026-12-24T12:00:00")

    private fun createViewModel(
        repo: FakeHistoryRepository,
        clock: Clock = FixedClock(now()),
    ) = HistoryViewModel(repo, clock, shanghai)

    @Test
    fun groupsEntriesByInjectedLocalDateAndKeepsProgress() = runTest(dispatcher.scheduler) {
        val repo = FakeHistoryRepository(
            initial = listOf(
                entry(1L, localMillis("2026-12-24T10:00:00"), readPage = 12, totalPages = 24),
                entry(2L, localMillis("2026-12-23T23:30:00"), readPage = 18, totalPages = 18),
                entry(3L, localMillis("2026-12-22T09:00:00"), readPage = 3, totalPages = 32),
            ),
        )
        val vm = createViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(3, state.allCount)
        assertEquals(
            listOf(HistoryGroupKind.TODAY, HistoryGroupKind.YESTERDAY, HistoryGroupKind.EARLIER),
            state.groups.map { it.kind },
        )
        assertEquals(
            listOf(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 22)),
            state.groups.map { it.date },
        )
        val today = state.groups[0].entries.single()
        assertEquals(12, today.readPage)
        assertEquals(24, today.totalPages)
        assertEquals(0.5f, today.progressFraction, 0f)
        assertTrue(state.groups[1].entries.single().isCompleted)
        assertEquals(3, state.groups[2].entries.single().readPage)
    }

    @Test
    fun injectedReadingProgressFlowsIntoHistoryState() = runTest(dispatcher.scheduler) {
        val clock = FixedClock(now())
        val repo = FakeHistoryRepository(clock = { clock.now })
        val vm = createViewModel(repo, clock)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.groups.isEmpty())

        repo.recordProgress(
            ReadingProgress(
                gid = 7L,
                token = "tok7",
                title = "进度作品",
                category = GalleryCategory.MANGA,
                uploader = "@artist",
                readPage = 12,
                totalPages = 24,
            ),
        )
        advanceUntilIdle()

        val progressEntry = vm.uiState.value.groups.single().entries.single()
        assertEquals(7L, progressEntry.gid)
        assertEquals(12, progressEntry.readPage)
        assertEquals(24, progressEntry.totalPages)
        assertEquals(0.5f, progressEntry.progressFraction, 0f)
        assertFalse(progressEntry.isCompleted)

        clock.now += 1_000L
        repo.recordProgress(ReadingProgress(gid = 7L, readPage = 30, totalPages = 24))
        advanceUntilIdle()
        val completed = vm.uiState.value.groups.single().entries.single()
        assertEquals(24, completed.readPage)
        assertTrue(completed.isCompleted)
        assertEquals("进度作品", completed.title)
    }

    @Test
    fun localMidnightBoundaryUsesInjectedZoneAndClock() = runTest(dispatcher.scheduler) {
        // 16:10Z is 2026-12-24 00:10 in Shanghai.
        val clock = FixedClock(java.time.Instant.parse("2026-12-23T16:10:00Z").toEpochMilli())
        val afterLocalMidnight = java.time.Instant.parse("2026-12-23T16:05:00Z").toEpochMilli()
        val beforeLocalMidnight = java.time.Instant.parse("2026-12-23T15:59:00Z").toEpochMilli()
        val repo = FakeHistoryRepository(
            initial = listOf(
                entry(1L, afterLocalMidnight),
                entry(2L, beforeLocalMidnight),
            ),
        )
        val vm = createViewModel(repo, clock)
        advanceUntilIdle()

        val groups = vm.uiState.value.groups
        assertEquals(2, groups.size)
        assertEquals(HistoryGroupKind.TODAY, groups[0].kind)
        assertEquals(LocalDate.of(2026, 12, 24), groups[0].date)
        assertEquals(listOf(1L), groups[0].entries.map { it.gid })
        assertEquals(HistoryGroupKind.YESTERDAY, groups[1].kind)
        assertEquals(LocalDate.of(2026, 12, 23), groups[1].date)
        assertEquals(listOf(2L), groups[1].entries.map { it.gid })
    }

    @Test
    fun keywordSearchFiltersOnSubmitAndClearRestores() = runTest(dispatcher.scheduler) {
        val repo = FakeHistoryRepository(
            initial = listOf(
                entry(1L, localMillis("2026-12-24T10:00:00"), title = "Moon Library", uploader = "@aoi"),
                entry(2L, localMillis("2026-12-24T09:00:00"), title = "雨夜列车", uploader = "@kaze"),
                entry(3L, localMillis("2026-12-23T09:00:00"), title = "夏日的信", uploader = "@momo"),
            ),
        )
        val vm = createViewModel(repo)
        advanceUntilIdle()

        vm.onKeywordChange("  moon ")
        assertEquals("  moon ", vm.uiState.value.keywordInput)
        assertEquals(3, vm.uiState.value.groups.sumOf { it.entries.size })

        vm.submitSearch()
        assertEquals("moon", vm.uiState.value.activeKeyword)
        val filtered = vm.uiState.value.groups.flatMap { it.entries }
        assertEquals(listOf(1L), filtered.map { it.gid })
        assertEquals(3, vm.uiState.value.allCount)

        vm.onKeywordChange("missing")
        vm.submitSearch()
        assertTrue(vm.uiState.value.groups.isEmpty())
        assertTrue(vm.uiState.value.activeFilter)

        vm.clearSearch()
        assertTrue(vm.uiState.value.keywordInput.isEmpty())
        assertTrue(vm.uiState.value.activeKeyword.isEmpty())
        assertEquals(3, vm.uiState.value.groups.sumOf { it.entries.size })
    }

    @Test
    fun dateJumpFiltersRelativeAndSeekCutoffsAndClearRestores() = runTest(dispatcher.scheduler) {
        val repo = FakeHistoryRepository(
            initial = listOf(
                entry(1L, localMillis("2026-12-24T10:00:00")),
                entry(2L, localMillis("2026-12-23T10:00:00")),
                entry(3L, localMillis("2026-12-20T10:00:00")),
                entry(4L, localMillis("2026-12-10T10:00:00")),
            ),
        )
        val vm = createViewModel(repo)
        advanceUntilIdle()

        vm.openMore()
        assertTrue(vm.uiState.value.moreOpen)
        vm.openDateJump()
        assertTrue(vm.uiState.value.dateJumpOpen)
        assertFalse(vm.uiState.value.moreOpen)

        vm.confirmDateJump("jump=1d")
        assertFalse(vm.uiState.value.dateJumpOpen)
        assertEquals(LocalDate.of(2026, 12, 23), vm.uiState.value.dateFilterStart)
        assertEquals(listOf(1L, 2L), vm.uiState.value.groups.flatMap { it.entries }.map { it.gid })

        vm.confirmDateJump("seek=2026-12-21")
        assertEquals(LocalDate.of(2026, 12, 21), vm.uiState.value.dateFilterStart)
        assertEquals(listOf(1L, 2L), vm.uiState.value.groups.flatMap { it.entries }.map { it.gid })

        vm.confirmDateJump("seek=2026-12-20")
        assertEquals(listOf(1L, 2L, 3L), vm.uiState.value.groups.flatMap { it.entries }.map { it.gid })

        vm.confirmDateJump("not-a-jump")
        assertEquals(LocalDate.of(2026, 12, 20), vm.uiState.value.dateFilterStart)
        assertEquals(3, vm.uiState.value.groups.sumOf { it.entries.size })

        vm.clearDateFilter()
        assertNull(vm.uiState.value.dateFilterStart)
        assertEquals(4, vm.uiState.value.groups.sumOf { it.entries.size })
    }

    @Test
    fun clearRequiresConfirmationAndResetsListCountAndFilters() = runTest(dispatcher.scheduler) {
        val repo = FakeHistoryRepository(
            initial = listOf(
                entry(1L, localMillis("2026-12-24T10:00:00")),
                entry(2L, localMillis("2026-12-23T10:00:00")),
            ),
        )
        val vm = createViewModel(repo)
        advanceUntilIdle()
        vm.onKeywordChange("作品")
        vm.submitSearch()
        vm.confirmDateJump("jump=1w")
        assertEquals(2, vm.uiState.value.allCount)

        vm.openClearConfirm()
        assertTrue(vm.uiState.value.clearConfirmOpen)
        vm.dismissClearConfirm()
        assertFalse(vm.uiState.value.clearConfirmOpen)
        assertEquals(0, repo.clearCalls)

        vm.openClearConfirm()
        vm.confirmClear()
        advanceUntilIdle()

        assertEquals(1, repo.clearCalls)
        val state = vm.uiState.value
        assertTrue(state.groups.isEmpty())
        assertEquals(0, state.allCount)
        assertFalse(state.clearConfirmOpen)
        assertFalse(state.clearing)
        assertTrue(state.keywordInput.isEmpty())
        assertTrue(state.activeKeyword.isEmpty())
        assertNull(state.dateFilterStart)
        assertEquals(HistoryNotice.Cleared, state.notice)
        assertTrue(repo.entries.value.isEmpty())

        vm.dismissNotice()
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun clearFailureSurfacesNoticeAndKeepsEntries() = runTest(dispatcher.scheduler) {
        val repo = FakeHistoryRepository(
            initial = listOf(entry(1L, localMillis("2026-12-24T10:00:00"))),
        )
        repo.onClear = { AppResult.Failure(AppError.Storage(detail = "db")) }
        val vm = createViewModel(repo)
        advanceUntilIdle()

        vm.openClearConfirm()
        vm.confirmClear()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(1, state.allCount)
        assertEquals(1, state.groups.sumOf { it.entries.size })
        assertFalse(state.clearing)
        assertEquals(HistoryNotice.ActionFailed(AppError.Storage(detail = "db")), state.notice)
    }
}
