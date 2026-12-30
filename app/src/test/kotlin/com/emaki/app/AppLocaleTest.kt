package com.emaki.app

import android.app.Application
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistryOwner
import com.emaki.app.ui.AppLocale
import com.emaki.domain.settings.AppLanguage
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class AppLocaleTest {
    @Test
    fun configuredContextResolvesSimplifiedTraditionalAndEnglishStrings() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("画廊", AppLocale.configuredContext(app, AppLanguage.ZH_CN).getString(R.string.nav_gallery))
        assertEquals("畫廊", AppLocale.configuredContext(app, AppLanguage.ZH_TW).getString(R.string.nav_gallery))
        assertEquals("Gallery", AppLocale.configuredContext(app, AppLanguage.EN).getString(R.string.nav_gallery))
        assertEquals("画廊", AppLocale.configuredContext(app, AppLanguage.SYSTEM).getString(R.string.nav_gallery))
    }

    @Test
    fun configuredContextKeepsOriginalActivityAsBaseContextForComposeOwners() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val localized = AppLocale.configuredContext(activity, AppLanguage.EN)
        assertTrue("localized context must remain a ContextWrapper", localized is ContextWrapper)
        assertSame(activity, (localized as ContextWrapper).baseContext)
        assertTrue(localized.baseContext is ActivityResultRegistryOwner)
        assertTrue(localized.baseContext is OnBackPressedDispatcherOwner)
        assertEquals("Gallery", localized.getString(R.string.nav_gallery))
    }

    @Test
    fun applyDefaultLocaleFollowsInAppLanguageAndRestoresForSystem() {
        val original = Locale.getDefault()
        try {
            AppLocale.applyDefaultLocale(AppLanguage.EN)
            assertEquals(Locale.ENGLISH, Locale.getDefault())
            AppLocale.applyDefaultLocale(AppLanguage.ZH_TW)
            assertEquals(Locale.TRADITIONAL_CHINESE, Locale.getDefault())
            AppLocale.applyDefaultLocale(AppLanguage.ZH_CN)
            assertEquals(Locale.SIMPLIFIED_CHINESE, Locale.getDefault())
            AppLocale.applyDefaultLocale(AppLanguage.SYSTEM)
            assertEquals(original, Locale.getDefault())
        } finally {
            Locale.setDefault(original)
        }
    }
}
