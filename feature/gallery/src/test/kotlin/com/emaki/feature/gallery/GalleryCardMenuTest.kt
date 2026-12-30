package com.emaki.feature.gallery

import android.app.Application
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryCardMenuTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun longPressCardCopiesTitleAndLink() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 4)
        setGallery(items)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu").assertExists()
        composeRule.onNodeWithText("复制标题").assertExists()
        composeRule.onNodeWithText("复制链接").assertExists()
        composeRule.onNodeWithText("阅读").assertExists()
        composeRule.onNodeWithText("下载").assertExists()
        composeRule.onNodeWithText("收藏").assertExists()

        composeRule.onNodeWithTag("card_menu_copy_title").performClick()
        composeRule.waitForIdle()
        assertEquals("画廊 01", clipboardText())
        composeRule.onNodeWithTag("card_menu").assertDoesNotExist()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_copy_link").performClick()
        composeRule.waitForIdle()
        assertEquals("https://e-hentai.org/g/1/tok1/", clipboardText())

        composeRule.onNodeWithTag("gallery_grid").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu").assertDoesNotExist()
    }

    @Test
    fun longPressMenuDispatchesReadDownloadFavoriteAndShortClickStillOpens() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 4)
        val actions = mutableListOf<Pair<Long, GalleryCardMenuAction>>()
        val opened = mutableListOf<Long>()
        setGallery(items, onMenuAction = { summary, action -> actions += summary.gid to action }, onOpen = { opened += it.gid })
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_read").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_2").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_download").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_2").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_favorite").performClick()
        composeRule.waitForIdle()

        assertEquals(
            listOf(
                1L to GalleryCardMenuAction.READ,
                2L to GalleryCardMenuAction.DOWNLOAD,
                2L to GalleryCardMenuAction.FAVORITE,
            ),
            actions,
        )
        assertTrue(opened.isEmpty())

        composeRule.onNodeWithTag("gallery_card_1").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L), opened)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedCardAlsoOpensLongPressMenu() {
        val actions = mutableListOf<Pair<Long, GalleryCardMenuAction>>()
        setGallery(
            items = FakeGalleryData.items(pageIndex = 0, count = 4),
            expanded = true,
            onMenuAction = { summary, action -> actions += summary.gid to action },
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_3").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_read").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(3L to GalleryCardMenuAction.READ), actions)
    }

    @Test
    fun detailPreviewTileLongPressShowsMenuAndShortClickOpensReaderAtPage() {
        val detail = FakeGalleryData.detail(gid = 6L, token = "tok6", title = "预览测试")
        val menuActions = mutableListOf<GalleryCardMenuAction>()
        val readerPages = mutableListOf<Int>()
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailScreen(
                    state = GalleryDetailUiState(
                        gid = 6L,
                        token = "tok6",
                        status = GalleryDetailStatus.Content(detail),
                    ),
                    fallbackTitle = "",
                    wide = false,
                    actions = GalleryDetailActions(
                        onOpenReaderAtPage = { readerPages += it },
                        onCardMenuAction = { menuActions += it },
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_preview_1").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_copy_title").assertExists()
        composeRule.onNodeWithTag("card_menu_copy_link").performClick()
        composeRule.waitForIdle()
        assertEquals("https://e-hentai.org/g/6/tok6/", clipboardText())
        assertTrue(menuActions.isEmpty())
        assertTrue(readerPages.isEmpty())

        composeRule.onNodeWithTag("detail_preview_2").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_read").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(GalleryCardMenuAction.READ), menuActions)

        composeRule.onNodeWithTag("detail_preview_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1), readerPages)
        assertEquals(1, menuActions.size)
    }

    @Test
    fun detailRouteWiresPreviewMenuToReadDownloadAndFavorite() {
        val detail = FakeGalleryData.detail(gid = 8L, token = "tok8", title = "联动测试")
        val galleryRepo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val downloads = FakeDownloadRepository()
        val favorites = FakeFavoritesRepository()
        val openedReader = mutableListOf<GalleryDetail>()
        val viewModel = createDetailViewModel(
            galleryRepository = galleryRepo,
            downloadRepository = downloads,
            favoritesRepository = favorites,
            accountRepository = FakeAccountRepository(signedIn = true),
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = 8L,
                    token = "tok8",
                    callbacks = GalleryDetailCallbacks(onOpenReader = { openedReader += it }),
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("detail_preview_1").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("detail_preview_1").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_download").performClick()
        composeRule.waitUntil(5_000) { downloads.requests.size == 1 }

        composeRule.onNodeWithTag("detail_preview_1").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_read").performClick()
        composeRule.waitForIdle()
        assertEquals("联动测试", openedReader.single().title)

        composeRule.onNodeWithTag("detail_preview_1").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_favorite").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("选择收藏夹").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun longPressCardInExpandedLayoutDispatchesMenuAction() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 4)
        val actions = mutableListOf<Pair<Long, GalleryCardMenuAction>>()
        setGallery(items, expanded = true, onMenuAction = { summary, action -> actions += summary.gid to action })
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu").assertExists()
        composeRule.onNodeWithTag("card_menu_download").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(1L to GalleryCardMenuAction.DOWNLOAD), actions)
    }

    @Test
    fun longPressMenuShowsOriginalPreviewTagLinksByDefaultAndOpenInBrowser() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 4)
        var submitted: String? = null
        setGallery(
            items = items,
            tagTranslations = FakeTagTranslations,
            searchActions = GallerySearchActions(onSubmitSearch = { submitted = it }),
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_tags").assertExists()
        composeRule.onNodeWithTag("card_menu_tag_language:chinese").assertExists()
        composeRule.onNodeWithText("chinese").assertExists()
        composeRule.onNodeWithText("汉语").assertDoesNotExist()
        composeRule.onNodeWithTag("card_menu_open_browser").assertExists()

        composeRule.onNodeWithTag("card_menu_tag_language:chinese").performClick()
        composeRule.waitForIdle()
        assertEquals("language:chinese", submitted)
        composeRule.onNodeWithTag("card_menu").assertDoesNotExist()
    }

    @Test
    fun longPressMenuPreviewTagsShowChineseWhenChineseModeIsSelected() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 4)
        setGallery(
            items = items,
            tagTranslations = FakeTagTranslations,
            tagDisplayMode = TagDisplayMode.CHINESE,
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_tag_language:chinese").assertExists()
        composeRule.onNodeWithText("汉语").assertExists()
        composeRule.onNodeWithText("chinese").assertDoesNotExist()
    }

    @Test
    fun longPressMenuPreviewTagsShowBothWhenBothModeIsSelected() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 4)
        setGallery(
            items = items,
            tagTranslations = FakeTagTranslations,
            tagDisplayMode = TagDisplayMode.BOTH,
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_tag_language:chinese").assertExists()
        composeRule.onNodeWithText("汉语(chinese)").assertExists()
    }

    @Test
    fun cardActionMessageBannerShowsResultAndInvokesDismiss() {
        var dismissed = 0
        var message by mutableStateOf<GalleryCardMenuMessage>(GalleryCardMenuMessage.Enqueued)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                Box(modifier = Modifier.fillMaxSize()) {
                    FolioToastHost(
                        message = galleryCardActionToastMessage(message),
                        placement = FolioToastPlacement.TopCenter,
                        onDismiss = { dismissed += 1 },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("card_action_message").assertExists()
        composeRule.onNodeWithText("已加入下载队列").assertExists()
        composeRule.onNodeWithTag("card_action_message_dismiss").performClick()
        assertEquals(1, dismissed)

        composeRule.runOnIdle { message = GalleryCardMenuMessage.Failed(AppError.Timeout) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("操作失败：请求超时，请稍后重试。").assertExists()
    }

    private fun setGallery(
        items: List<com.emaki.domain.gallery.GallerySummary>,
        expanded: Boolean = false,
        onMenuAction: (com.emaki.domain.gallery.GallerySummary, GalleryCardMenuAction) -> Unit = { _, _ -> },
        onOpen: (com.emaki.domain.gallery.GallerySummary) -> Unit = {},
        tagTranslations: TagTranslations = EmptyTagTranslations,
        tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
        searchActions: GallerySearchActions = GallerySearchActions(),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryScreen(
                    state = GalleryScreenState(
                        items = items,
                        listStatus = GalleryListStatus.Content,
                        totalPages = 1,
                    ),
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = onOpen,
                    onJumpToPage = {},
                    onCardMenuAction = onMenuAction,
                    compact = !expanded,
                    expanded = expanded,
                    searchActions = searchActions,
                    tagTranslations = tagTranslations,
                    tagDisplayMode = tagDisplayMode,
                )
            }
        }
    }

    private fun clipboardText(): String {
        val clipboard = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(ClipboardManager::class.java)
        return clipboard.primaryClip?.getItemAt(0)?.text.toString()
    }
}
