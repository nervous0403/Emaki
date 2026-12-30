package com.emaki.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import com.emaki.app.ui.EmakiApp
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.ReaderPage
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
import com.emaki.feature.settings.SettingsScreen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 200% font-scale and RTL layout baselines for the E8-02 accessibility/i18n checklist. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class AccessibilityScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(fileName: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) { content() }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi", fontScale = 2.0f)
    fun font200GalleryPaper() = capture("a11y_font200_gallery_paper.png") {
        GalleryScreen(
            state = GalleryScreenState(
                items = FakeGalleryData.items(pageIndex = 0, count = 4),
                listStatus = GalleryListStatus.Content,
                totalPages = 52,
            ),
            onRefresh = {},
            onRetry = {},
            onRetryAppend = {},
            onOpenGallery = {},
            onJumpToPage = {},
            compact = true,
            expanded = false,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi", fontScale = 2.0f)
    fun font200DetailPaper() = capture("a11y_font200_detail_paper.png") {
        GalleryDetailScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(
                    FakeGalleryData.detail(
                        gid = 1L,
                        token = "tok1",
                        title = "月下的图书馆",
                        isFavorited = true,
                        favoriteName = "Favorites 0",
                    ),
                ),
            ),
            fallbackTitle = "月下的图书馆",
            wide = false,
            compact = true,
            actions = GalleryDetailActions(),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi", fontScale = 2.0f)
    fun font200ReaderHud() = capture("a11y_font200_reader_hud.png") {
        val bitmap = Bitmap.createBitmap(720, 1080, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFECE6D8.toInt())
        }
        ReaderScreen(
            state = ReaderUiState(
                gid = 1L,
                token = "tok1",
                title = "月下的图书馆",
                pagesState = ReaderPagesState.Ready((0 until 24).map { ReaderPage(index = it) }),
                currentIndex = 11,
                pageState = ReaderPageUiState.Ready(
                    bitmap = bitmap,
                    width = bitmap.width,
                    height = bitmap.height,
                    origin = PageLoadOrigin.DISK,
                ),
                reading = ReadingSettings(),
                hudVisible = true,
            ),
            actions = ReaderActions(),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi", fontScale = 2.0f)
    fun font200SettingsPaper() = capture("a11y_font200_settings_paper.png") {
        SettingsScreen(
            state = staticSettingsState(),
            actions = SettingsActions(),
            appVersionName = "0.1.0",
            appVersionCode = 1,
            isDebugBuild = false,
            compact = true,
            expanded = false,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi", fontScale = 2.0f)
    fun font200DownloadsPaper() = capture("a11y_font200_downloads_paper.png") {
        DownloadsScreen(
            state = staticDownloadsState(),
            actions = DownloadsActions(),
            compact = true,
            expanded = false,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun rtlShellPaper() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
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
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/a11y_rtl_shell_paper.png")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun rtlSettingsPaper() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    SettingsScreen(
                        state = staticSettingsState(),
                        actions = SettingsActions(),
                        appVersionName = "0.1.0",
                        appVersionCode = 1,
                        isDebugBuild = false,
                        compact = true,
                        expanded = false,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/a11y_rtl_settings_paper.png")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun rtlDownloadsPaper() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    DownloadsScreen(
                        state = staticDownloadsState(),
                        actions = DownloadsActions(),
                        compact = true,
                        expanded = false,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/a11y_rtl_downloads_paper.png")
    }
}
