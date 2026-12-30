package com.emaki.feature.gallery

import android.app.Application
import android.content.ClipboardManager
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.FakeSubscriptionsRepository
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.TagDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryTagDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun englishTagsAreDefaultAndTagPopupKeepsDefinitionSearchCopyAndWatch() {
        val detail = FakeGalleryData.detail()
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val subscriptions = FakeSubscriptionsRepository()
        val searches = mutableListOf<String>()
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            accountRepository = FakeAccountRepository(signedIn = true),
            subscriptionsRepository = subscriptions,
            tagTranslationRepository = FakeTagTranslationRepository(),
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    callbacks = GalleryDetailCallbacks(onOpenSearch = { searches += it }),
                )
            }
        }
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().assertTextEquals("glasses")
        composeRule.onNodeWithTag("detail_tag_chinese").performScrollTo().assertTextEquals("chinese")
        composeRule.onNodeWithTag("detail_tag_full color").performScrollTo().assertTextEquals("full color")

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_title").assertTextEquals("female:glasses")
        composeRule.onNodeWithTag("tag_dialog_definition").assertExists()
        composeRule.onNodeWithTag("tag_dialog_search").assertExists()
        composeRule.onNodeWithTag("tag_dialog_copy").assertExists()
        composeRule.onNodeWithTag("tag_dialog_watch").assertExists()

        composeRule.onNodeWithTag("tag_dialog_copy").performClick()
        waitForText("标签已复制")
        assertEquals("female:glasses", clipboardText())
        composeRule.onNodeWithTag("tag_dialog_title").assertDoesNotExist()

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_search").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("female:glasses"), searches)

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_watch").performClick()
        composeRule.waitUntil(TIMEOUT) { subscriptions.addRequests.size == 1 }
        assertEquals("female:glasses", subscriptions.addRequests.single())
        waitForText("已关注标签")
    }

    @Test
    fun chineseTagDisplayModeShowsTranslatedTagsAndShortDialogTitle() {
        val detail = FakeGalleryData.detail()
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            accountRepository = FakeAccountRepository(signedIn = true),
            tagTranslationRepository = FakeTagTranslationRepository(),
            settingsRepository = FakeSettingsRepository(
                AppSettings(
                    appearance = AppearanceSettings(tagDisplayMode = TagDisplayMode.CHINESE),
                ),
            ),
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    callbacks = GalleryDetailCallbacks(),
                )
            }
        }
        waitForText("画廊 01")
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("眼镜").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().assertTextEquals("眼镜")
        composeRule.onNodeWithTag("detail_tag_chinese").performScrollTo().assertTextEquals("汉语")
        composeRule.onNodeWithTag("detail_tag_full color").performScrollTo().assertTextEquals("full color")

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_title").assertTextEquals("女性:眼镜")
    }

    @Test
    fun bothTagDisplayModeShowsTranslationWithOriginalInParentheses() {
        val detail = FakeGalleryData.detail()
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            accountRepository = FakeAccountRepository(signedIn = true),
            tagTranslationRepository = FakeTagTranslationRepository(),
            settingsRepository = FakeSettingsRepository(
                AppSettings(
                    appearance = AppearanceSettings(tagDisplayMode = TagDisplayMode.BOTH),
                ),
            ),
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    callbacks = GalleryDetailCallbacks(),
                )
            }
        }
        waitForText("画廊 01")
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("眼镜(glasses)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().assertTextEquals("眼镜(glasses)")
        composeRule.onNodeWithTag("detail_tag_chinese").performScrollTo().assertTextEquals("汉语(chinese)")
        composeRule.onNodeWithTag("detail_tag_full color").performScrollTo().assertTextEquals("full color")

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_title").assertTextEquals("女性:眼镜(female:glasses)")
    }

    @Test
    fun signedOutTagPopupHidesWatchAndDefinitionDismisses() {
        val detail = FakeGalleryData.detail()
        val repo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            accountRepository = FakeAccountRepository(signedIn = false),
            tagTranslationRepository = FakeTagTranslationRepository(),
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    callbacks = GalleryDetailCallbacks(),
                )
            }
        }
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_watch").assertDoesNotExist()
        composeRule.onNodeWithTag("tag_dialog_definition").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_title").assertDoesNotExist()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clipboardText(): String {
        val clipboard = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(ClipboardManager::class.java)
        return clipboard.primaryClip?.getItemAt(0)?.text.toString()
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
