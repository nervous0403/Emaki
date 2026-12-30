package com.emaki.download

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Inject

/**
 * Foreground (`dataSync`) host for [DownloadEngine]. It is the only component allowed to start
 * queue processing; the engine remains the only writer of download queue state.
 */
@AndroidEntryPoint
class DownloadService : Service() {
    @Inject
    lateinit var engine: DownloadEngine

    @Inject
    lateinit var notifications: DownloadNotifications

    @Inject
    lateinit var wakeLock: DownloadWakeLock

    @Inject
    lateinit var networkMonitor: DownloadNetworkMonitor

    @Inject
    lateinit var restartScheduler: DownloadRestartScheduler

    private lateinit var runtime: DownloadServiceRuntime

    private val host = object : DownloadServiceRuntime.Host {
        override fun startForeground(notification: Notification) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    DownloadServiceActions.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(DownloadServiceActions.NOTIFICATION_ID, notification)
            }
        }

        override fun notify(notification: Notification) {
            getSystemService(NotificationManager::class.java)
                ?.notify(DownloadServiceActions.NOTIFICATION_ID, notification)
        }

        override fun cancelNotification() {
            getSystemService(NotificationManager::class.java)
                ?.cancel(DownloadServiceActions.NOTIFICATION_ID)
        }

        override fun stopForegroundDetach() {
            stopForeground(STOP_FOREGROUND_DETACH)
        }

        override fun stopForegroundRemove() {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }

        override fun stopSelf() {
            this@DownloadService.stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        runtime = DownloadServiceRuntime(
            host = host,
            engine = engine,
            notifications = notifications,
            wakeLock = wakeLock,
            networkMonitor = networkMonitor,
            restartScheduler = restartScheduler,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
        runtime.onCreate()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        runtime.onStartCommand(intent)

    override fun onTimeout(startId: Int, fgsType: Int) {
        if (fgsType == ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) {
            runtime.onTimeout(startId, fgsType)
        } else {
            super.onTimeout(startId, fgsType)
        }
    }

    override fun onDestroy() {
        runtime.onDestroy()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIFICATION_ID = DownloadServiceActions.NOTIFICATION_ID
        const val CHANNEL_ID = DownloadServiceActions.CHANNEL_ID

        fun intent(
            context: Context,
            action: String,
            taskId: Long? = null,
            pageIndex: Int? = null,
        ): Intent = DownloadServiceActions.intent(context, action, taskId, pageIndex)
    }
}
