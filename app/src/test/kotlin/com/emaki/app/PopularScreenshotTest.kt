package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.feature.library.PopularActions
import com.emaki.feature.library.PopularListStatus
import com.emaki.feature.library.PopularScreen
import com.emaki.feature.library.PopularScreenState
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
class PopularScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(FolioThemeMode.Paper, "popular_compact_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(FolioThemeMode.Ink, "popular_compact_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(FolioThemeMode.Black, "popular_compact_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun emptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "popular_compact_empty_paper.png",
        state = PopularScreenState(listStatus = PopularListStatus.Empty),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun errorCompactPaper() = capture(
        FolioThemeMode.Paper,
        "popular_compact_error_paper.png",
        state = PopularScreenState(listStatus = PopularListStatus.Error(AppError.Timeout)),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(
        FolioThemeMode.Paper,
        "popular_expanded_paper.png",
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(
        FolioThemeMode.Ink,
        "popular_expanded_ink.png",
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(
        FolioThemeMode.Black,
        "popular_expanded_black.png",
        compact = false,
        expanded = true,
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        state: PopularScreenState = staticPopularState(),
        compact: Boolean = true,
        expanded: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                PopularScreen(
                    state = state,
                    actions = PopularActions(),
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
