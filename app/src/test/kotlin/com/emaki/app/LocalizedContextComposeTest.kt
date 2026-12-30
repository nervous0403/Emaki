package com.emaki.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.emaki.app.ui.AppLocale
import com.emaki.domain.settings.AppLanguage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test for the E8-04 rc.1 crash: selecting a non-system in-app language replaced
 * LocalContext with a raw ConfigurationContext, so activity-compose could no longer resolve
 * LocalActivityResultRegistryOwner and opening Settings/Downloads crashed with
 * "No ActivityResultRegistryOwner was provided via LocalActivityResultRegistryOwner".
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class LocalizedContextComposeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun nonSystemLanguageKeepsActivityResultLaunchersAndBackHandlerWorking() {
        val activity = composeRule.activity
        val language = AppLanguage.ZH_CN
        composeRule.setContent {
            val localized = remember(activity, language) { AppLocale.configuredContext(activity, language) }
            val resources = localized.resources
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalResources provides resources,
                LocalConfiguration provides resources.configuration,
            ) {
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { }
                BackHandler(enabled = true) { }
                Text(text = if (launcher != null) "launcher-ready" else "launcher-missing")
            }
        }
        composeRule.onNodeWithText("launcher-ready").assertExists()
    }
}
