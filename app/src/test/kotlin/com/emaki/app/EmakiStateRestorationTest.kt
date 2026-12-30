package com.emaki.app

import android.app.Application
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emaki.app.ui.EmakiApp
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
class EmakiStateRestorationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactDetailRouteSurvivesSavedStateRestore() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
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
                )
            }
        }
        composeRule.onNodeWithTag("gallery_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=false").assertExists()
    }

    @Test
    fun expandedDetailRouteSurvivesSavedStateRestore() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Expanded,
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
        composeRule.onNodeWithText("画廊 01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=true").assertExists()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("详情 gid=1 token=tok1 title=画廊 01 wide=true").assertExists()
    }
}
