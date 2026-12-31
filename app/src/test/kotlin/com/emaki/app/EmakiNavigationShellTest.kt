package com.emaki.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.emaki.app.ui.EmakiApp
import com.emaki.app.ui.GalleryCardMenuCallbacks
import com.emaki.app.ui.GalleryContent
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.feature.gallery.GalleryCardMenuMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class EmakiNavigationShellTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun compactShowsDrawerMenuGalleryAndFab() {
        setShell(WindowWidthSizeClass.Compact)
        composeRule.onNodeWithTag("gallery_fab").assertExists()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
        composeRule.onNodeWithText("画廊 01").assertExists()
        // The bottom bar is gone; top-level entries stay off-canvas inside the left drawer.
        composeRule.onNodeWithTag("nav_drawer_open").assertExists().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("打开导航抽屉").assertExists()
        composeRule.onNodeWithTag("nav_item_more").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_drawer").assertIsNotDisplayed()

        openDrawer()
        composeRule.onNodeWithTag("nav_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_gallery").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("nav_item_bookmarks").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_profile").assertIsDisplayed()
        composeRule.onNodeWithText("浏览").assertExists()
        composeRule.onNodeWithText("书库").assertExists()
        composeRule.onNodeWithText("账户").assertExists()

        composeRule.onNodeWithTag("nav_item_downloads").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("downloads_screen").assertExists()
        composeRule.onNodeWithText("月下的图书馆").assertExists()
        composeRule.onNodeWithTag("nav_drawer").assertIsNotDisplayed()
        composeRule.onNodeWithTag("gallery_fab").assertDoesNotExist()
        // Downloads is a top-level destination and keeps the drawer menu affordance.
        composeRule.onNodeWithTag("nav_drawer_open").assertExists()
    }

    @Test
    fun compactDrawerSelectsSettingsAndBackPressClosesDrawerFirst() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertExists()
        composeRule.onNodeWithTag("settings_home_appearance").assertExists()

        // Drawer opens from the settings top bar too; back closes it before navigating.
        openDrawer()
        composeRule.onNodeWithTag("nav_item_settings").assertIsDisplayed().assertIsSelected()
        pressBack()
        composeRule.onNodeWithTag("nav_drawer").assertIsNotDisplayed()
        composeRule.onNodeWithTag("settings_screen").assertExists()
    }

    @Test
    fun compactPushedDetailUsesBackInsteadOfDrawerMenu() {
        setShell(WindowWidthSizeClass.Compact)
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()

        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_drawer").assertIsNotDisplayed()

        pressBack()
        composeRule.onNodeWithTag("nav_drawer_open").assertExists()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedRailSettingsOpensCanonicalTwoPane() {
        setShell(WindowWidthSizeClass.Expanded)
        composeRule.onNodeWithTag("nav_item_settings").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_screen").assertExists()
        composeRule.onNodeWithTag("settings_category_general").assertExists().assertIsSelected()
        composeRule.onNodeWithTag("settings_category_reading").assertExists()
        composeRule.onNodeWithTag("settings_category_download").assertExists()
        composeRule.onNodeWithTag("settings_category_page_general").assertExists()
    }

    @Test
    fun compactGallerySearchBarStaysInlineAndOpensFiltersWithoutNavigating() {
        setShell(WindowWidthSizeClass.Compact)
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
        composeRule.onNodeWithTag("search_submit").assertExists()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索与筛选").assertExists()
        composeRule.onNodeWithTag("gallery_fab").assertExists()

        composeRule.onNodeWithText("应用").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索与筛选").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
        composeRule.onNodeWithText("搜索历史").assertDoesNotExist()
    }

    @Test
    fun compactCardOpensDetailAndBackRestoresScrollPosition() {
        setShell(
            widthClass = WindowWidthSizeClass.Compact,
            galleryContent = staticGalleryContent(items = FakeGalleryData.items(pageIndex = 0, count = 25)),
        )
        composeRule.onNodeWithTag("gallery_grid").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("画廊 21").assertExists()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()

        composeRule.onNodeWithText("画廊 21").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=21 token=tok21 title=画廊 21 wide=false").assertExists()
        composeRule.onNodeWithText("详情返回").assertExists()

        pressBack()
        composeRule.onNodeWithText("画廊 21").assertExists()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()
        composeRule.onNodeWithTag("static_detail").assertDoesNotExist()
    }

    @Test
    fun compactDetailBackButtonReturnsToGallery() {
        setShell(WindowWidthSizeClass.Compact)
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()

        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
    }

    @Test
    fun compactDeepLinkOpensDetailAndBackReturnsToGallery() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                    deepLink = com.emaki.app.navigation.GalleryDeepLink(3101249L, "7fb0ea5a0e"),
                )
            }
        }
        composeRule.onNodeWithText("详情 gid=3101249 token=7fb0ea5a0e title= wide=false").assertExists()

        pressBack()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
        composeRule.onNodeWithTag("static_detail").assertDoesNotExist()
    }

    @Test
    fun hotStartDeepLinkOpensDetailWhenGenerationChanges() {
        var deepLink by mutableStateOf<com.emaki.app.navigation.GalleryDeepLink?>(null)
        var generation by mutableStateOf(0)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                    deepLink = deepLink,
                    deepLinkGeneration = generation,
                )
            }
        }
        composeRule.onNodeWithTag("gallery_search_input").assertExists()

        deepLink = com.emaki.app.navigation.GalleryDeepLink(3101249L, "7fb0ea5a0e")
        generation = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=3101249 token=7fb0ea5a0e title= wide=false").assertExists()

        pressBack()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()

        // Re-delivering the same link must open it again (generation, not equality, drives the push).
        generation = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=3101249 token=7fb0ea5a0e title= wide=false").assertExists()
    }

    @Test
    fun mediumUsesRailInsteadOfBottomNavigation() {
        setShell(WindowWidthSizeClass.Medium)
        val galleryItem = composeRule.onNodeWithTag("nav_item_gallery").assertExists().assertIsSelected()
            .fetchSemanticsNode().boundsInRoot
        val screen = composeRule.onAllNodesWithTag("gallery_search_input").fetchSemanticsNodes().first().boundsInRoot
        assertTrue("rail item width should stay compact", galleryItem.width <= with(composeRule.density) { 60.dp.toPx() })
        assertTrue("search content should start beside the rail", screen.left > galleryItem.right)
        composeRule.onNodeWithTag("nav_item_settings").assertExists()
        composeRule.onNodeWithTag("nav_item_popular").assertExists()
        composeRule.onNodeWithTag("nav_item_bookmarks").assertExists()
        composeRule.onNodeWithTag("nav_item_more").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_drawer").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_fab").assertExists()

        composeRule.onNodeWithTag("nav_item_popular").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("popular_screen").assertExists()
        composeRule.onNodeWithTag("popular_card_1").assertExists()
        composeRule.onNodeWithText("热门 01").assertExists()
        composeRule.onNodeWithTag("nav_item_popular").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1120dp-h460dp-xhdpi")
    fun shortWideWindowUsesRailAndKeepsExpandedContent() {
        setShell(WindowWidthSizeClass.Expanded)
        composeRule.onNodeWithTag("nav_item_more").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_drawer").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_item_gallery").assertExists().assertIsDisplayed()

        // Content keeps the width-based Expanded layout while navigation stays a visible rail.
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=true").assertExists()
        pressBack()

        composeRule.onNodeWithTag("nav_item_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertExists()
        composeRule.onNodeWithTag("settings_category_general").assertExists()
        composeRule.onNodeWithTag("settings_category_reading").assertExists()
        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()
    }

    @Test
    fun widthChangeKeepsDestinationAndSelection() {
        var widthClass by mutableStateOf(WindowWidthSizeClass.Compact)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = widthClass,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                    downloadsContent = staticDownloadsContent(),
                )
            }
        }
        openDrawer()
        composeRule.onNodeWithTag("nav_item_downloads").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_screen").assertExists()
        composeRule.onNodeWithTag("gallery_fab").assertDoesNotExist()

        composeRule.runOnUiThread { widthClass = WindowWidthSizeClass.Expanded }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("downloads_screen").assertExists()
        composeRule.onNodeWithTag("nav_item_downloads").assertIsSelected()
        composeRule.onNodeWithTag("nav_item_popular").assertExists()
        composeRule.onNodeWithTag("gallery_fab").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedGalleryOpensDetailAsPushedPageAndBackReturns() {
        setShell(WindowWidthSizeClass.Expanded)
        composeRule.onNodeWithText("画廊 01").assertExists()
        composeRule.onNodeWithTag("gallery_card_1").assertExists()
        composeRule.waitForIdle()
        // Detail only opens after clicking a gallery, not automatically beside the list.
        composeRule.onNodeWithTag("static_detail").assertDoesNotExist()

        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=true").assertExists()
        composeRule.onNodeWithTag("static_detail").assertExists()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()

        pressBack()

        composeRule.onNodeWithTag("static_detail").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_card_1").assertExists()
        composeRule.onNodeWithText("画廊 01").assertExists()
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun compactDetailOpensCommentsAndPreviewAndBackReturnsToDetail() {
        setShell(WindowWidthSizeClass.Compact)
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_open_comments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("评论 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()
        composeRule.onNodeWithTag("static_comments_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()

        composeRule.onNodeWithTag("detail_open_preview").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("预览 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()
        composeRule.onNodeWithTag("static_preview_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()

        pressBack()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
    }

    @Test
    fun detailAndPreviewThumbnailsStartReaderAtRequestedPage() {
        setShell(WindowWidthSizeClass.Compact)
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_open_reader_page_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("阅读器 gid=1 token=tok1 title=画廊 01 start=2").assertExists()
        pressBack()

        composeRule.onNodeWithTag("detail_open_preview").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("preview_open_reader_page_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("阅读器 gid=1 token=tok1 title=画廊 01 start=3").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun downloadPageThumbnailStartsReaderAtThatPage() {
        setShell(WindowWidthSizeClass.Expanded)
        composeRule.onNodeWithTag("nav_item_downloads").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_page_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("阅读器 gid=1 token=tok1 title=月下的图书馆 start=2").assertExists()
    }

    @Test
    fun detailScrollPositionIsRestoredAfterReturningFromComments() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = { params ->
                        val listState = rememberLazyListState()
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "打开评论",
                                modifier = Modifier
                                    .clickable { params.onOpenComments(params.gid, params.token, params.fallbackTitle) }
                                    .testTag("detail_open_comments"),
                            )
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_scroll_list"),
                            ) {
                                items((0 until 50).toList()) { index ->
                                    Text(
                                        text = "详情条目 $index",
                                        modifier = Modifier.testTag("detail_row_$index"),
                                    )
                                }
                            }
                        }
                    },
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                )
            }
        }
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_scroll_list").performScrollToIndex(30)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情条目 30").assertExists()
        composeRule.onNodeWithText("详情条目 0").assertDoesNotExist()

        composeRule.onNodeWithTag("detail_open_comments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("static_comments").assertExists()

        composeRule.onNodeWithTag("static_comments_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情条目 30").assertExists()
        composeRule.onNodeWithText("详情条目 0").assertDoesNotExist()
    }

    @Test
    fun commentsScrollPositionIsRestoredAfterReturningFromLogin() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = { params ->
                        val listState = rememberLazyListState()
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "评论去登录",
                                modifier = Modifier
                                    .clickable { params.onOpenLogin() }
                                    .testTag("comments_open_login"),
                            )
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("comments_scroll_list"),
                            ) {
                                items((0 until 50).toList()) { index ->
                                    Text(
                                        text = "评论条目 $index",
                                        modifier = Modifier.testTag("comment_row_$index"),
                                    )
                                }
                            }
                        }
                    },
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                )
            }
        }
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_open_comments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comments_scroll_list").performScrollToIndex(30)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("评论条目 30").assertExists()
        composeRule.onNodeWithText("评论条目 0").assertDoesNotExist()

        composeRule.onNodeWithTag("comments_open_login").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_screen").assertExists()
        pressBack()

        composeRule.onNodeWithTag("comments_scroll_list").assertExists()
        composeRule.onNodeWithText("评论条目 30").assertExists()
        composeRule.onNodeWithText("评论条目 0").assertDoesNotExist()
    }

    @Test
    fun commentsLoginRoutesToAccountPage() {
        setShell(WindowWidthSizeClass.Compact)
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_open_comments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("static_comments_login").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("account_screen").assertExists()
        composeRule.onNodeWithTag("static_comments").assertDoesNotExist()
    }

    @Test
    fun cardMenuReadOpensReaderAndDownloadFavoriteCallbacksRun() {
        val downloads = mutableListOf<Long>()
        var favoriteResult = false
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                    readerContent = staticReaderContent(),
                    cardMenuCallbacks = GalleryCardMenuCallbacks(
                        onDownload = { downloads += it.gid },
                        onFavorite = { favoriteResult },
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_download").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L), downloads)

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_favorite").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_screen").assertExists()
        pressBack()

        favoriteResult = true
        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_favorite").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_screen").assertDoesNotExist()

        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_menu_read").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("static_reader").assertExists()
        composeRule.onNodeWithTag("reader_overlay").assertExists()
        composeRule.onNodeWithTag("nav_item_gallery").assertDoesNotExist()
        composeRule.onNodeWithText("阅读器 gid=1 token=tok1 title=画廊 01 start=null").assertExists()
        pressBack()
        composeRule.onNodeWithTag("static_reader").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_item_gallery").assertExists()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
    }

    @Test
    fun cardMenuMessageBannerRendersAndDismisses() {
        var dismissals = 0
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Compact,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                    cardMenuCallbacks = GalleryCardMenuCallbacks(
                        message = GalleryCardMenuMessage.AlreadyQueued,
                        onDismissMessage = { dismissals += 1 },
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("card_action_message").assertExists()
        composeRule.onNodeWithText("该画廊已在下载队列中").assertExists()
        composeRule.onNodeWithTag("card_action_message_dismiss").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissals)
    }


    @Test
    fun compactDrawerFavoritesShowsLibraryAndCardDetailBackReturns() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_favorites").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("favorites_screen").assertExists()
        composeRule.onNodeWithTag("favorites_card_1").assertExists()

        composeRule.onNodeWithTag("favorites_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()
        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()

        pressBack()
        composeRule.onNodeWithTag("favorites_screen").assertExists()
        composeRule.onNodeWithTag("favorites_card_1").assertExists()
        openDrawer()
        composeRule.onNodeWithTag("nav_item_favorites").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun accountWebLoginOpensWebLoginRouteAndBackReturns() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_profile").performClick()
        composeRule.waitForIdle()
        // Profile is a top-level destination now: no back arrow, drawer menu stays available.
        composeRule.onNodeWithTag("account_screen").assertExists()
        composeRule.onNodeWithTag("account_back").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_drawer_open").assertExists()

        composeRule.onNodeWithTag("account_web_login").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("static_web_login").assertExists()
        composeRule.onNodeWithText("网页登录页 compact=true").assertExists()
        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()

        pressBack()
        composeRule.onNodeWithTag("account_screen").assertExists()
    }

    @Test
    fun compactDrawerHistoryOpensLibraryHistoryTabAndContinueOpensReader() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_history").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_screen").assertExists()
        composeRule.onNodeWithTag("history_screen").assertExists()
        composeRule.onNodeWithTag("history_row_1").assertExists()

        composeRule.onNodeWithTag("history_continue_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("static_reader").assertExists()
        composeRule.onNodeWithTag("nav_item_gallery").assertDoesNotExist()
        composeRule.onNodeWithText("阅读器 gid=1 token=tok1 title=月下的图书馆 start=12").assertExists()

        pressBack()
        composeRule.onNodeWithTag("history_screen").assertExists()
        openDrawer()
        composeRule.onNodeWithTag("nav_item_history").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun compactDrawerBookmarksOpensLibraryBookmarksTab() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_bookmarks").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_screen").assertExists()
        composeRule.onNodeWithTag("bookmarks_screen").assertExists()
        composeRule.onNodeWithTag("nav_drawer_open").assertExists()
        openDrawer()
        composeRule.onNodeWithTag("nav_item_bookmarks").assertIsDisplayed().assertIsSelected()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun railHistoryOpensLibraryHistoryTabAndTabSwitchShowsFavorites() {
        setShell(WindowWidthSizeClass.Medium)
        composeRule.onNodeWithTag("nav_item_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_item_history").assertIsSelected()
        composeRule.onNodeWithTag("history_screen").assertExists()
        composeRule.onNodeWithTag("history_row_1").assertExists()

        composeRule.onNodeWithTag("history_row_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=月下的图书馆 wide=false").assertExists()
        composeRule.onNodeWithTag("nav_item_history").assertIsSelected()

        pressBack()
        composeRule.onNodeWithTag("history_screen").assertExists()
        composeRule.onNodeWithTag("library_tab_favorites").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_screen").assertExists()
        composeRule.onNodeWithTag("favorites_card_1").assertExists()
    }

    @Test
    fun compactSubscriptionsTabShowsWatchedContentAndCardDetailKeepsSelection() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_subscriptions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subscriptions_screen").assertExists()
        composeRule.onNodeWithTag("subscription_tag_language:chinese").assertExists()
        composeRule.onNodeWithTag("subscriptions_card_1").assertExists()

        composeRule.onNodeWithTag("subscriptions_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=订阅 01 wide=false").assertExists()
        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()

        pressBack()
        composeRule.onNodeWithTag("subscriptions_screen").assertExists()
        openDrawer()
        composeRule.onNodeWithTag("nav_item_subscriptions").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun compactSubscriptionTagOpensSearchPrefilledWithTag() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_subscriptions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subscription_tag_open_language:chinese").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search_back").assertExists()
        composeRule.onNodeWithTag("nav_drawer_open").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("subscriptions_screen").assertExists()
        openDrawer()
        composeRule.onNodeWithTag("nav_item_subscriptions").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun compactDrawerPopularAndTopListOpenRealPagesAndBackReturns() {
        setShell(WindowWidthSizeClass.Compact)
        openDrawer()
        composeRule.onNodeWithTag("nav_item_popular").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("popular_screen").assertExists()
        composeRule.onNodeWithTag("popular_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=热门 01 wide=false").assertExists()

        pressBack()
        composeRule.onNodeWithTag("popular_screen").assertExists()
        openDrawer()
        composeRule.onNodeWithTag("nav_item_popular").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("nav_item_toplist").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toplist_screen").assertExists()
        composeRule.onNodeWithTag("toplist_card_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=4 token=tok4 title=榜单 04 wide=false").assertExists()

        pressBack()
        composeRule.onNodeWithTag("toplist_screen").assertExists()
        openDrawer()
        composeRule.onNodeWithTag("nav_item_toplist").assertIsDisplayed().assertIsSelected()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun railPopularTopListAndSubscriptionsOpenRealPagesWithSelection() {
        setShell(WindowWidthSizeClass.Medium)
        composeRule.onNodeWithTag("nav_item_popular").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("popular_screen").assertExists()
        composeRule.onNodeWithTag("nav_item_popular").assertIsSelected()
        composeRule.onNodeWithTag("popular_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=热门 01 wide=false").assertExists()
        composeRule.onNodeWithTag("nav_item_popular").assertIsSelected()
        pressBack()
        composeRule.onNodeWithTag("popular_screen").assertExists()
        composeRule.onNodeWithTag("nav_item_popular").assertIsSelected()

        composeRule.onNodeWithTag("nav_item_toplist").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toplist_screen").assertExists()
        composeRule.onNodeWithTag("nav_item_toplist").assertIsSelected()
        composeRule.onNodeWithText("画廊 · 昨日").assertExists()

        composeRule.onNodeWithTag("nav_item_subscriptions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subscriptions_screen").assertExists()
        composeRule.onNodeWithTag("nav_item_subscriptions").assertIsSelected()
    }

    private fun setShell(
        widthClass: WindowWidthSizeClass,
        galleryContent: GalleryContent = staticGalleryContent(),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = widthClass,
                    galleryContent = galleryContent,
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                    subscriptionsContent = staticSubscriptionsContent(),
                    popularContent = staticPopularContent(),
                    topListContent = staticTopListContent(),
                    readerContent = staticReaderContent(),
                    downloadsContent = staticDownloadsContent(),
                    settingsContent = staticSettingsContent(),
                )
            }
        }
    }

    private fun openDrawer() {
        composeRule.onNodeWithTag("nav_drawer_open").performClick()
        composeRule.waitForIdle()
    }

    private fun pressBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }
}
