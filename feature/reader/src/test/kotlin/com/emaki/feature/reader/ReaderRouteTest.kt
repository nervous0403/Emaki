package com.emaki.feature.reader

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.reader.OriginalImage
import com.emaki.domain.reader.PageImageMime
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class ReaderRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setRoute(
        harness: ReaderTestHarness = ReaderTestHarness.withPages(pages = 5),
        startPage: Int? = null,
        imageExporter: ReaderImageExporter = FakeReaderImageExporter(),
        resultRegistryOwner: ActivityResultRegistryOwner? = null,
        onBack: () -> Unit = {},
    ): ReaderTestHarness {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                val content: @androidx.compose.runtime.Composable () -> Unit = {
                    ReaderRoute(
                        viewModel = harness.viewModel,
                        gid = 1L,
                        token = "tok1",
                        title = "月下的图书馆",
                        startPage = startPage,
                        onBack = onBack,
                        hudAutoHideMillis = Long.MAX_VALUE,
                        noticeAutoDismissMillis = Long.MAX_VALUE,
                        imageExporter = imageExporter,
                    )
                }
                if (resultRegistryOwner != null) {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides resultRegistryOwner) {
                        content()
                    }
                } else {
                    content()
                }
            }
        }
        composeRule.waitForIdle()
        return harness
    }

    private fun dismissGuide() {
        composeRule.onNodeWithTag("reader_guide_start").performClick()
        composeRule.waitForIdle()
    }

    private fun clickPageZone(fractionX: Float) {
        composeRule.onNodeWithTag("reader_pager").performTouchInput {
            click(Offset(width * fractionX, height / 2f))
        }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
    }

    @Test
    fun hudIndicatorTogglesOnCenterTapAndTurnsPagesWithTapZones() {
        val harness = setRoute()
        assertTrue(harness.viewModel.uiState.value.guideVisible)
        composeRule.onNodeWithTag("reader_guide").assertExists()
        dismissGuide()
        composeRule.onNodeWithTag("reader_guide").assertDoesNotExist()

        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("1 / 5")
        composeRule.onNodeWithTag("reader_capsule").assertExists()
        composeRule.onNodeWithTag("reader_tool_settings").assertExists()

        clickPageZone(0.5f)
        composeRule.onNodeWithTag("reader_capsule").assertDoesNotExist()
        clickPageZone(0.5f)
        composeRule.onNodeWithTag("reader_capsule").assertExists()

        // RTL is the default: left tap advances, right tap goes back.
        clickPageZone(0.9f)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("1 / 5")
        clickPageZone(0.1f)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("2 / 5")
        assertEquals(1, harness.viewModel.uiState.value.currentIndex)
        clickPageZone(0.9f)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("1 / 5")

        composeRule.onNodeWithTag("reader_tool_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("2 / 5")
    }

    @Test
    fun swipeGesturesFollowDirectionAndVerticalMode() {
        val harness = setRoute()
        dismissGuide()
        // Default reading direction is RTL: the next page sits on the left, so swipe right.
        composeRule.onNodeWithTag("reader_pager").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("2 / 5")

        harness.viewModel.setDirection(com.emaki.domain.settings.ReadingDirection.LEFT_TO_RIGHT)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_pager").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("3 / 5")

        harness.viewModel.setPageTurningMode(PageTurningMode.VERTICAL)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("4 / 5")
    }

    @Test
    fun defaultAnimationLoadsAdjacentPagesSoSwipeEdgesStayTouching() {
        val harness = setRoute(ReaderTestHarness.withPages(pages = 5))
        dismissGuide()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            harness.viewModel.uiState.value.neighborPageStates[1] is ReaderPageUiState.Ready
        }
        assertTrue(harness.viewModel.uiState.value.neighborPageStates[1] is ReaderPageUiState.Ready)
        composeRule.onNodeWithTag("reader_page_0").assertExists()
        composeRule.onNodeWithTag("reader_page_1").assertExists()
    }

    @Test
    fun defaultAnimationLoadsNeighborsAfterTurningToSecondPage() {
        val harness = setRoute(ReaderTestHarness.withPages(pages = 5))
        dismissGuide()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            harness.viewModel.uiState.value.neighborPageStates[1] is ReaderPageUiState.Ready
        }
        composeRule.onNodeWithTag("reader_pager").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        assertEquals(1, harness.viewModel.uiState.value.currentIndex)
        composeRule.waitUntil(timeoutMillis = 3_000) {
            harness.viewModel.uiState.value.neighborPageStates[2] is ReaderPageUiState.Ready
        }
        assertTrue(harness.viewModel.uiState.value.neighborPageStates[2] is ReaderPageUiState.Ready)
        assertTrue(harness.viewModel.uiState.value.neighborPageStates[0] is ReaderPageUiState.Ready)
    }

    @Test
    fun brightnessPanelSitsAboveProgressHudWithoutOverlap() {
        setRoute()
        dismissGuide()
        composeRule.onNodeWithTag("reader_tool_brightness").performClick()
        composeRule.waitForIdle()
        val panel = composeRule.onNodeWithTag("reader_brightness_panel").fetchSemanticsNode().boundsInRoot
        val hud = composeRule.onNodeWithTag("reader_hud_bottom").fetchSemanticsNode().boundsInRoot
        assertTrue("panel=$panel hud=$hud", panel.bottom <= hud.top)
    }

    @Test
    fun offlineBadgeFollowsHudVisibility() {
        val harness = ReaderTestHarness.withPages(pages = 3)
        harness.source.onPageList = { ref ->
            AppResult.Success(
                ReaderPageList(
                    gallery = ref,
                    pages = (0 until 3).map { ReaderPage(index = it) },
                    offline = ReaderOfflineInfo(availablePages = 2, totalPages = 3),
                ),
            )
        }
        setRoute(harness)
        dismissGuide()
        composeRule.onNodeWithTag("reader_offline_badge").assertExists()
        harness.viewModel.hideHud()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_offline_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_capsule").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_hud_bottom").assertDoesNotExist()
        harness.viewModel.showHud()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_offline_badge").assertExists()
        composeRule.onNodeWithTag("reader_capsule").assertExists()
        composeRule.onNodeWithTag("reader_hud_bottom").assertExists()
    }

    @Test
    fun doubleTapZoomsPageAndSecondDoubleTapRestores() {
        setRoute()
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_0").performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_0").assertContentDescriptionContains("缩放 250%", substring = true)
        composeRule.onNodeWithTag("reader_page_0").performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_0").assertContentDescriptionContains("缩放 100%", substring = true)
    }

    @Test
    fun settingsSheetChangesPersistStylesImmediately() {
        val harness = setRoute()
        dismissGuide()
        composeRule.onNodeWithTag("reader_tool_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_setting_double_hint").assertDoesNotExist()
        composeRule.onNodeWithText("双页").assertDoesNotExist()
        composeRule.onNodeWithText("左右").assertExists()

        composeRule.onNodeWithText("上下").performClick()
        composeRule.waitForIdle()
        assertEquals(PageTurningMode.VERTICAL, harness.settingsRepository.current.reading.pageTurningMode)
        composeRule.onNodeWithTag("reader_setting_double_hint").assertDoesNotExist()

        composeRule.onNodeWithText("适高").performClick()
        composeRule.waitForIdle()
        assertEquals(PageScaleMode.FIT_HEIGHT, harness.settingsRepository.current.reading.scaleMode)

        composeRule.onNodeWithText("左→右").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_setting_volume_keys").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_setting_preload").performScrollTo().performClick()
        composeRule.waitForIdle()

        val persisted = harness.settingsRepository.current.reading
        assertEquals(PageTurningMode.VERTICAL, persisted.pageTurningMode)
        assertEquals(PageScaleMode.FIT_HEIGHT, persisted.scaleMode)
        assertEquals(com.emaki.domain.settings.ReadingDirection.LEFT_TO_RIGHT, persisted.direction)
        assertTrue(persisted.volumeKeysTurnPage)
        assertFalse(persisted.preloadNextPage)

        composeRule.onNodeWithTag("reader_settings_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_settings_sheet").assertDoesNotExist()
    }

    @Test
    fun settingsSheetEnablesAutoTurnAndHudTogglePausesAndResumes() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 5))
        dismissGuide()
        composeRule.onNodeWithTag("reader_tool_settings").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_setting_auto_turn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settingsRepository.current.reading.autoTurnEnabled)
        composeRule.onNodeWithTag("reader_setting_auto_turn_interval_slider").performScrollTo().assertExists()
        composeRule.onNodeWithTag("reader_auto_turn_toggle").assertDoesNotExist()

        composeRule.onNodeWithTag("reader_settings_close").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_settings_sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_auto_turn_toggle").assertExists()
        composeRule.onNodeWithTag("reader_auto_turn_toggle")
            .assertContentDescriptionContains("暂停自动翻页")
        assertTrue(harness.viewModel.uiState.value.autoTurnActive)

        composeRule.onNodeWithTag("reader_auto_turn_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue(harness.viewModel.uiState.value.autoTurnPaused)
        assertFalse(harness.viewModel.uiState.value.autoTurnActive)
        composeRule.onNodeWithTag("reader_auto_turn_toggle")
            .assertContentDescriptionContains("继续自动翻页")

        composeRule.onNodeWithTag("reader_auto_turn_toggle").performClick()
        composeRule.waitForIdle()
        assertFalse(harness.viewModel.uiState.value.autoTurnPaused)
        assertTrue(harness.viewModel.uiState.value.autoTurnActive)
    }

    @Test
    fun tocSheetJumpsPagesAndBookmarkButtonSaves() {
        val harness = setRoute()
        dismissGuide()
        composeRule.onNodeWithTag("reader_tool_toc").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_toc_grid").assertExists()
        composeRule.onNodeWithTag("reader_toc_page_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_toc_grid").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("4 / 5")

        composeRule.onNodeWithTag("reader_bookmark").performClick()
        composeRule.waitForIdle()
        val bookmark = harness.bookmarksRepository.items.value.single()
        assertEquals(1L, bookmark.gid)
        assertEquals(4, bookmark.page)
        assertTrue(harness.viewModel.uiState.value.bookmarked)
        composeRule.onNodeWithTag("reader_notice").assertExists()
        composeRule.onNodeWithText("已加入书签").assertExists()

        composeRule.onNodeWithTag("reader_notice_dismiss").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_notice").assertDoesNotExist()
    }

    @Test
    fun longPressBookmarkOpensEditorAndSavesColorAndNote() {
        val harness = setRoute()
        dismissGuide()
        composeRule.onNodeWithTag("reader_tool_toc").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_toc_page_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("2 / 5")

        composeRule.onNodeWithTag("reader_bookmark").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_bookmark_editor").assertExists()
        composeRule.onNodeWithTag("reader_bookmark_color_PLUM").performClick()
        composeRule.onNodeWithTag("reader_bookmark_note_input").performTextInput("高能场景")
        composeRule.onNodeWithTag("reader_bookmark_save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_bookmark_editor").assertDoesNotExist()
        val saved = harness.bookmarksRepository.items.value.single()
        assertEquals(1L, saved.gid)
        assertEquals(2, saved.page)
        assertEquals(BookmarkColor.PLUM, saved.color)
        assertEquals("高能场景", saved.note)
        assertTrue(harness.viewModel.uiState.value.bookmarked)
        composeRule.onNodeWithText("已加入书签").assertExists()
    }

    @Test
    fun lastPageShowsEndNoticeAndDisablesNext() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 3), startPage = 3)
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("3 / 3")
        composeRule.onNodeWithTag("reader_end_notice").assertExists()
        composeRule.onNodeWithText("已到达最后一页 · 共 3 页").assertExists()
        composeRule.onNodeWithTag("reader_tool_next").assertIsNotEnabled()
        assertTrue(harness.viewModel.uiState.value.isLastPage)
    }

    @Test
    fun pageErrorOffersRetryAndExit() {
        val harness = ReaderTestHarness.withPages(pages = 3)
        harness.loader.onLoad = { _, _, _ -> PageLoadResult.Failure(AppError.Decode("bad")) }
        var backClicks = 0
        setRoute(harness = harness) { backClicks += 1 }
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_error").assertExists()
        composeRule.onNodeWithText("图片解码失败。").assertExists()

        harness.loader.onLoad = { gallery, page, target -> staticContentPage(gallery.gid, page, target) }
        composeRule.onNodeWithTag("reader_page_retry").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_error").assertDoesNotExist()
        assertTrue(harness.viewModel.uiState.value.pageState is ReaderPageUiState.Ready)

        composeRule.onNodeWithTag("reader_back").performClick()
        composeRule.waitForIdle()
        assertEquals(1, backClicks)
    }

    @Test
    fun listErrorRetriesAndLoadsReader() {
        val harness = ReaderTestHarness.withPages(pages = 3)
        harness.source.onPageList = { AppResult.Failure(AppError.Offline) }
        setRoute(harness = harness)
        composeRule.onNodeWithTag("reader_list_error").assertExists()
        composeRule.onNodeWithText("当前处于离线状态，请检查网络连接。").assertExists()
        composeRule.onNodeWithTag("reader_list_loading").assertDoesNotExist()

        harness.source.onPageList = fakePageList(3)
        composeRule.onNodeWithTag("reader_list_retry").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_list_error").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_guide").assertExists()
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_0").assertExists()
    }

    @Test
    fun longPressOpensPageMenuAndBrightnessPanelUpdatesSetting() {
        val harness = setRoute()
        dismissGuide()
        composeRule.onNodeWithTag("reader_pager").performTouchInput { longClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_menu_save_original").assertExists()
        composeRule.onNodeWithTag("reader_menu_share_original").assertExists()
        composeRule.onNodeWithTag("reader_menu_jump").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_menu_bookmark").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_menu_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_menu_save_original").assertDoesNotExist()

        composeRule.onNodeWithTag("reader_tool_brightness").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_brightness_panel").assertExists()
        composeRule.onNodeWithTag("reader_brightness_slider").performTouchInput {
            click(Offset(width * 0.8f, height / 2f))
        }
        composeRule.waitForIdle()
        assertEquals(80, harness.settingsRepository.current.reading.brightnessPercent)

        composeRule.onNodeWithTag("reader_pager").performTouchInput {
            click(Offset(width * 0.5f, height * 0.3f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_brightness_panel").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadShowsPairedPagesOrderedByDirectionAndIndicator() {
        val harness = setRoute(
            harness = ReaderTestHarness.withPages(pages = 24),
            startPage = 12,
        )
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12–13 / 24")
        composeRule.onNodeWithTag("reader_spread_bottom_bar").assertExists()
        composeRule.onNodeWithTag("reader_more").assertExists()
        composeRule.onNodeWithTag("reader_spread_thumbs").assertExists()
        composeRule.onNodeWithTag("reader_thumb_6").assertContentDescriptionContains("12–13", substring = true)
        composeRule.onNodeWithTag("reader_thumb_6").assertContentDescriptionContains("当前", substring = true)
        composeRule.onNodeWithTag("reader_thumb_5").assertContentDescriptionContains("已读", substring = true)
        composeRule.onNodeWithTag("reader_thumb_7").assertContentDescriptionContains("未读", substring = true)
        composeRule.onNodeWithTag("reader_thumb_11").assertExists()
        composeRule.onNodeWithTag("reader_slider_start").assertTextEquals("01")
        composeRule.onNodeWithTag("reader_slider_end").assertTextEquals("24")

        val rtlFirst = composeRule.onNodeWithTag("reader_page_11").fetchSemanticsNode().boundsInRoot
        val rtlSecond = composeRule.onNodeWithTag("reader_page_12").fetchSemanticsNode().boundsInRoot
        assertTrue("RTL puts the spread's first page on the right", rtlFirst.left > rtlSecond.left)

        harness.viewModel.setDirection(ReadingDirection.LEFT_TO_RIGHT)
        composeRule.waitForIdle()
        val ltrFirst = composeRule.onNodeWithTag("reader_page_11").fetchSemanticsNode().boundsInRoot
        val ltrSecond = composeRule.onNodeWithTag("reader_page_12").fetchSemanticsNode().boundsInRoot
        assertTrue("LTR puts the spread's first page on the left", ltrFirst.left < ltrSecond.left)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12–13 / 24")

        composeRule.onNodeWithTag("reader_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_menu_jump").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_menu_bookmark").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_menu_close").performClick()
        composeRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun spreadDoubleTapZoomsBothPagesTogetherAndDoubleTapRestores() {
        setRoute(harness = ReaderTestHarness.withPages(pages = 24), startPage = 12)
        dismissGuide()

        composeRule.onNodeWithTag("reader_spread_11").performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_11").assertContentDescriptionContains("缩放 250%", substring = true)
        composeRule.onNodeWithTag("reader_page_12").assertContentDescriptionContains("缩放 250%", substring = true)

        composeRule.onNodeWithTag("reader_spread_11").performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_11").assertContentDescriptionContains("缩放 100%", substring = true)
        composeRule.onNodeWithTag("reader_page_12").assertContentDescriptionContains("缩放 100%", substring = true)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun spreadTapZonesThumbSliderAndTocJumpsAlignToSpreads() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 24), startPage = 1)
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("1 / 24")

        composeRule.onNodeWithTag("reader_pager").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("2–3 / 24")
        clickPageZone(0.9f)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("1 / 24")

        clickPageZone(0.1f)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("2–3 / 24")
        assertEquals(1, harness.viewModel.uiState.value.currentIndex)
        clickPageZone(0.1f)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("4–5 / 24")
        clickPageZone(0.9f)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("2–3 / 24")

        clickPageZone(0.5f)
        composeRule.onNodeWithTag("reader_capsule").assertDoesNotExist()
        clickPageZone(0.5f)
        composeRule.onNodeWithTag("reader_capsule").assertExists()

        composeRule.onNodeWithTag("reader_tool_toc").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_toc_page_13").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12–13 / 24")
        assertEquals(11, harness.viewModel.uiState.value.currentIndex)

        composeRule.onNodeWithTag("reader_thumb_7").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("14–15 / 24")
        assertEquals(13, harness.viewModel.uiState.value.currentIndex)
        composeRule.onNodeWithTag("reader_slider").assertRangeInfoEquals(
            ProgressBarRangeInfo(7f / 12f, 0f..1f),
        )

        composeRule.onNodeWithTag("reader_slider").performTouchInput {
            click(Offset(width * 0.75f, height / 2f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("18–19 / 24")
        assertEquals(17, harness.viewModel.uiState.value.currentIndex)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun spreadSettingsSheetShowsActiveHintAndSingleFallbackKeepsPage() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 24), startPage = 12)
        dismissGuide()
        composeRule.onNodeWithTag("reader_tool_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("双页").assertExists()
        composeRule.onNodeWithTag("reader_setting_double_hint").assertExists()
        composeRule.onNodeWithText("当前为双页对开布局。").assertExists()

        composeRule.onNodeWithTag("reader_setting_spread_fallback").performClick()
        composeRule.waitForIdle()
        assertTrue(harness.viewModel.uiState.value.spreadFallback)
        assertFalse(harness.viewModel.uiState.value.spreadEnabled)
        composeRule.onNodeWithTag("reader_settings_close").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12 / 24")
        composeRule.onNodeWithTag("reader_spread_bottom_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_hud_bottom").assertExists()
        assertEquals(11, harness.viewModel.uiState.value.currentIndex)

        composeRule.onNodeWithTag("reader_tool_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_setting_spread_fallback").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_settings_close").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12–13 / 24")
        composeRule.onNodeWithTag("reader_spread_bottom_bar").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun spreadCollapsesToSingleWhenViewportNarrowsAndRestoresState() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 24), startPage = 12)
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12–13 / 24")

        harness.viewModel.onViewportSizeChanged(800, 1600, 400, 800)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12 / 24")
        composeRule.onNodeWithTag("reader_hud_bottom").assertExists()
        composeRule.onNodeWithTag("reader_spread_bottom_bar").assertDoesNotExist()
        assertEquals(11, harness.viewModel.uiState.value.currentIndex)

        harness.viewModel.onViewportSizeChanged(1280, 800, 1280, 800)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12–13 / 24")
        composeRule.onNodeWithTag("reader_spread_bottom_bar").assertExists()
        assertEquals(11, harness.viewModel.uiState.value.currentIndex)
    }

    @Test
    fun pageMenuSavesAndSharesOriginalWithFallbackAndFailureNotices() {
        val exporter = FakeReaderImageExporter()
        val harness = setRoute(imageExporter = exporter)
        dismissGuide()
        harness.viewModel.goToPage(2)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_pager").performTouchInput { longClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_menu_save_original").performClick()
        composeRule.waitForIdle()
        assertEquals(1, exporter.saved.size)
        assertEquals("emaki_1_3.jpg", exporter.saved.single().second)
        assertEquals("image/jpeg", exporter.saved.single().third)
        composeRule.onNodeWithText("已保存到系统相册").assertExists()
        composeRule.onNodeWithTag("reader_notice_dismiss").performClick()
        composeRule.waitForIdle()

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
        composeRule.onNodeWithTag("reader_pager").performTouchInput { longClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_menu_share_original").performClick()
        composeRule.waitForIdle()
        assertEquals(1, exporter.shared.size)
        assertEquals("emaki_1_3.png", exporter.shared.single().second)
        assertEquals("image/png", exporter.shared.single().third)
        composeRule.onNodeWithText("原图获取失败，已分享标准图：服务器返回异常状态，请稍后重试。").assertExists()
        composeRule.onNodeWithTag("reader_notice_dismiss").performClick()
        composeRule.waitForIdle()

        exporter.saveResult = AppResult.Failure(AppError.Storage("full"))
        composeRule.onNodeWithTag("reader_pager").performTouchInput { longClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_menu_save_original").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("操作失败：本地存储读写失败。").assertExists()
        assertFalse(harness.viewModel.uiState.value.exportBusy)
    }

    @Test
    fun legacyApiSaveOpensDestinationPickerAndWritesDocument() {
        val exporter = FakeReaderImageExporter().apply { pickerRequired = true }
        val registry = RecordingActivityResultRegistry()
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
        setRoute(imageExporter = exporter, resultRegistryOwner = owner)
        dismissGuide()

        composeRule.onNodeWithTag("reader_pager").performTouchInput { longClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_menu_save_original").performClick()
        composeRule.waitForIdle()
        assertTrue(exporter.saved.isEmpty())
        assertEquals("emaki_1_1.jpg", registry.lastInput)
        val requestCode = registry.lastRequestCode!!
        val uri = Uri.parse("content://com.emaki.test/document/1")
        registry.deliver(requestCode, Activity.RESULT_OK, Intent().setData(uri))
        composeRule.waitForIdle()

        assertEquals(1, exporter.documents.size)
        assertEquals(uri, exporter.documents.single().first)
        composeRule.onNodeWithText("已保存到所选位置").assertExists()
    }

    @Test
    fun settingsSheetReplaysGuideAndUpdatesCacheLimit() {
        val harness = setRoute()
        dismissGuide()
        composeRule.onNodeWithTag("reader_tool_settings").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_setting_cache_limit").performScrollTo().assertExists()
        composeRule.onNodeWithText("512 MB").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(512, harness.settingsRepository.current.reading.cacheLimitMb)
        assertEquals(512L * 1024 * 1024, harness.diskCache.maxBytes)

        composeRule.onNodeWithTag("reader_setting_show_guide").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_settings_sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_guide").assertExists()
        composeRule.onNodeWithText("音量键翻页").assertExists()
        composeRule.onNodeWithTag("reader_guide_start").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_guide").assertDoesNotExist()
    }

    private class RecordingActivityResultRegistry : ActivityResultRegistry() {
        var lastRequestCode: Int? = null
        var lastInput: Any? = null

        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            lastRequestCode = requestCode
            lastInput = input
        }

        fun deliver(requestCode: Int, resultCode: Int, data: Intent?) {
            dispatchResult(requestCode, resultCode, data)
        }
    }

    @Test
    fun animatedPageAutoPlaysAndHudTogglePausesAndResumes() {
        val harness = ReaderTestHarness.withPages(pages = 2)
        val controller = RecordingAnimationController()
        val handle = fakeAnimatedHandle(controller = controller)
        harness.loader.onLoad = { gallery, page, target ->
            if (page.index == 0) animatedContentPage(gallery.gid, page, target, handle)
            else staticContentPage(gallery.gid, page, target)
        }
        setRoute(harness = harness)
        dismissGuide()
        composeRule.waitForIdle()

        assertTrue("auto-play starts the animated drawable", controller.starts >= 1)
        assertTrue(controller.playing)
        composeRule.onNodeWithTag("reader_animation_toggle").assertExists()
        composeRule.onNodeWithTag("reader_animation_toggle").assertContentDescriptionContains("暂停动图")

        composeRule.onNodeWithTag("reader_animation_toggle").performClick()
        composeRule.waitForIdle()
        assertFalse(controller.playing)
        composeRule.onNodeWithTag("reader_animation_toggle").assertContentDescriptionContains("播放动图")

        composeRule.onNodeWithTag("reader_animation_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue(controller.playing)

        val stopsBeforeTurn = controller.stops
        harness.viewModel.goToPage(1)
        composeRule.waitForIdle()
        assertTrue(controller.stops > stopsBeforeTurn)
        assertFalse(controller.playing)
        composeRule.onNodeWithTag("reader_animation_toggle").assertDoesNotExist()
    }

    @Test
    fun firstFrameOnlyAnimatedPageShowsFallbackBadgeWithoutToggle() {
        val harness = ReaderTestHarness.withPages(pages = 2)
        harness.loader.onLoad = { gallery, page, target ->
            animatedContentPage(gallery.gid, page, target, animation = null)
        }
        setRoute(harness = harness)
        dismissGuide()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_animation_fallback_badge").assertExists()
        composeRule.onNodeWithText("动图 · 当前系统仅显示首帧").assertExists()
        composeRule.onNodeWithTag("reader_animation_toggle").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun spreadAnimatesBothPagesInSyncAndPausesTogether() {
        val harness = ReaderTestHarness.withPages(pages = 24)
        val primary = RecordingAnimationController()
        val secondary = RecordingAnimationController()
        val primaryHandle = fakeAnimatedHandle(controller = primary)
        val secondaryHandle = fakeAnimatedHandle(controller = secondary)
        harness.loader.onLoad = { gallery, page, target ->
            when (page.index) {
                11 -> animatedContentPage(gallery.gid, page, target, primaryHandle)
                12 -> animatedContentPage(gallery.gid, page, target, secondaryHandle)
                else -> staticContentPage(gallery.gid, page, target)
            }
        }
        setRoute(harness = harness, startPage = 12)
        dismissGuide()
        composeRule.waitForIdle()

        assertTrue("spread is active", harness.viewModel.uiState.value.spreadEnabled)
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("12–13 / 24")
        assertTrue("primary animated page should auto-play", primary.playing)
        assertTrue("secondary animated page should auto-play", secondary.playing)
        composeRule.onNodeWithTag("reader_animation_toggle").assertExists()

        composeRule.onNodeWithTag("reader_animation_toggle").performClick()
        composeRule.waitForIdle()
        assertFalse("primary pauses with the shared toggle", primary.playing)
        assertFalse("secondary pauses with the shared toggle", secondary.playing)
        assertFalse(harness.viewModel.uiState.value.animationPlaying)

        composeRule.onNodeWithTag("reader_animation_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue(primary.playing)
        assertTrue(secondary.playing)

        composeRule.onNodeWithTag("reader_tool_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("14–15 / 24")
        assertTrue("leaving the spread stops the primary animation", primary.stops >= 2)
        assertTrue("leaving the spread stops the secondary animation", secondary.stops >= 2)
        assertFalse(primary.playing)
        assertFalse(secondary.playing)
        composeRule.onNodeWithTag("reader_animation_toggle").assertDoesNotExist()
    }

    @Test
    fun singlePageHudShowsQuickThumbnailsAndLongPressJumpsAndClosesPreview() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 12))
        dismissGuide()
        composeRule.onNodeWithTag("reader_spread_thumbs").assertExists()
        composeRule.onNodeWithTag("reader_thumb_0").assertExists()
        composeRule.onNodeWithTag("reader_thumb_5").assertExists()

        composeRule.onNodeWithTag("reader_thumb_2").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_thumb_magnified").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("3 / 12")

        composeRule.onNodeWithTag("reader_thumb_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("5 / 12")
        composeRule.onNodeWithTag("reader_thumb_magnified").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun verticalFitWidthLandscapeScrollsPageAndTurnsToNextPage() {
        val harness = setRoute(
            harness = ReaderTestHarness.withPages(
                pages = 5,
                settings = ReadingSettings(
                    pageTurningMode = PageTurningMode.VERTICAL,
                    scaleMode = PageScaleMode.FIT_WIDTH,
                ),
            ),
        )
        dismissGuide()
        composeRule.onNodeWithTag("reader_page_indicator").assertTextEquals("1 / 5")
        composeRule.onNodeWithTag("reader_page_scroll_0").assertExists()

        var attempts = 0
        while (harness.viewModel.uiState.value.currentIndex == 0 && attempts < 6) {
            composeRule.onNodeWithTag("reader_pager").performTouchInput { swipeUp() }
            composeRule.waitForIdle()
            attempts += 1
        }
        assertEquals(1, harness.viewModel.uiState.value.currentIndex)
    }

    @Test
    fun longPressDragOnThumbnailRowSwitchesPagesAndClosesMagnifierOnRelease() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 12))
        dismissGuide()
        // Default RTL row puts higher pages to the left of the current thumbnail.
        composeRule.onNodeWithTag("reader_thumb_0").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200)
            moveBy(Offset(-180f, 0f))
            advanceEventTime(100)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_thumb_magnified").assertDoesNotExist()
        assertTrue(harness.viewModel.uiState.value.currentIndex > 0)
    }

    @Test
    fun thumbnailStripOrderFollowsReadingDirection() {
        val harness = setRoute(harness = ReaderTestHarness.withPages(pages = 12))
        dismissGuide()
        val rtlFirst = composeRule.onNodeWithTag("reader_thumb_0").fetchSemanticsNode().boundsInRoot
        val rtlSecond = composeRule.onNodeWithTag("reader_thumb_1").fetchSemanticsNode().boundsInRoot
        assertTrue("RTL should place the first thumbnail to the right", rtlFirst.left > rtlSecond.left)

        harness.viewModel.setDirection(com.emaki.domain.settings.ReadingDirection.LEFT_TO_RIGHT)
        composeRule.waitForIdle()
        val ltrFirst = composeRule.onNodeWithTag("reader_thumb_0").fetchSemanticsNode().boundsInRoot
        val ltrSecond = composeRule.onNodeWithTag("reader_thumb_1").fetchSemanticsNode().boundsInRoot
        assertTrue("LTR should place the first thumbnail to the left", ltrFirst.left < ltrSecond.left)
    }

    @Test
    fun lastPageEndNoticeSitsAboveMeasuredBottomHud() {
        setRoute(harness = ReaderTestHarness.withPages(pages = 3), startPage = 3)
        dismissGuide()
        composeRule.waitForIdle()
        val notice = composeRule.onNodeWithTag("reader_end_notice").fetchSemanticsNode().boundsInRoot
        val hud = composeRule.onNodeWithTag("reader_hud_bottom").fetchSemanticsNode().boundsInRoot
        assertTrue("notice=$notice hud=$hud", notice.bottom <= hud.top)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun spreadFitWidthKeepsPageFramesUnclampedAndAligned() {
        setRoute(
            harness = ReaderTestHarness.withPages(
                pages = 24,
                settings = ReadingSettings(
                    pageTurningMode = PageTurningMode.DOUBLE_PAGE,
                    scaleMode = PageScaleMode.FIT_WIDTH,
                    direction = ReadingDirection.LEFT_TO_RIGHT,
                ),
            ),
            startPage = 12,
        )
        dismissGuide()
        composeRule.waitForIdle()
        val left = composeRule.onNodeWithTag("reader_page_11").fetchSemanticsNode().boundsInRoot
        val right = composeRule.onNodeWithTag("reader_page_12").fetchSemanticsNode().boundsInRoot
        assertEquals(640f, left.width, 2f)
        assertEquals(640f, right.width, 2f)
        assertEquals(left.right, right.left, 2f)
        assertEquals(left.top, right.top, 2f)
    }
}
