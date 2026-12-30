package com.emaki.app

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import com.emaki.download.ArchiveNotificationReceiver
import com.emaki.download.DownloadService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DownloadComponentTest {
    @Test
    fun manifestDeclaresDataSyncForegroundServiceAndPermissions() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val serviceInfo = app.packageManager.getServiceInfo(
            ComponentName(app, DownloadService::class.java),
            0,
        )
        assertFalse("download service must stay app-private", serviceInfo.exported)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, serviceInfo.foregroundServiceType)

        val permissions = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS,
        ).requestedPermissions?.toSet().orEmpty()
        assertTrue("android.permission.FOREGROUND_SERVICE" in permissions)
        assertTrue("android.permission.FOREGROUND_SERVICE_DATA_SYNC" in permissions)
        assertTrue("android.permission.POST_NOTIFICATIONS" in permissions)
        assertTrue("android.permission.WAKE_LOCK" in permissions)
        assertTrue("android.permission.ACCESS_NETWORK_STATE" in permissions)
    }

    @Test
    fun manifestDeclaresPrivateArchiveNotificationReceiver() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val receiverInfo = app.packageManager.getReceiverInfo(
            ComponentName(app, ArchiveNotificationReceiver::class.java),
            0,
        )
        assertFalse("archive notification receiver must stay app-private", receiverInfo.exported)
    }
}
