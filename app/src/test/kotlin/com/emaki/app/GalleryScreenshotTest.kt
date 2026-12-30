package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GalleryReadProgress
import com.emaki.domain.gallery.GallerySummary
import com.emaki.feature.gallery.GalleryListStatus
import com.emaki.feature.gallery.GalleryScreen
import com.emaki.feature.gallery.GalleryScreenState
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
class GalleryScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = captureCompact(FolioThemeMode.Paper, "gallery_compact_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = captureCompact(FolioThemeMode.Ink, "gallery_compact_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = captureCompact(FolioThemeMode.Black, "gallery_compact_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactEmptyPaper() = captureCompact(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_compact_empty_paper.png",
        state = baseState(items = emptyList(), listStatus = GalleryListStatus.Empty),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactErrorPaper() = captureCompact(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_compact_error_paper.png",
        state = baseState(
            items = emptyList(),
            listStatus = GalleryListStatus.Error(AppError.Offline),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactSkeletonPaper() = captureCompact(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_compact_skeleton_paper.png",
        state = baseState(items = emptyList(), listStatus = GalleryListStatus.Loading),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w404dp-h800dp-xhdpi")
    fun expandedListPaper() = captureExpandedList(FolioThemeMode.Paper, "gallery_expanded_list_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w404dp-h800dp-xhdpi")
    fun expandedListInk() = captureExpandedList(FolioThemeMode.Ink, "gallery_expanded_list_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w404dp-h800dp-xhdpi")
    fun expandedListBlack() = captureExpandedList(FolioThemeMode.Black, "gallery_expanded_list_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w404dp-h800dp-xhdpi")
    fun expandedListEmptyPaper() = captureExpandedList(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_expanded_list_empty_paper.png",
        state = baseState(items = emptyList(), listStatus = GalleryListStatus.Empty),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w404dp-h800dp-xhdpi")
    fun expandedListErrorPaper() = captureExpandedList(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_expanded_list_error_paper.png",
        state = baseState(
            items = emptyList(),
            listStatus = GalleryListStatus.Error(AppError.Offline),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w404dp-h800dp-xhdpi")
    fun expandedListSkeletonPaper() = captureExpandedList(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_expanded_list_skeleton_paper.png",
        state = baseState(items = emptyList(), listStatus = GalleryListStatus.Loading),
    )

    private fun captureCompact(
        theme: FolioThemeMode,
        fileName: String,
        state: GalleryScreenState = baseState(),
        markers: GalleryMarkers = screenshotMarkers,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                GalleryScreen(
                    state = state,
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = {},
                    onJumpToPage = {},
                    compact = true,
                    expanded = false,
                    cardMarkers = markers,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun captureExpandedList(
        theme: FolioThemeMode,
        fileName: String,
        state: GalleryScreenState = baseState(),
        markers: GalleryMarkers = screenshotMarkers,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                GalleryScreen(
                    state = state,
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = {},
                    onJumpToPage = {},
                    compact = false,
                    expanded = true,
                    cardMarkers = markers,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private val screenshotMarkers = GalleryMarkers(
        favoritedGids = setOf(2L, 4L),
        downloadedGids = setOf(1L, 4L),
    )

    private val readProgressMarkers = GalleryMarkers(
        favoritedGids = setOf(2L, 4L),
        downloadedGids = setOf(1L, 4L),
        readProgress = mapOf(
            1L to GalleryReadProgress(readPage = 12, totalPages = 24),
            2L to GalleryReadProgress(readPage = 56, totalPages = 56),
            3L to GalleryReadProgress(readPage = 3, totalPages = 20),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactReadProgressPaper() = captureCompact(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_compact_read_progress_paper.png",
        markers = readProgressMarkers,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w404dp-h800dp-xhdpi")
    fun expandedListReadProgressPaper() = captureExpandedList(
        theme = FolioThemeMode.Paper,
        fileName = "gallery_expanded_list_read_progress_paper.png",
        markers = readProgressMarkers,
    )

    private fun baseState(
        items: List<GallerySummary> = sampleItems(),
        listStatus: GalleryListStatus = GalleryListStatus.Content,
    ): GalleryScreenState = GalleryScreenState(
        items = items,
        listStatus = listStatus,
        totalPages = 52,
    )

    private fun sampleItems(): List<GallerySummary> = listOf(
        FakeGalleryData.summary(index = 1, pinned = true),
        FakeGalleryData.summary(index = 2),
        FakeGalleryData.summary(index = 3),
        FakeGalleryData.summary(index = 4),
        FakeGalleryData.summary(index = 5),
        FakeGalleryData.summary(index = 6),
    )
}
