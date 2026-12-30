package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.domain.gallery.GalleryPreviewItem
import com.emaki.feature.gallery.GalleryPreviewActions
import com.emaki.feature.gallery.GalleryPreviewScreen
import com.emaki.feature.gallery.GalleryPreviewUiState
import com.emaki.feature.gallery.PreviewStatus
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class GalleryPreviewScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(FolioThemeMode.Paper, "preview_compact_paper.png", compact = true, expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(FolioThemeMode.Ink, "preview_compact_ink.png", compact = true, expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(FolioThemeMode.Black, "preview_compact_black.png", compact = true, expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(FolioThemeMode.Paper, "preview_expanded_paper.png", compact = false, expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(FolioThemeMode.Ink, "preview_expanded_ink.png", compact = false, expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(FolioThemeMode.Black, "preview_expanded_black.png", compact = false, expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactErrorPaper() = capture(
        FolioThemeMode.Paper,
        "preview_compact_error_paper.png",
        compact = true,
        expanded = false,
        state = GalleryPreviewUiState(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            status = PreviewStatus.Error(AppError.Offline),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactEmptyPaper() = capture(
        FolioThemeMode.Paper,
        "preview_compact_empty_paper.png",
        compact = true,
        expanded = false,
        state = GalleryPreviewUiState(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            status = PreviewStatus.Empty,
        ),
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        compact: Boolean,
        expanded: Boolean,
        state: GalleryPreviewUiState = contentState(),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                GalleryPreviewScreen(
                    state = state,
                    actions = GalleryPreviewActions(),
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun contentState(): GalleryPreviewUiState {
        val items = (1..12).map { page ->
            GalleryPreviewItem(
                pageNumber = page,
                pageUrl = "https://example.invalid/g/1/$page",
                imageUrl = "",
            )
        }
        return GalleryPreviewUiState(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            status = PreviewStatus.Content(items),
            currentPage = 0,
            totalPages = 24,
            hasNext = true,
        )
    }
}
