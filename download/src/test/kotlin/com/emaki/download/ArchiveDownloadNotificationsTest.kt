package com.emaki.download

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class ArchiveDownloadNotificationsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun task(
        status: ArchiveDownloadStatus,
        downloadedBytes: Long = 0L,
        totalBytes: Long? = null,
        errorCode: String? = null,
    ) = ArchiveDownloadTask(
        id = "archive_1",
        gid = 4373431L,
        token = "4b7c0cab85",
        title = "Sample Gallery",
        optionKey = "org",
        optionLabel = "Original",
        status = status,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        errorCode = errorCode,
        createdAt = 1L,
        updatedAt = 2L,
        importedTaskId = if (status == ArchiveDownloadStatus.COMPLETED) 99L else null,
    )

    private fun notifications(): NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    @Test
    fun activeTaskPostsOngoingProgressOnSharedDownloadChannelWithCancelAction() {
        val notifications = ArchiveDownloadNotifications(context)
        notifications.update(
            listOf(
                task(ArchiveDownloadStatus.QUEUED),
                task(ArchiveDownloadStatus.DOWNLOADING, downloadedBytes = 25L, totalBytes = 100L)
                    .copy(id = "archive_active"),
            ),
        )

        val manager = notifications()
        val channel = manager.getNotificationChannel(DownloadServiceActions.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        val posted = shadowOf(manager).getNotification(ArchiveDownloadNotifications.NOTIFICATION_ID)
        assertNotNull(posted)
        assertTrue(posted.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals("归档 · Sample Gallery", posted.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("正在下载归档… 25%", posted.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(100, posted.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(25, posted.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(1, posted.actions.size)
        assertEquals("取消", posted.actions[0].title)
        val cancelIntent = Shadows.shadowOf(posted.actions[0].actionIntent).savedIntent
        assertEquals(ArchiveDownloadNotifications.ACTION_CANCEL, cancelIntent.action)
        assertEquals(
            "archive_active",
            cancelIntent.getStringExtra(ArchiveDownloadNotifications.EXTRA_TASK_ID),
        )
    }

    @Test
    fun terminalStatesUpdateAndCancelNotifications() {
        val notifications = ArchiveDownloadNotifications(context)
        notifications.update(listOf(task(ArchiveDownloadStatus.REQUESTING)))
        notifications.update(listOf(task(ArchiveDownloadStatus.COMPLETED)))
        val completed = shadowOf(notifications()).getNotification(ArchiveDownloadNotifications.NOTIFICATION_ID)
        assertNotNull(completed)
        assertTrue(completed.flags and Notification.FLAG_ONGOING_EVENT == 0)
        assertTrue(completed.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals("归档已导入到下载", completed.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertTrue(completed.actions.isNullOrEmpty())

        notifications.update(listOf(task(ArchiveDownloadStatus.FAILED, errorCode = "x")))
        val failed = shadowOf(notifications()).getNotification(ArchiveDownloadNotifications.NOTIFICATION_ID)
        assertEquals("归档下载失败，点按查看原因", failed.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())

        notifications.update(listOf(task(ArchiveDownloadStatus.CANCELED)))
        assertNull(shadowOf(notifications()).getNotification(ArchiveDownloadNotifications.NOTIFICATION_ID))
        notifications.update(emptyList())
    }
}
