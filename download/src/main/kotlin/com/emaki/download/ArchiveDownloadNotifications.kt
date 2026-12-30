package com.emaki.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.emaki.domain.download.ArchiveDownloadController
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Mirrors archive workflow tasks into the shared download notification channel (`emaki_downloads`).
 * Active tasks are ongoing with a cancel action; terminal tasks post a short result notification.
 */
class ArchiveDownloadNotifications(private val context: Context) : ArchiveDownloadNotifier {
    private var notifiedTaskId: String? = null
    private var notifiedStatus: ArchiveDownloadStatus? = null

    override fun update(tasks: List<ArchiveDownloadTask>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(manager)
        val active = tasks.lastOrNull { it.status.isActive }
        if (active != null) {
            manager.notify(NOTIFICATION_ID, build(active))
            notifiedTaskId = active.id
            notifiedStatus = active.status
            return
        }
        val latest = tasks.maxByOrNull { it.updatedAt }
        if (latest == null || latest.status == ArchiveDownloadStatus.CANCELED) {
            manager.cancel(NOTIFICATION_ID)
            notifiedTaskId = null
            notifiedStatus = null
            return
        }
        if (latest.id == notifiedTaskId && latest.status == notifiedStatus) return
        manager.notify(NOTIFICATION_ID, build(latest))
        notifiedTaskId = latest.id
        notifiedStatus = latest.status
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (manager.getNotificationChannel(DownloadServiceActions.CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            DownloadServiceActions.CHANNEL_ID,
            context.getString(R.string.download_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.download_notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun build(task: ArchiveDownloadTask): Notification {
        val active = task.status.isActive
        val builder = NotificationCompat.Builder(context, DownloadServiceActions.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(context.getString(R.string.archive_notification_title, task.title))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(active)
            .setAutoCancel(!active)
        contentIntent()?.let { builder.setContentIntent(it) }
        when (task.status) {
            ArchiveDownloadStatus.QUEUED,
            ArchiveDownloadStatus.REQUESTING,
            -> builder
                .setContentText(context.getString(R.string.archive_notification_requesting))
                .setProgress(0, 0, true)
            ArchiveDownloadStatus.WAITING -> builder
                .setContentText(context.getString(R.string.archive_notification_waiting))
                .setProgress(0, 0, true)
            ArchiveDownloadStatus.DOWNLOADING -> {
                val progress = task.progress
                if (progress != null) {
                    val percent = (progress * 100).toInt().coerceIn(0, 100)
                    builder
                        .setContentText(context.getString(R.string.archive_notification_downloading_percent, percent))
                        .setProgress(100, percent, false)
                } else {
                    builder
                        .setContentText(context.getString(R.string.archive_notification_downloading))
                        .setProgress(0, 0, true)
                }
            }
            ArchiveDownloadStatus.EXTRACTING -> builder
                .setContentText(context.getString(R.string.archive_notification_extracting))
                .setProgress(0, 0, true)
            ArchiveDownloadStatus.COMPLETED -> builder
                .setContentText(context.getString(R.string.archive_notification_completed))
            ArchiveDownloadStatus.FAILED -> builder
                .setContentText(context.getString(R.string.archive_notification_failed))
            ArchiveDownloadStatus.CANCELED -> builder
                .setContentText(context.getString(R.string.archive_notification_canceled))
        }
        if (active) {
            val cancelIntent = Intent(context, ArchiveNotificationReceiver::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, task.id)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                task.id.hashCode() and 0x7FFFFFFF,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.download_notification_action_cancel),
                pending,
            )
        }
        return builder.build()
    }

    private fun contentIntent(): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(
            context,
            ARCHIVE_CONTENT_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val NOTIFICATION_ID = 0x0D11
        const val ACTION_CANCEL = "com.emaki.download.action.ARCHIVE_CANCEL"
        const val EXTRA_TASK_ID = "com.emaki.download.extra.ARCHIVE_TASK_ID"
        private const val ARCHIVE_CONTENT_REQUEST_CODE = 0x0D11
    }
}

/** Handles the archive notification cancel action without touching queue state directly. */
@AndroidEntryPoint
class ArchiveNotificationReceiver : BroadcastReceiver() {
    @Inject
    lateinit var controller: ArchiveDownloadController

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ArchiveDownloadNotifications.ACTION_CANCEL) return
        val taskId = intent.getStringExtra(ArchiveDownloadNotifications.EXTRA_TASK_ID) ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                controller.cancel(taskId)
            } finally {
                pending?.finish()
            }
        }
    }
}
