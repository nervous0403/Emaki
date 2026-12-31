package com.emaki.feature.library

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeHistoryRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.library.FavoritesPage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class FavoritesRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun gallery(index: Int): GallerySummary = FakeGalleryData.summary(index)

    private fun folders(
        counts: Map<Int, Int> = emptyMap(),
        names: Map<Int, String> = mapOf(0 to "默认", 1 to "画集", 2 to "待读"),
    ): List<FavoriteFolder> = (0 until 10).map { index ->
        FavoriteFolder(
            index = index,
            name = names[index] ?: "Favorites $index",
            count = counts[index] ?: 0,
            updatedAt = 1_700_000_000_000L,
        )
    }

    private fun page(
        galleries: List<GallerySummary>,
        folders: List<FavoriteFolder>,
        nextCursor: String? = null,
        order: FavoriteOrder = FavoriteOrder.FAVORITED,
        selectedFolder: Int = 0,
    ): FavoritesPage = FavoritesPage(
        folders = folders,
        selectedFolder = selectedFolder,
        order = order,
        galleries = galleries,
        pagination = PageInfo(nextUrl = nextCursor?.let { "https://e-hentai.org/favorites.php?next=$it" }),
        nextCursor = nextCursor,
    )

    private fun setRoute(
        repo: FakeFavoritesRepository,
        account: FakeAccountRepository = FakeAccountRepository(signedIn = true),
        historyRepo: FakeHistoryRepository = FakeHistoryRepository(),
        bookmarksRepo: FakeBookmarksRepository = FakeBookmarksRepository(),
        onOpenGallery: (GallerySummary) -> Unit = {},
        onOpenDetail: (Long, String, String) -> Unit = { _, _, _ -> },
        onOpenReader: (Long, String, String, Int?) -> Unit = { _, _, _, _ -> },
        onOpenLogin: () -> Unit = {},
    ): FavoritesViewModel {
        val viewModel = FavoritesViewModel(repo, account)
        val historyViewModel = HistoryViewModel(historyRepo, fixedClock(), ZoneId.of("Asia/Shanghai"))
        val bookmarksViewModel = BookmarksViewModel(bookmarksRepo)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                LibraryRoute(
                    favoritesViewModel = viewModel,
                    historyViewModel = historyViewModel,
                    bookmarksViewModel = bookmarksViewModel,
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
        return viewModel
    }

    private fun fixedClock(now: Long = 1_700_000_000_000L): Clock = object : Clock {
        override fun nowEpochMillis(): Long = now
    }

    @Test
    fun signedOutFavoritesShowsLoginGuidanceAndRoutesToLogin() {
        var loginClicks = 0
        val repo = FakeFavoritesRepository()
        setRoute(
            repo = repo,
            account = FakeAccountRepository(signedIn = false),
            onOpenLogin = { loginClicks += 1 },
        )

        composeRule.onNodeWithTag("favorites_signed_out").assertExists()
        composeRule.onNodeWithText("登录后查看收藏夹").assertExists()
        assertTrue(repo.refreshRequests.isEmpty())

        composeRule.onNodeWithText("去登录").performClick()
        composeRule.waitForIdle()
        assertEquals(1, loginClicks)
    }

    @Test
    fun signedInFavoritesShowsFoldersGridOpensGalleryAndLoadsMore() {
        val folderList = folders(counts = mapOf(0 to 3, 1 to 0))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { request ->
            if (request.nextCursor == null) {
                AppResult.Success(page(listOf(gallery(1), gallery(2)), folderList, nextCursor = "2-100"))
            } else {
                AppResult.Success(page(listOf(gallery(3)), folderList))
            }
        }
        var opened: GallerySummary? = null
        setRoute(repo = repo, onOpenGallery = { opened = it })

        composeRule.onNodeWithTag("favorites_folder_0").assertExists()
        composeRule.onNodeWithTag("favorites_folder_1").assertExists()
        composeRule.onNodeWithTag("favorites_section_header").assertExists()
        composeRule.onNodeWithTag("favorites_card_1").assertExists()
        composeRule.onNodeWithTag("favorites_card_2").assertExists()
        composeRule.onNodeWithText("画廊 01").assertExists()
        composeRule.onNodeWithTag("favorites_load_more").assertExists()

        composeRule.onNodeWithTag("favorites_card_1").performClick()
        composeRule.waitForIdle()
        assertEquals(1L, opened?.gid)

        composeRule.onNodeWithTag("favorites_load_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_card_3").assertExists()
        composeRule.onNodeWithTag("favorites_load_more").assertDoesNotExist()
    }

    @Test
    fun folderChipSwitchLoadsSelectedFolderAndKeepsOtherMirror() {
        val folderList = folders(counts = mapOf(0 to 1, 1 to 1))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { request ->
            if (request.folderIndex == 1) {
                AppResult.Success(page(listOf(gallery(9)), folderList, selectedFolder = 1))
            } else {
                AppResult.Success(page(listOf(gallery(1)), folderList, selectedFolder = 0))
            }
        }
        val viewModel = setRoute(repo = repo)
        composeRule.onNodeWithTag("favorites_card_1").assertExists()

        composeRule.onNodeWithTag("favorites_folder_1").performClick()
        composeRule.waitForIdle()

        val last = repo.refreshRequests.last()
        assertEquals(1, last.folderIndex)
        assertEquals(null, last.keyword)
        assertEquals(1, viewModel.uiState.value.selectedFolder)
        composeRule.onNodeWithTag("favorites_card_9").assertExists()
        composeRule.onNodeWithTag("favorites_card_1").assertDoesNotExist()
    }

    @Test
    fun selectionDockMovesSelectedItemsAndUpdatesNotice() {
        val folderList = folders(counts = mapOf(0 to 2, 1 to 0))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1), gallery(2)), folderList)) }
        setRoute(repo = repo)

        composeRule.onNodeWithTag("favorites_select").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folio_selection_dock").assertExists()
        composeRule.onNodeWithTag("selection_dock_count").assertTextContains("已选 0 项")

        composeRule.onNodeWithTag("favorites_card_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selection_dock_count").assertTextContains("已选 1 项")

        composeRule.onNodeWithTag("favorites_move_action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_move_dialog").assertExists()
        composeRule.onNodeWithTag("favorites_move_folder_1").performClick()
        composeRule.waitForIdle()

        val request = repo.modifyRequests.single()
        assertEquals(0, request.folderIndex)
        assertEquals(listOf(2L), request.gids)
        assertEquals(1, request.targetFolder)
        composeRule.onNodeWithTag("favorites_card_2").assertDoesNotExist()
        composeRule.onNodeWithTag("folio_selection_dock").assertDoesNotExist()
        composeRule.onNodeWithText("已移动 1 项到「画集」").assertExists()
    }

    @Test
    fun selectionDeleteRequiresConfirmationBeforeRemoving() {
        val folderList = folders(counts = mapOf(0 to 2))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1), gallery(2)), folderList)) }
        setRoute(repo = repo)

        composeRule.onNodeWithTag("favorites_select").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_delete_action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_delete_dialog").assertExists()
        composeRule.onNodeWithText("取消收藏选中项？").assertExists()

        composeRule.onNodeWithTag("favorites_delete_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_delete_dialog").assertDoesNotExist()
        assertTrue(repo.modifyRequests.isEmpty())

        composeRule.onNodeWithTag("favorites_delete_action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_delete_confirm").performClick()
        composeRule.waitForIdle()

        val request = repo.modifyRequests.single()
        assertEquals(listOf(1L), request.gids)
        assertEquals(null, request.targetFolder)
        composeRule.onNodeWithTag("favorites_card_1").assertDoesNotExist()
        composeRule.onNodeWithTag("favorites_card_2").assertExists()
        composeRule.onNodeWithText("已取消收藏 1 项").assertExists()
    }

    @Test
    fun folderCreateDialogValidatesAndCreatesName() {
        val folderList = folders(counts = mapOf(0 to 2, 1 to 0))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1)), folderList)) }
        repo.onRenameFolder = { index, name ->
            repo.folders.value = repo.folders.value.map {
                if (it.index == index) it.copy(name = name) else it
            }
            AppResult.Success(Unit)
        }
        setRoute(repo = repo)

        composeRule.onNodeWithTag("favorites_folder_new").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_folder_create_menu").assertExists()
        composeRule.onNodeWithTag("favorites_create_online_folder").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_folder_dialog").assertExists()
        composeRule.onNodeWithText("新建收藏夹").assertExists()

        composeRule.onNodeWithTag("favorites_folder_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_folder_name_error").assertTextContains("收藏夹名称不能为空")
        assertTrue(repo.renameRequests.isEmpty())

        composeRule.onNodeWithTag("favorites_folder_name_input").performTextInput("新收藏")
        composeRule.onNodeWithTag("favorites_folder_submit").performClick()
        composeRule.waitForIdle()

        assertEquals(FakeFavoritesRepository.RenameRequest(1, "新收藏"), repo.renameRequests.single())
        composeRule.onNodeWithTag("favorites_folder_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("已新建收藏夹「新收藏」").assertExists()
    }

    @Test
    fun folderRenameFromMoreOverlayUpdatesFolderName() {
        val folderList = folders(counts = mapOf(0 to 2))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1)), folderList)) }
        repo.onRenameFolder = { index, name ->
            repo.folders.value = repo.folders.value.map {
                if (it.index == index) it.copy(name = name) else it
            }
            AppResult.Success(Unit)
        }
        setRoute(repo = repo)

        composeRule.onNodeWithTag("favorites_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_action_rename").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_folder_dialog").assertExists()
        composeRule.onNodeWithTag("favorites_folder_name_input").assertTextContains("默认")

        composeRule.onNodeWithTag("favorites_folder_name_input").performTextReplacement("主收藏")
        composeRule.onNodeWithTag("favorites_folder_submit").performClick()
        composeRule.waitForIdle()

        assertEquals(FakeFavoritesRepository.RenameRequest(0, "主收藏"), repo.renameRequests.single())
        composeRule.onNodeWithText("已将收藏夹重命名为「主收藏」").assertExists()
        composeRule.onAllNodesWithText("主收藏").fetchSemanticsNodes().let { nodes ->
            assertTrue(nodes.size >= 2)
        }
    }

    @Test
    fun searchFieldSubmitsKeywordAndClearsResults() {
        val folderList = folders(counts = mapOf(0 to 1))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { request ->
            if (request.keyword == "halo") {
                AppResult.Success(page(emptyList(), folderList))
            } else {
                AppResult.Success(page(listOf(gallery(1)), folderList))
            }
        }
        setRoute(repo = repo)

        composeRule.onNodeWithTag("favorites_search_input").performTextInput("halo")
        composeRule.onNodeWithTag("favorites_search_input").performImeAction()
        composeRule.waitForIdle()
        assertEquals("halo", repo.refreshRequests.last().keyword)
        composeRule.onNodeWithTag("favorites_search_empty").assertExists()
        composeRule.onNodeWithText("没有匹配的收藏").assertExists()

        composeRule.onNodeWithTag("favorites_search_clear").performClick()
        composeRule.waitForIdle()
        assertEquals(null, repo.refreshRequests.last().keyword)
        composeRule.onNodeWithTag("favorites_card_1").assertExists()
    }

    @Test
    fun offlineSnapshotShowsReadOnlyBannerAndDisablesSelection() {
        val folderList = folders(counts = mapOf(0 to 2))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.mirror.value = listOf(gallery(7), gallery(8))
        repo.onRefreshFavorites = { AppResult.Failure(AppError.Offline) }
        var opened: GallerySummary? = null
        setRoute(repo = repo, onOpenGallery = { opened = it })

        composeRule.onNodeWithTag("favorites_snapshot_banner").assertExists()
        composeRule.onNodeWithText("离线模式 · 仅显示本地快照（只读）").assertExists()
        composeRule.onNodeWithTag("favorites_select").assertIsNotEnabled()
        composeRule.onNodeWithTag("favorites_card_7").assertExists()
        composeRule.onNodeWithTag("favorites_card_8").assertExists()

        composeRule.onNodeWithTag("favorites_card_7").performClick()
        composeRule.waitForIdle()
        assertEquals(7L, opened?.gid)
        assertTrue(repo.modifyRequests.isEmpty())
    }

    @Test
    fun moreOverlayJumpsByDateAndSwitchesSortOrder() {
        val folderList = folders(counts = mapOf(0 to 1))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { request ->
            AppResult.Success(page(listOf(gallery(1)), folderList, order = request.order))
        }
        setRoute(repo = repo)

        composeRule.onNodeWithTag("favorites_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_action_date_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_jump_node_DAY_1").performClick()
        composeRule.onNodeWithTag("date_jump_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals("jump=1d", repo.refreshRequests.last().dateJump)

        composeRule.onNodeWithTag("favorites_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_action_sort_published").performClick()
        composeRule.waitForIdle()
        assertEquals(FavoriteOrder.PUBLISHED, repo.refreshRequests.last().order)
    }

    @Test
    fun localFolderChipIsFirstAndSelectsLocalItemsWithoutNetwork() {
        val localFolder = FavoriteFolder(
            index = -1,
            name = "本地收藏夹",
            count = 1,
            updatedAt = 0L,
            isLocal = true,
        )
        val folderList = listOf(localFolder) + folders(counts = mapOf(0 to 1))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = {
            AppResult.Success(page(listOf(gallery(1)), folderList))
        }
        repo.mirror.value = listOf(gallery(9))
        val viewModel = setRoute(repo = repo)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_card_1").assertExists()

        val localLeft = composeRule.onNodeWithTag("favorites_folder_-1")
            .fetchSemanticsNode().boundsInRoot.left
        val onlineLeft = composeRule.onNodeWithTag("favorites_folder_0")
            .fetchSemanticsNode().boundsInRoot.left
        assertTrue("local folder chip should render before online folders", localLeft < onlineLeft)

        val requestsBefore = repo.refreshRequests.size
        composeRule.onNodeWithTag("favorites_folder_-1").performClick()
        composeRule.waitForIdle()

        assertEquals(-1, viewModel.uiState.value.selectedFolder)
        assertTrue(viewModel.uiState.value.selectedFolderIsLocal)
        assertEquals(requestsBefore, repo.refreshRequests.size)
        composeRule.onNodeWithTag("favorites_card_9").assertExists()
        composeRule.onNodeWithTag("favorites_card_1").assertDoesNotExist()
    }

    @Test
    fun chooserCreatesLocalFolderAndShowsSpecialChip() {
        val localFolder = FavoriteFolder(
            index = -1,
            name = "本地收藏夹",
            count = 0,
            updatedAt = 0L,
            isLocal = true,
        )
        val folderList = listOf(localFolder) + folders(counts = mapOf(0 to 1))
        val repo = FakeFavoritesRepository()
        repo.folders.value = folderList
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1)), folderList)) }
        val viewModel = setRoute(repo = repo)

        composeRule.onNodeWithTag("favorites_folder_new").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_folder_create_menu").assertExists()
        composeRule.onNodeWithTag("favorites_create_local_folder").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_folder_dialog").assertExists()
        composeRule.onNodeWithText("新建本地收藏夹").assertExists()

        composeRule.onNodeWithTag("favorites_folder_name_input").performTextInput("本地画集")
        composeRule.onNodeWithTag("favorites_folder_submit").performClick()
        composeRule.waitForIdle()

        assertEquals(
            listOf(FakeFavoritesRepository.CreateLocalFolderRequest("本地画集")),
            repo.createLocalFolderRequests,
        )
        composeRule.onNodeWithTag("favorites_folder_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("已新建收藏夹「本地画集」").assertExists()
        composeRule.onNodeWithTag("favorites_folder_-2").assertExists()
        assertTrue(viewModel.uiState.value.folders.any { it.isLocal && it.index == -2 })
    }
}
