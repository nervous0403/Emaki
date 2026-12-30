package com.emaki.download

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Testable service lifecycle: owns foreground/notification transitions, wake lock, network
 * monitor and the Android 15+ timeout checkpoint while delegating queue work to [DownloadEngine].
 */
class DownloadServiceRuntime(
    private val host: Host,
    private val engine: DownloadEngine,
    private val notifications: DownloadNotifications,
    private val wakeLock: DownloadWakeLock,
    private val networkMonitor: DownloadNetworkMonitor,
    private val restartScheduler: DownloadRestartScheduler,
    private val scope: CoroutineScope,
) {
    interface Host {
        fun startForeground(notification: Notification)

        fun notify(notification: Notification)

        fun cancelNotification()

        fun stopForegroundDetach()

        fun stopForegroundRemove()

        fun stopSelf()
    }

    private var foregroundStarted = false
    private var leavePausedNotification = false
    private var started = false
    private var timeoutHandling = false
    private var stateJob: Job? = null

    fun onCreate() {
        notifications.ensureChannel()
        networkMonitor.start()
        stateJob = scope.launch {
            engine.state.collect { state ->
                if (started && !timeoutHandling) applyState(state)
            }
        }
    }

    fun onStartCommand(intent: Intent?): Int {
        val action = intent?.action ?: DownloadServiceActions.ACTION_START
        val taskId = intent?.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L)?.takeIf { it > 0 }
        val pageIndex = intent?.getIntExtra(DownloadServiceActions.EXTRA_PAGE_INDEX, -1)?.takeIf { it >= 0 }
        notifications.ensureChannel()
        started = true
        val initial = engine.state.value
        if (!startForegroundSafely(notifications.build(initial))) return Service.START_NOT_STICKY
        if (initial.active) wakeLock.acquire()
        if (action == DownloadServiceActions.ACTION_START ||
            action == DownloadServiceActions.ACTION_RESUME_TASK ||
            action == DownloadServiceActions.ACTION_RETRY_TASK ||
            action == DownloadServiceActions.ACTION_RETRY_PAGE
        ) {
            restartScheduler.cancelRestart()
        }
        scope.launch {
            when (action) {
                DownloadServiceActions.ACTION_START -> engine.startQueue()
                DownloadServiceActions.ACTION_PAUSE_TASK -> taskId?.let { engine.pause(it) }
                DownloadServiceActions.ACTION_RESUME_TASK -> taskId?.let { engine.resume(it) }
                DownloadServiceActions.ACTION_CANCEL_TASK -> taskId?.let { engine.cancel(it) }
                DownloadServiceActions.ACTION_RETRY_TASK -> taskId?.let { engine.retry(it) }
                DownloadServiceActions.ACTION_RETRY_PAGE ->
                    if (taskId != null && pageIndex != null) engine.retryPage(taskId, pageIndex)
                DownloadServiceActions.ACTION_STOP -> engine.stop()
                else -> engine.startQueue()
            }
            val state = engine.state.value
            if (state.phase == DownloadEnginePhase.IDLE) applyState(state)
        }
        return Service.START_STICKY
    }

    fun onTimeout(startId: Int, fgsType: Int) {
        if (timeoutHandling) return
        timeoutHandling = true
        scope.launch {
            try {
                val state = engine.handleTimeout()
                if (state.phase == DownloadEnginePhase.PAUSED) {
                    restartScheduler.scheduleRestart()
                    leavePausedNotification = true
                    val notification = notifications.build(state)
                    if (foregroundStarted) {
                        host.stopForegroundDetach()
                        foregroundStarted = false
                    }
                    host.notify(notification)
                } else {
                    leavePausedNotification = false
                    if (foregroundStarted) {
                        host.stopForegroundRemove()
                        foregroundStarted = false
                    }
                    host.cancelNotification()
                }
                wakeLock.release()
                host.stopSelf()
            } finally {
                timeoutHandling = false
            }
        }
    }

    fun onDestroy() {
        networkMonitor.stop()
        scope.cancel()
        wakeLock.release()
        if (!leavePausedNotification) {
            host.cancelNotification()
        }
        val state = engine.state.value
        if (state.active) {
            engine.requestRequeueActiveForRestart()
        }
    }

    private fun startForegroundSafely(notification: Notification): Boolean = try {
        host.startForeground(notification)
        foregroundStarted = true
        true
    } catch (e: Exception) {
        Log.w(TAG, "Unable to enter download foreground", e)
        restartScheduler.scheduleRestart()
        host.stopSelf()
        false
    }

    private fun applyState(state: DownloadEngineState) {
        when (state.phase) {
            DownloadEnginePhase.RUNNING,
            DownloadEnginePhase.WAITING_FOR_NETWORK,
            -> {
                wakeLock.acquire()
                leavePausedNotification = false
                val notification = notifications.build(state)
                if (!foregroundStarted) {
                    startForegroundSafely(notification)
                } else {
                    host.notify(notification)
                }
            }
            DownloadEnginePhase.PAUSED -> {
                wakeLock.release()
                leavePausedNotification = true
                val notification = notifications.build(state)
                if (foregroundStarted) {
                    host.stopForegroundDetach()
                    foregroundStarted = false
                }
                host.notify(notification)
                host.stopSelf()
            }
            DownloadEnginePhase.IDLE -> {
                wakeLock.release()
                leavePausedNotification = false
                if (foregroundStarted) {
                    host.stopForegroundRemove()
                    foregroundStarted = false
                }
                host.cancelNotification()
                host.stopSelf()
            }
        }
    }

    private companion object {
        const val TAG = "EmakiDownload"
    }
}
