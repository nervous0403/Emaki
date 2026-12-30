package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.feature.library.AddTagDialogState
import com.emaki.feature.library.SubscriptionsActions
import com.emaki.feature.library.SubscriptionsNotice
import com.emaki.feature.library.SubscriptionsScreen
import com.emaki.feature.library.SubscriptionsUiState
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
class SubscriptionsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun state(): SubscriptionsUiState = staticSubscriptionsState()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(FolioThemeMode.Paper, "subscriptions_compact_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(FolioThemeMode.Ink, "subscriptions_compact_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(FolioThemeMode.Black, "subscriptions_compact_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedOutCompactPaper() = capture(
        FolioThemeMode.Paper,
        "subscriptions_compact_signed_out_paper.png",
        state = SubscriptionsUiState(accountResolved = true, signedIn = false),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun emptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "subscriptions_compact_empty_paper.png",
        state = SubscriptionsUiState(
            accountResolved = true,
            signedIn = true,
            hasWatchedTags = false,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun addDialogCompactPaper() = capture(
        FolioThemeMode.Paper,
        "subscriptions_compact_add_dialog_paper.png",
        state = state().copy(addDialog = AddTagDialogState(name = "artist:aoi")),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun errorCompactPaper() = capture(
        FolioThemeMode.Paper,
        "subscriptions_compact_error_paper.png",
        state = state().copy(
            galleries = emptyList(),
            hasMore = false,
            refreshError = AppError.Timeout,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun noticeCompactPaper() = capture(
        FolioThemeMode.Paper,
        "subscriptions_compact_notice_paper.png",
        state = state().copy(
            notice = SubscriptionsNotice.Subscribed("artist:aoi"),
            hasMore = false,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun mediumPaper() = capture(
        FolioThemeMode.Paper,
        "subscriptions_medium_paper.png",
        compact = false,
        expanded = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(
        FolioThemeMode.Paper,
        "subscriptions_expanded_paper.png",
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(
        FolioThemeMode.Ink,
        "subscriptions_expanded_ink.png",
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(
        FolioThemeMode.Black,
        "subscriptions_expanded_black.png",
        compact = false,
        expanded = true,
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        state: SubscriptionsUiState = state(),
        compact: Boolean = true,
        expanded: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                SubscriptionsScreen(
                    state = state,
                    actions = SubscriptionsActions(),
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
