package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emaki.app.ui.DailyEventDialog
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.domain.event.DailyEvent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class DailyEventDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsDailyEventMessageAndDismisses() {
        var dismissed = 0
        val event = DailyEvent(
            message = "It is the dawn of a new day!\nYou gain 35 EXP, 7 Credits!",
            exp = 35,
            credits = 7,
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                DailyEventDialog(event = event, onDismiss = { dismissed += 1 })
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("daily_event_dialog").assertExists()
        composeRule.onNodeWithText("每日获取经验").assertExists()
        composeRule.onNodeWithText("It is the dawn of a new day!\nYou gain 35 EXP, 7 Credits!").assertExists()
        composeRule.onNodeWithTag("daily_event_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(1, dismissed)
    }
}
