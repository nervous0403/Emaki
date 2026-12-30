package com.emaki.app.perf

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.download.DownloadEnginePhase
import com.emaki.download.DownloadEngineState
import com.emaki.download.DownloadNotifications
import com.emaki.download.DownloadServiceActions
import com.emaki.download.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device verification on the connected API 35 emulator: the real NotificationManager accepts
 * the download progress notification with pause/cancel actions, the low-importance channel is
 * created, and the production `DownloadService` foreground lifecycle starts/stops cleanly with
 * the Hilt graph (including a control action that resolves to idle).
 */
@RunWith(AndroidJUnit4::class)
class DownloadServiceInstrumentedTest {
    @Test
    fun postsProgressNotificationAndRunsDownloadServiceForegroundLifecycle(): Unit {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        grantNotificationPermission(instrumentation, context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val notifications = DownloadNotifications(context)
        notifications.ensureChannel()

        val channel = manager.getNotificationChannel(DownloadServiceActions.CHANNEL_ID)
        assertNotNull("download notification channel missing", channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)

        val progress = DownloadProgress.from(
            pageCount = 4,
            pages = listOf(
                DownloadPage(
                    id = 1L,
                    taskId = 1L,
                    pageIndex = 0,
                    status = DownloadPageStatus.DONE,
                    sizeBytes = 1234L,
                ),
            ),
        )
        val notification = notifications.build(
            DownloadEngineState(
                phase = DownloadEnginePhase.RUNNING,
                taskId = 1L,
                title = "E6-02 Instrumented",
                taskStatus = DownloadTaskStatus.DOWNLOADING,
                progress = progress,
            ),
        )
        val testNotificationId = 0x0D19
        manager.notify(testNotificationId, notification)
        awaitUntil(5_000L, "posted progress notification") {
            manager.activeNotifications.any { it.id == testNotificationId }
        }
        val active = manager.activeNotifications.first { it.id == testNotificationId }.notification
        assertEquals(
            "E6-02 Instrumented",
            active.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        )
        assertEquals(4, active.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(1, active.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(2, active.actions.size)
        assertEquals(
            context.getString(R.string.download_notification_action_pause),
            active.actions[0].title.toString(),
        )
        assertEquals(
            context.getString(R.string.download_notification_action_cancel),
            active.actions[1].title.toString(),
        )
        manager.cancel(testNotificationId)

        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        try {
            context.startForegroundService(
                DownloadServiceActions.intent(context, DownloadServiceActions.ACTION_START),
            )
            awaitUntil(10_000L, "download service idle stop") {
                manager.activeNotifications.none { it.id == DownloadServiceActions.NOTIFICATION_ID }
            }

            context.startForegroundService(
                DownloadServiceActions.intent(
                    context,
                    DownloadServiceActions.ACTION_PAUSE_TASK,
                    taskId = 999_999L,
                ),
            )
            awaitUntil(10_000L, "rejected control action settles to idle") {
                manager.activeNotifications.none { it.id == DownloadServiceActions.NOTIFICATION_ID }
            }
        } finally {
            scenario.close()
        }
    }

    private fun grantNotificationPermission(
        instrumentation: android.app.Instrumentation,
        context: Context,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val command = "pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}"
        instrumentation.uiAutomation.executeShellCommand(command).close()
        awaitUntil(5_000L, "notification permission granted") {
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    private fun awaitUntil(
        timeoutMillis: Long,
        description: String,
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + timeoutMillis * 1_000_000L
        while (System.nanoTime() < deadline) {
            if (condition()) return
            Thread.sleep(25)
        }
        assertTrue("Timed out waiting for $description", condition())
    }
}
