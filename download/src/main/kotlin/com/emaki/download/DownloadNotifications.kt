package com.emaki.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.emaki.domain.download.DownloadTaskStatus

/** Builds the download progress/control notification; state mirrors the engine snapshot. */
class DownloadNotifications(private val context: Context) {
    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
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

    fun build(state: DownloadEngineState): Notification {
        val title = state.title?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.download_notification_title)
        val progress = state.progress
        val total = progress?.totalPages ?: 0
        val done = progress?.donePages ?: 0
        val builder = NotificationCompat.Builder(context, DownloadServiceActions.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        contentIntent()?.let { builder.setContentIntent(it) }

        when (state.phase) {
            DownloadEnginePhase.IDLE -> {
                builder
                    .setContentText(context.getString(R.string.download_notification_preparing))
                    .setProgress(0, 0, true)
                    .setOngoing(true)
            }
            DownloadEnginePhase.RUNNING,
            DownloadEnginePhase.WAITING_FOR_NETWORK,
            -> {
                val waitingNetwork = state.phase == DownloadEnginePhase.WAITING_FOR_NETWORK
                val text = when {
                    waitingNetwork -> context.getString(R.string.download_notification_waiting_network)
                    state.taskStatus == DownloadTaskStatus.RESOLVING && done == 0 ->
                        context.getString(R.string.download_notification_resolving)
                    total > 0 -> context.getString(
                        R.string.download_notification_progress_percent,
                        done,
                        total,
                        done * 100 / total,
                    )
                    else -> context.getString(R.string.download_notification_downloading)
                }
                builder.setContentText(text).setOngoing(true)
                if (total > 0 && state.taskStatus != DownloadTaskStatus.RESOLVING) {
                    builder.setProgress(total, done, false)
                } else {
                    builder.setProgress(0, 0, true)
                }
                state.taskId?.let { taskId ->
                    if (state.taskStatus != DownloadTaskStatus.QUEUED) {
                        builder.addAction(
                            android.R.drawable.ic_media_pause,
                            context.getString(R.string.download_notification_action_pause),
                            actionIntent(DownloadServiceActions.ACTION_PAUSE_TASK, taskId),
                        )
                    }
                    builder.addAction(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        context.getString(R.string.download_notification_action_cancel),
                        actionIntent(DownloadServiceActions.ACTION_CANCEL_TASK, taskId),
                    )
                }
            }
            DownloadEnginePhase.PAUSED -> {
                val text = if (state.taskStatus == DownloadTaskStatus.PAUSED && total > 0) {
                    context.getString(R.string.download_notification_paused, done, total)
                } else {
                    context.getString(R.string.download_notification_paused_waiting_resume)
                }
                builder.setContentText(text)
                    .setOngoing(false)
                    .setAutoCancel(false)
                if (total > 0) {
                    builder.setProgress(total, done, false)
                } else {
                    builder.setProgress(0, 0, true)
                }
                val taskId = state.taskId
                if (state.taskStatus == DownloadTaskStatus.PAUSED && taskId != null) {
                    builder.addAction(
                        android.R.drawable.ic_media_play,
                        context.getString(R.string.download_notification_action_resume),
                        actionIntent(DownloadServiceActions.ACTION_RESUME_TASK, taskId),
                    )
                } else {
                    builder.addAction(
                        android.R.drawable.ic_media_play,
                        context.getString(R.string.download_notification_action_resume),
                        actionIntent(DownloadServiceActions.ACTION_START),
                    )
                }
                if (taskId != null) {
                    builder.addAction(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        context.getString(R.string.download_notification_action_cancel),
                        actionIntent(DownloadServiceActions.ACTION_CANCEL_TASK, taskId),
                    )
                }
            }
        }
        return builder.build()
    }

    private fun contentIntent(): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return null
        return PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(
        action: String,
        taskId: Long? = null,
        pageIndex: Int? = null,
    ): PendingIntent {
        val requestCode = (action.hashCode() * 31 + (taskId?.toInt() ?: 0) + (pageIndex ?: 0)).and(0x7FFFFFFF)
        val intent = DownloadServiceActions.intent(context, action, taskId, pageIndex)
        return PendingIntent.getForegroundService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
