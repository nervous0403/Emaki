package com.emaki.feature.library

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.emaki.core.common.time.Clock
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeHistoryRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.HistoryEntry
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class LibraryTabsRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val shanghai = ZoneId.of("Asia/Shanghai")
    private val fixedNow = localMillis("2026-12-24T12:00:00")

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class Harness(
        val favorites: FavoritesViewModel,
        val history: HistoryViewModel,
        val bookmarks: BookmarksViewModel,
    )

    private class FixedClock(private val now: Long) : Clock {
        override fun nowEpochMillis(): Long = now
    }

    private fun localMillis(text: String): Long =
        LocalDateTime.parse(text).atZone(shanghai).toInstant().toEpochMilli()

    private fun historyEntry(
        gid: Long,
        lastReadAt: Long = localMillis("2026-12-24T10:00:00"),
        title: String = "作品 $gid",
        readPage: Int = 0,
        totalPages: Int = 0,
    ) = HistoryEntry(
        gid = gid,
        token = "tok$gid",
        title = title,
        category = GalleryCategory.DOUJINSHI,
        uploader = "@uploader$gid",
        readPage = readPage,
        totalPages = totalPages,
        lastReadAt = lastReadAt,
    )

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

    private fun historyRepo(vararg entries: HistoryEntry): FakeHistoryRepository =
        FakeHistoryRepository(initial = entries.toList(), clock = { fixedNow })

    private fun setRoute(
        favoritesRepo: FakeFavoritesRepository = FakeFavoritesRepository(),
        account: FakeAccountRepository = FakeAccountRepository(signedIn = true),
        historyRepo: FakeHistoryRepository = FakeHistoryRepository(clock = { fixedNow }),
        bookmarksRepo: FakeBookmarksRepository = FakeBookmarksRepository(),
        onOpenGallery: (GallerySummary) -> Unit = {},
        onOpenDetail: (Long, String, String) -> Unit = { _, _, _ -> },
        onOpenReader: (Long, String, String, Int?) -> Unit = { _, _, _, _ -> },
        onOpenLogin: () -> Unit = {},
    ): Harness {
        val favorites = FavoritesViewModel(favoritesRepo, account)
        val history = HistoryViewModel(historyRepo, FixedClock(fixedNow), shanghai)
        val bookmarks = BookmarksViewModel(bookmarksRepo)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                LibraryRoute(
                    favoritesViewModel = favorites,
                    historyViewModel = history,
                    bookmarksViewModel = bookmarks,
                    onOpenGallery = onOpenGallery,
                    onOpenDetail = onOpenDetail,
                    onOpenReader = onOpenReader,
                    onOpenLogin = onOpenLogin,
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.waitForIdle()
        return Harness(favorites, history, bookmarks)
    }

    @Test
    fun libraryTabsShowCountsSwitchAndKeepSelection() {
        val favoritesRepo = FakeFavoritesRepository().apply {
            folders.value = listOf(FavoriteFolder(index = 0, name = "默认", count = 36, updatedAt = 1_700_000_000_000L))
        }
        val historyRepo = historyRepo(
            historyEntry(1L),
            historyEntry(2L),
            historyEntry(3L),
        )
        val bookmarksRepo = FakeBookmarksRepository().apply {
            items.value = listOf(bookmark(7L), bookmark(8L))
        }
        setRoute(favoritesRepo = favoritesRepo, historyRepo = historyRepo, bookmarksRepo = bookmarksRepo)

        composeRule.onNodeWithTag("library_tab_favorites").assertIsSelected()
        composeRule.onNodeWithTag("favorites_screen").assertExists()
        composeRule.onNodeWithTag("library_tab_favorites").assertTextContains("36")
        composeRule.onNodeWithTag("library_tab_history").assertTextContains("3")
        composeRule.onNodeWithTag("library_tab_bookmarks").assertTextContains("2")

        composeRule.onNodeWithTag("library_tab_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_history").assertIsSelected()
        composeRule.onNodeWithTag("history_screen").assertExists()
        composeRule.onNodeWithTag("history_row_1").assertExists()

        composeRule.onNodeWithTag("library_tab_bookmarks").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_bookmarks").assertIsSelected()
        composeRule.onNodeWithTag("bookmarks_screen").assertExists()
        composeRule.onNodeWithTag("bookmark_group_7").assertExists()
        composeRule.onNodeWithTag("bookmark_row_7_1").assertExists()

        composeRule.onNodeWithTag("library_tab_favorites").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_screen").assertExists()
        composeRule.onNodeWithTag("history_screen").assertDoesNotExist()
    }

    @Test
    fun historyTabShowsGroupedProgressRowsAndOpensDetailAndReader() {
        val historyRepo = historyRepo(
            historyEntry(
                gid = 1L,
                lastReadAt = localMillis("2026-12-24T10:00:00"),
                title = "今日作品",
                readPage = 12,
                totalPages = 24,
            ),
            historyEntry(
                gid = 2L,
                lastReadAt = localMillis("2026-12-23T23:00:00"),
                title = "昨日作品",
                readPage = 18,
                totalPages = 18,
            ),
            historyEntry(
                gid = 3L,
                lastReadAt = localMillis("2026-12-22T08:00:00"),
                title = "更早作品",
                readPage = 3,
                totalPages = 32,
            ),
        )
        var openedDetail: Triple<Long, String, String>? = null
        var openedReader: List<Any?>? = null
        setRoute(
            historyRepo = historyRepo,
            onOpenDetail = { gid, token, title -> openedDetail = Triple(gid, token, title) },
            onOpenReader = { gid, token, title, page -> openedReader = listOf(gid, token, title, page) },
        )
        composeRule.onNodeWithTag("library_tab_history").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("今天 · 2026-12-24").assertExists()
        composeRule.onNodeWithText("昨天 · 2026-12-23").assertExists()
        composeRule.onNodeWithText("2026-12-22").assertExists()
        composeRule.onNodeWithText("今日作品").assertExists()
        composeRule.onNodeWithText("12 / 24").assertExists()
        composeRule.onNodeWithText("18 / 18").assertExists()
        composeRule.onNodeWithText("3 / 32").assertExists()

        composeRule.onNodeWithTag("history_row_1").performClick()
        composeRule.waitForIdle()
        assertEquals(Triple(1L, "tok1", "今日作品"), openedDetail)

        composeRule.onNodeWithTag("history_continue_2").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(2L, "tok2", "昨日作品", 18), openedReader)
    }

    @Test
    fun historySearchAndDateFilterNarrowListAndCanBeCleared() {
        val historyRepo = historyRepo(
            historyEntry(1L, localMillis("2026-12-24T10:00:00"), title = "Moon Library"),
            historyEntry(2L, localMillis("2026-12-23T10:00:00"), title = "昨日作品"),
            historyEntry(3L, localMillis("2026-12-22T10:00:00"), title = "更早作品"),
            historyEntry(4L, localMillis("2026-12-10T10:00:00"), title = "雨夜列车"),
        )
        val harness = setRoute(historyRepo = historyRepo)
        composeRule.onNodeWithTag("library_tab_history").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("history_search_input").performTextInput("雨")
        composeRule.onNodeWithTag("history_search_input").performImeAction()
        composeRule.waitForIdle()
        assertEquals("雨", harness.history.uiState.value.activeKeyword)
        composeRule.onNodeWithTag("history_row_4").assertExists()
        composeRule.onNodeWithTag("history_row_1").assertDoesNotExist()
        composeRule.onNodeWithText("雨夜列车").assertExists()

        composeRule.onNodeWithTag("history_search_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_row_1").assertExists()
        composeRule.onNodeWithTag("history_row_4").assertExists()

        composeRule.onNodeWithTag("history_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_action_date_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_jump_node_DAY_1").performClick()
        composeRule.onNodeWithTag("date_jump_confirm").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("仅显示 2026-12-23 起的历史").assertExists()
        composeRule.onNodeWithTag("history_row_1").assertExists()
        composeRule.onNodeWithTag("history_row_2").assertExists()
        composeRule.onNodeWithTag("history_row_3").assertDoesNotExist()
        composeRule.onNodeWithTag("history_row_4").assertDoesNotExist()

        composeRule.onNodeWithTag("history_filter_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("仅显示 2026-12-23 起的历史").assertDoesNotExist()
        composeRule.onNodeWithTag("history_row_3").assertExists()
        composeRule.onNodeWithTag("history_row_4").assertExists()

        composeRule.onNodeWithTag("history_search_input").performTextInput("missing")
        composeRule.onNodeWithTag("history_search_input").performImeAction()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_search_empty").assertExists()
        composeRule.onAllNodesWithText("没有匹配的历史记录").fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
    }

    @Test
    fun historyClearRequiresConfirmationAndSyncsListAndTabCount() {
        val historyRepo = historyRepo(
            historyEntry(1L, title = "今日作品"),
            historyEntry(2L, localMillis("2026-12-23T10:00:00"), title = "昨日作品"),
        )
        val harness = setRoute(historyRepo = historyRepo)
        composeRule.onNodeWithTag("library_tab_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_row_1").assertExists()

        composeRule.onNodeWithTag("history_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_clear_dialog").assertExists()
        composeRule.onNodeWithTag("history_clear_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_clear_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("history_row_1").assertExists()
        assertEquals(0, historyRepo.clearCalls)

        composeRule.onNodeWithTag("history_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_clear_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(1, historyRepo.clearCalls)
        assertTrue(historyRepo.entries.value.isEmpty())
        assertEquals(0, harness.history.uiState.value.allCount)
        composeRule.onNodeWithTag("history_empty").assertExists()
        composeRule.onNodeWithText("已清空全部历史记录").assertExists()
        assertTrue(composeRule.onAllNodesWithText("0").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun bookmarksTabListsRemovesAndClearsWithCountSync() {
        val bookmarksRepo = FakeBookmarksRepository().apply {
            items.value = listOf(bookmark(7L, title = "雨夜列车"), bookmark(8L, title = "夏日的信"))
        }
        val harness = setRoute(bookmarksRepo = bookmarksRepo)
        composeRule.onNodeWithTag("library_tab_bookmarks").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_row_7_1").assertExists()
        composeRule.onNodeWithTag("bookmark_row_8_1").assertExists()
        composeRule.onNodeWithText("夏日的信").assertExists()

        composeRule.onNodeWithTag("bookmark_remove_7_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_row_7_1").assertDoesNotExist()
        composeRule.onNodeWithTag("bookmark_row_8_1").assertExists()
        composeRule.onNodeWithText("已移除书签").assertExists()
        assertEquals(listOf(8L), harness.bookmarks.uiState.value.items.map { it.gid })
        assertEquals(listOf(8L), bookmarksRepo.saved.map { it.gid })

        composeRule.onNodeWithTag("bookmarks_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmarks_clear_dialog").assertExists()
        composeRule.onNodeWithTag("bookmarks_clear_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_row_8_1").assertExists()

        composeRule.onNodeWithTag("bookmarks_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmarks_clear_confirm").performClick()
        composeRule.waitForIdle()

        assertTrue(bookmarksRepo.saved.isEmpty())
        assertTrue(harness.bookmarks.uiState.value.items.isEmpty())
        composeRule.onNodeWithTag("bookmarks_empty").assertExists()
        composeRule.onNodeWithText("已清空全部书签").assertExists()
    }

    @Test
    fun bookmarksAreGroupedByGalleryWithPageRowsAndOpenReader() {
        val bookmarksRepo = FakeBookmarksRepository().apply {
            items.value = listOf(
                bookmark(7L, title = "雨夜列车", page = 12, createdAt = 1_000L),
                bookmark(7L, title = "雨夜列车", page = 3, createdAt = 2_000L),
                bookmark(8L, title = "夏日的信", page = 1, createdAt = 3_000L),
            )
        }
        val openedReader = mutableListOf<List<Any?>>()
        setRoute(
            bookmarksRepo = bookmarksRepo,
            onOpenReader = { gid, token, title, page ->
                openedReader += listOf(gid, token, title, page)
            },
        )
        composeRule.onNodeWithTag("library_tab_bookmarks").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bookmark_group_7").assertExists()
        composeRule.onNodeWithTag("bookmark_group_8").assertExists()
        composeRule.onNodeWithTag("bookmark_row_7_3").assertExists()
        composeRule.onNodeWithTag("bookmark_row_7_12").assertExists()
        composeRule.onNodeWithTag("bookmark_row_8_1").assertExists()
        composeRule.onNodeWithText("雨夜列车").assertExists()
        composeRule.onNodeWithText("2 个书签").assertExists()
        val page3 = composeRule.onNodeWithTag("bookmark_row_7_3").fetchSemanticsNode().boundsInRoot
        val page12 = composeRule.onNodeWithTag("bookmark_row_7_12").fetchSemanticsNode().boundsInRoot
        assertTrue("bookmarks inside a gallery should be ordered by page", page3.bottom <= page12.top + 1f)

        composeRule.onNodeWithTag("bookmark_row_7_12").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(listOf(7L, "tok7", "雨夜列车", 12)), openedReader)

        composeRule.onNodeWithTag("bookmark_remove_7_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_row_7_3").assertDoesNotExist()
        composeRule.onNodeWithTag("bookmark_row_7_12").assertExists()
        composeRule.onNodeWithTag("bookmark_row_8_1").assertExists()
    }

    @Test
    fun bookmarkRowOpensReaderAtBookmarkedPageInsteadOfDetail() {
        val bookmarksRepo = FakeBookmarksRepository().apply {
            items.value = listOf(
                bookmark(7L, title = "雨夜列车", page = 12),
                bookmark(8L, title = "夏日的信", page = 1),
            )
        }
        var openedDetail: Triple<Long, String, String>? = null
        val openedReader = mutableListOf<List<Any?>>()
        setRoute(
            bookmarksRepo = bookmarksRepo,
            onOpenDetail = { gid, token, title -> openedDetail = Triple(gid, token, title) },
            onOpenReader = { gid, token, title, page ->
                openedReader += listOf(gid, token, title, page)
            },
        )
        composeRule.onNodeWithTag("library_tab_bookmarks").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bookmark_row_7_12").performClick()
        composeRule.waitForIdle()
        assertNull(openedDetail)
        assertEquals(listOf(listOf(7L, "tok7", "雨夜列车", 12)), openedReader)

        composeRule.onNodeWithTag("bookmark_row_8_1").performClick()
        composeRule.waitForIdle()
        assertNull(openedDetail)
        assertEquals(listOf(8L, "tok8", "夏日的信", 1), openedReader.last())
    }

    @Test
    fun bookmarkSavedFromDetailWriterAppearsInBookmarksTab() {
        val bookmarksRepo = FakeBookmarksRepository()
        val harness = setRoute(bookmarksRepo = bookmarksRepo)
        composeRule.onNodeWithTag("library_tab_bookmarks").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmarks_empty").assertExists()

        runBlocking { bookmarksRepo.save(bookmark(9L, title = "详情加入")) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bookmarks_empty").assertDoesNotExist()
        composeRule.onNodeWithTag("bookmark_group_9").assertExists()
        composeRule.onNodeWithTag("bookmark_row_9_1").assertExists()
        composeRule.onNodeWithText("详情加入").assertExists()
        assertEquals(listOf(9L), harness.bookmarks.uiState.value.items.map { it.gid })
    }

    @Test
    fun emptyHistoryAndBookmarksShowEmptyStates() {
        setRoute()
        composeRule.onNodeWithTag("library_tab_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_empty").assertExists()
        composeRule.onNodeWithText("暂无阅读历史").assertExists()

        composeRule.onNodeWithTag("library_tab_bookmarks").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmarks_empty").assertExists()
        composeRule.onNodeWithText("暂无书签").assertExists()
        assertNull(composeRule.onAllNodesWithText("已清空全部书签").fetchSemanticsNodes().firstOrNull())
    }

    @Test
    fun libraryTabSelectionSurvivesStateRestore() {
        val favoritesRepo = FakeFavoritesRepository()
        val historyRepo = historyRepo(historyEntry(1L, title = "今日作品"))
        val bookmarksRepo = FakeBookmarksRepository()
        val favorites = FavoritesViewModel(favoritesRepo, FakeAccountRepository(signedIn = true))
        val history = HistoryViewModel(historyRepo, FixedClock(fixedNow), shanghai)
        val bookmarks = BookmarksViewModel(bookmarksRepo)
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                LibraryRoute(
                    favoritesViewModel = favorites,
                    historyViewModel = history,
                    bookmarksViewModel = bookmarks,
                    onOpenGallery = {},
                    onOpenDetail = { _, _, _ -> },
                    onOpenReader = { _, _, _, _ -> },
                    onOpenLogin = {},
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_screen").assertExists()
        composeRule.onNodeWithTag("history_row_1").assertExists()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("history_screen").assertExists()
        composeRule.onNodeWithTag("library_tab_history").assertIsSelected()
        composeRule.onNodeWithTag("history_row_1").assertExists()
    }

    @Test
    fun largeHistoryListScrollsLazilyToLastEntry() {
        val base = localMillis("2026-12-24T10:00:00")
        val entries = (1..120).map { index ->
            historyEntry(
                gid = index.toLong(),
                lastReadAt = base - index * 60_000L,
                title = "作品 $index",
                readPage = 1,
                totalPages = 10,
            )
        }
        setRoute(historyRepo = FakeHistoryRepository(initial = entries, clock = { fixedNow }))
        composeRule.onNodeWithTag("library_tab_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_row_1").assertExists()
        composeRule.onNodeWithTag("history_row_120").assertDoesNotExist()

        composeRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("history_row_120"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_row_120").assertExists()
    }
}
