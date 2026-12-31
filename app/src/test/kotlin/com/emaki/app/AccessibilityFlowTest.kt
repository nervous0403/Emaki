package com.emaki.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.ReadingSettings
import com.emaki.feature.downloads.DownloadsActions
import com.emaki.feature.downloads.DownloadsScreen
import com.emaki.feature.gallery.GalleryDetailActions
import com.emaki.feature.gallery.GalleryDetailScreen
import com.emaki.feature.gallery.GalleryDetailStatus
import com.emaki.feature.gallery.GalleryDetailUiState
import com.emaki.feature.gallery.GalleryListStatus
import com.emaki.feature.gallery.GalleryScreen
import com.emaki.feature.gallery.GalleryScreenState
import com.emaki.feature.reader.ReaderActions
import com.emaki.feature.reader.ReaderPageUiState
import com.emaki.feature.reader.ReaderPagesState
import com.emaki.feature.reader.ReaderScreen
import com.emaki.feature.reader.ReaderUiState
import com.emaki.feature.settings.SettingsActions
import com.emaki.feature.settings.SettingsCategory
import com.emaki.feature.settings.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Compose semantics assertions for the TalkBack-equivalent flow:
 * gallery list → detail → reader → downloads → settings.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class AccessibilityFlowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun galleryListCardsSearchBarAndQuickActionsAreAccessible() {
        var opened: Long? = null
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryScreen(
                    state = GalleryScreenState(
                        items = FakeGalleryData.items(pageIndex = 0, count = 4),
                        listStatus = GalleryListStatus.Content,
                        totalPages = 52,
                    ),
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = { opened = it.gid },
                    onJumpToPage = {},
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
        composeRule.onNodeWithTag("search_filter_button")
            .assertHasClickAction()
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("search_submit")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("gallery_fab")
            .assertHasClickAction()
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_refresh")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("gallery_quick_jump")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("gallery_card_1")
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1L, opened)
        assertTrue(
            composeRule.onAllNodesWithContentDescription("评分", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun detailActionsAreReachableWithDescriptionsAndHeadings() {
        var reads = 0
        var downloads = 0
        val detail = FakeGalleryData.detail(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            isFavorited = true,
            favoriteName = "Favorites 0",
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailScreen(
                    state = GalleryDetailUiState(
                        gid = 1L,
                        token = "tok1",
                        status = GalleryDetailStatus.Content(detail),
                    ),
                    fallbackTitle = "月下的图书馆",
                    wide = false,
                    compact = true,
                    actions = GalleryDetailActions(
                        onRead = { reads += 1 },
                        onDownload = { downloads += 1 },
                    ),
                )
            }
        }
        composeRule.onNodeWithText("月下的图书馆")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithTag("detail_back")
            .assertHasClickAction()
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("detail_share")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("detail_more")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("detail_rate")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        composeRule.onNodeWithTag("detail_read").assertHasClickAction().performClick()
        composeRule.onNodeWithTag("detail_download").assertHasClickAction().performClick()
        composeRule.waitForIdle()
        assertEquals(1, reads)
        assertEquals(1, downloads)
        composeRule.onNodeWithContentDescription("评分 4.60").assertExists()
    }

    @Test
    fun readerExposesTalkBackEquivalentPageActionsAndHudTargets() {
        var next = 0
        var previous = 0
        var toggleHud = 0
        var pageMenu = 0
        var seeked: Int? = null
        val bitmap = Bitmap.createBitmap(60, 90, Bitmap.Config.ARGB_8888)
        val pages = (0 until 5).map { index -> ReaderPage(index = index) }
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                ReaderScreen(
                    state = ReaderUiState(
                        gid = 1L,
                        token = "tok1",
                        title = "月下的图书馆",
                        pagesState = ReaderPagesState.Ready(pages),
                        currentIndex = 1,
                        pageState = ReaderPageUiState.Ready(
                            bitmap = bitmap,
                            width = bitmap.width,
                            height = bitmap.height,
                            origin = PageLoadOrigin.DISK,
                        ),
                        reading = ReadingSettings(),
                        hudVisible = true,
                    ),
                    actions = ReaderActions(
                        onNextPage = { next += 1 },
                        onPreviousPage = { previous += 1 },
                        onToggleHud = { toggleHud += 1 },
                        onOpenPageMenu = { pageMenu += 1 },
                        onSeekPage = { seeked = it },
                    ),
                )
            }
        }
        val pageNode = composeRule.onNodeWithTag("reader_page_1").fetchSemanticsNode()
        val description = pageNode.config[SemanticsProperties.ContentDescription].firstOrNull().orEmpty()
        assertTrue("page description should announce page number: $description", description.contains("第 2 页"))
        val actions = pageNode.config[SemanticsActions.CustomActions]
        val labels = actions.map { it.label }
        assertTrue(labels.containsAll(listOf("上一页", "下一页", "显示或隐藏界面", "打开页面菜单")))
        composeRule.runOnIdle {
            actions.first { it.label == "下一页" }.action()
            actions.first { it.label == "上一页" }.action()
            actions.first { it.label == "显示或隐藏界面" }.action()
            actions.first { it.label == "打开页面菜单" }.action()
        }
        assertEquals(1, next)
        assertEquals(1, previous)
        assertEquals(1, toggleHud)
        assertEquals(1, pageMenu)

        composeRule.onNodeWithTag("reader_back")
            .assertHasClickAction()
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("reader_bookmark")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("reader_tool_toc")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("reader_tool_settings")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("reader_tool_brightness")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("reader_tool_next")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("reader_slider")
            .assertHeightIsAtLeast(40.dp)
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(0.5f) }
        composeRule.waitForIdle()
        assertTrue("slider accessibility action should seek pages", seeked != null)
    }

    @Test
    fun downloadsCardsActionsAndSelectionDockAreAccessible() {
        var rowClicks = 0
        var actionClicks = 0
        var started = 0
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                DownloadsScreen(
                    state = staticDownloadsState().copy(
                        selectionMode = true,
                        selectedTaskIds = setOf(1L, 2L),
                        focusedTaskId = 1L,
                    ),
                    actions = DownloadsActions(
                        onTaskClick = { rowClicks += 1 },
                        onTaskActionClick = { actionClicks += 1 },
                        onStartSelected = { started += 1 },
                    ),
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.onNodeWithTag("download_card_1")
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        composeRule.onNodeWithTag("download_action_1")
            .assertHasClickAction()
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("暂停任务")))
            .performClick()
        composeRule.onNodeWithTag("downloads_selection_start")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
            .assertWidthIsAtLeast(40.dp)
            .performClick()
        composeRule.onNodeWithTag("downloads_selection_pause")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.waitForIdle()
        assertEquals(1, rowClicks)
        assertEquals(1, actionClicks)
        assertEquals(1, started)
        composeRule.onNodeWithTag("selection_dock_select_all")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithTag("selection_dock_clear")
            .assertHasClickAction()
            .assertHeightIsAtLeast(40.dp)
    }

    @Test
    fun settingsRowsSwitchesSegmentsAndSliderAreAccessible() {
        var brightness = -1
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                SettingsScreen(
                    state = staticSettingsState(openCategory = SettingsCategory.READING),
                    actions = SettingsActions(
                        onSetBrightness = { brightness = it },
                        onScrubBrightness = {},
                    ),
                    appVersionName = "0.1.0",
                    appVersionCode = 1,
                    isDebugBuild = false,
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.onNodeWithText("阅读设置")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithTag("settings_row_reading_keep_screen_on")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("settings_reading_keep_screen_on")
            .assertHasClickAction()
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        composeRule.onNodeWithText("双页").assertDoesNotExist()
        composeRule.onNodeWithText("左右")
            .assertIsSelected()
            .assertHeightIsAtLeast(40.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        composeRule.onNodeWithTag("settings_reading_brightness_slider")
            .assertHeightIsAtLeast(40.dp)
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(0.8f) }
        composeRule.waitForIdle()
        assertEquals(80, brightness)
        composeRule.onNodeWithTag("settings_back")
            .assertHasClickAction()
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
    }

    @Test
    fun settingsLanguageSegmentSelectsInAppLanguage() {
        var selected: AppLanguage? = null
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                SettingsScreen(
                    state = staticSettingsState(openCategory = SettingsCategory.GENERAL),
                    actions = SettingsActions(onSelectLanguage = { selected = it }),
                    appVersionName = "0.1.0",
                    appVersionCode = 1,
                    isDebugBuild = false,
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.onNodeWithText("跟随系统").assertIsSelected().assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithText("English").assertHasClickAction().performClick()
        composeRule.waitForIdle()
        assertEquals(AppLanguage.EN, selected)
    }
}
