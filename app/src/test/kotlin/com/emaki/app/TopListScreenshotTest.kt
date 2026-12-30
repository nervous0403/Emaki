package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeTopListData
import com.emaki.feature.library.TopListActions
import com.emaki.feature.library.TopListScreen
import com.emaki.feature.library.TopListUiState
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListPeriod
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
class TopListScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(FolioThemeMode.Paper, "toplist_compact_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(FolioThemeMode.Ink, "toplist_compact_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(FolioThemeMode.Black, "toplist_compact_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun uploadersOverviewCompactPaper() {
        val overview = FakeTopListData.overview()
        val board = overview.boards.first {
            it.category == TopListCategory.UPLOADERS && it.period == TopListPeriod.ALL_TIME
        }
        capture(
            FolioThemeMode.Paper,
            "toplist_compact_uploaders_paper.png",
            state = TopListUiState(
                boards = overview.boards,
                selectedCategory = TopListCategory.UPLOADERS,
                selectedPeriod = TopListPeriod.ALL_TIME,
                overviewEntries = board.entries,
            ),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun errorCompactPaper() = capture(
        FolioThemeMode.Paper,
        "toplist_compact_error_paper.png",
        state = staticTopListState().copy(
            rankings = emptyList(),
            error = AppError.Timeout,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(
        FolioThemeMode.Paper,
        "toplist_expanded_paper.png",
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(
        FolioThemeMode.Ink,
        "toplist_expanded_ink.png",
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(
        FolioThemeMode.Black,
        "toplist_expanded_black.png",
        compact = false,
        expanded = true,
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        state: TopListUiState = staticTopListState(),
        compact: Boolean = true,
        expanded: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                TopListScreen(
                    state = state,
                    actions = TopListActions(),
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
