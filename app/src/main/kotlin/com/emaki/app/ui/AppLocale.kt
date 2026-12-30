package com.emaki.app.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import com.emaki.domain.settings.AppLanguage
import java.util.Locale

/** Maps the persisted in-app language preference onto resources and JVM formatting defaults. */
object AppLocale {
    private val initialDefaultLocale: Locale = Locale.getDefault()

    fun localeFor(language: AppLanguage): Locale? = when (language) {
        AppLanguage.SYSTEM -> null
        AppLanguage.ZH_CN -> Locale.SIMPLIFIED_CHINESE
        AppLanguage.ZH_TW -> Locale.TRADITIONAL_CHINESE
        AppLanguage.EN -> Locale.ENGLISH
    }

    fun configuredContext(context: Context, language: AppLanguage): Context {
        val locale = localeFor(language) ?: return context
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        val localized = context.createConfigurationContext(configuration)
        // E8-04 fix: keep the original context as the ContextWrapper base. activity-compose
        // resolves LocalActivityResultRegistryOwner / LocalOnBackPressedDispatcherOwner by
        // unwrapping LocalContext's baseContext, so returning the raw ConfigurationContext made
        // rememberLauncherForActivityResult (settings backup/export, downloads import, reader
        // export) and BackHandler throw whenever a non-system in-app language was selected.
        return LocalizedContext(base = context, localized = localized)
    }

    /** Keeps date/number formatting helpers in sync with the in-app language. */
    fun applyDefaultLocale(language: AppLanguage) {
        Locale.setDefault(localeFor(language) ?: initialDefaultLocale)
    }

    private class LocalizedContext(base: Context, private val localized: Context) : ContextWrapper(base) {
        override fun getResources(): Resources = localized.resources

        override fun getAssets(): AssetManager = localized.assets
    }
}
