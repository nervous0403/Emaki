package com.emaki.app

import android.app.Application
import com.emaki.data.support.SiteSettingsCoordinator
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class EmakiApplication : Application() {
    @Inject
    lateinit var siteSettingsCoordinator: SiteSettingsCoordinator

    override fun onCreate() {
        super.onCreate()
        siteSettingsCoordinator.start()
    }
}
