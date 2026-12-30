package com.emaki.download

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadTaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadNotificationsTest {
    private lateinit var context: Context
    private lateinit var notifications: DownloadNotifications

    @Before
    fun setUp() {
        context = org.robolectric.RuntimeEnvironment.getApplication()
        notifications = DownloadNotifications(context)
        notifications.ensureChannel()
    }

    private fun progress(total: Int, done: Int, bytesPerPage: Long = 100L): DownloadProgress =
        DownloadProgress.from(
            pageCount = total,
            pages = (0 until total).map { index ->
                com.emaki.domain.download.DownloadPage(
                    id = index + 1L,
                    taskId = 1L,
                    pageIndex = index,
                    status = if (index < done) DownloadPageStatus.DONE else DownloadPageStatus.PENDING,
                    sizeBytes = if (index < done) bytesPerPage else null,
                )
            },
        )

    private fun Notification.text(): String? =
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    private fun Notification.title(): String? =
        extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun actionTitles(notification: Notification): List<String> =
        notification.actions.orEmpty().map { it.title.toString() }

    private fun savedIntent(notification: Notification, index: Int) =
        Shadows.shadowOf(notification.actions[index].actionIntent).savedIntent

    @Test
    fun channelIsCreatedWithLowImportance() {
        val manager = context.getSystemService(NotificationManager::class.java)!!
        val channel = manager.getNotificationChannel(DownloadServiceActions.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
    }

    @Test
    fun runningNotificationShowsProgressAndPauseCancelActions() {
        val notification = notifications.build(
            DownloadEngineState(
                phase = DownloadEnginePhase.RUNNING,
                taskId = 42L,
                title = "Gallery",
                taskStatus = DownloadTaskStatus.DOWNLOADING,
                progress = progress(total = 4, done = 1),
            ),
        )
        assertEquals("Gallery", notification.title())
        assertEquals("已完成 1 / 4 页 · 25%", notification.text())
        assertEquals(4, notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(1, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(listOf("暂停", "取消"), actionTitles(notification))
        val pauseIntent = savedIntent(notification, 0)
        assertEquals(DownloadServiceActions.ACTION_PAUSE_TASK, pauseIntent.action)
        assertEquals(42L, pauseIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
        val cancelIntent = savedIntent(notification, 1)
        assertEquals(DownloadServiceActions.ACTION_CANCEL_TASK, cancelIntent.action)
        assertEquals(42L, cancelIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
    }

    @Test
    fun resolvingAndWaitingNetworkNotificationsExplainState() {
        val resolving = notifications.build(
            DownloadEngineState(
                phase = DownloadEnginePhase.RUNNING,
                taskId = 7L,
                title = "Resolving",
                taskStatus = DownloadTaskStatus.RESOLVING,
                progress = progress(total = 4, done = 0),
            ),
        )
        assertEquals("正在解析页面…", resolving.text())
        assertTrue(resolving.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))

        val waiting = notifications.build(
            DownloadEngineState(
                phase = DownloadEnginePhase.WAITING_FOR_NETWORK,
                taskId = 7L,
                title = "Offline",
                taskStatus = DownloadTaskStatus.DOWNLOADING,
                progress = progress(total = 4, done = 2),
            ),
        )
        assertEquals("等待网络连接…", waiting.text())
        assertEquals(4, waiting.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(2, waiting.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(listOf("暂停", "取消"), actionTitles(waiting))
    }

    @Test
    fun queuedRetryNotificationHidesPauseAction() {
        val notification = notifications.build(
            DownloadEngineState(
                phase = DownloadEnginePhase.RUNNING,
                taskId = 9L,
                title = "Retrying",
                taskStatus = DownloadTaskStatus.QUEUED,
                progress = progress(total = 2, done = 1),
                retryCount = 1,
            ),
        )
        assertEquals(listOf("取消"), actionTitles(notification))
        assertEquals(DownloadServiceActions.ACTION_CANCEL_TASK, savedIntent(notification, 0).action)
    }

    @Test
    fun pausedNotificationOffersResumeAndCancel() {
        val paused = notifications.build(
            DownloadEngineState(
                phase = DownloadEnginePhase.PAUSED,
                taskId = 55L,
                title = "Paused Gallery",
                taskStatus = DownloadTaskStatus.PAUSED,
                progress = progress(total = 4, done = 2),
            ),
        )
        assertEquals("Paused Gallery", paused.title())
        assertEquals("已暂停 · 2 / 4 页", paused.text())
        assertFalse(paused.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(listOf("继续", "取消"), actionTitles(paused))
        val resumeIntent = savedIntent(paused, 0)
        assertEquals(DownloadServiceActions.ACTION_RESUME_TASK, resumeIntent.action)
        assertEquals(55L, resumeIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
        val cancelIntent = savedIntent(paused, 1)
        assertEquals(DownloadServiceActions.ACTION_CANCEL_TASK, cancelIntent.action)
        assertEquals(55L, cancelIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
    }

    @Test
    fun timeoutPausedNotificationResumesQueueStart() {
        val queued = notifications.build(
            DownloadEngineState(
                phase = DownloadEnginePhase.PAUSED,
                taskId = 66L,
                title = "Timeout Gallery",
                taskStatus = DownloadTaskStatus.QUEUED,
                progress = progress(total = 4, done = 1),
            ),
        )
        assertEquals("Timeout Gallery", queued.title())
        assertEquals("下载已暂停，点击继续", queued.text())
        assertEquals(listOf("继续", "取消"), actionTitles(queued))
        val resumeIntent = savedIntent(queued, 0)
        assertEquals(DownloadServiceActions.ACTION_START, resumeIntent.action)
        val cancelIntent = savedIntent(queued, 1)
        assertEquals(DownloadServiceActions.ACTION_CANCEL_TASK, cancelIntent.action)
        assertEquals(66L, cancelIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
    }

    @Test
    fun idleNotificationIsPreparing() {
        val notification = notifications.build(DownloadEngineState())
        assertEquals("下载", notification.title())
        assertEquals("正在准备下载…", notification.text())
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(0, notification.actions?.size ?: 0)
    }
}
