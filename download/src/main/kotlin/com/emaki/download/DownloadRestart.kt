package com.emaki.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Schedules or cancels the WorkManager request that only wakes the download service. */
interface DownloadRestartScheduler {
    fun scheduleRestart(delayMinutes: Long = DownloadTimeoutPolicy.RESTART_DELAY_MINUTES)

    fun cancelRestart()
}

class WorkManagerDownloadRestartScheduler(context: Context) : DownloadRestartScheduler {
    private val appContext = context.applicationContext

    override fun scheduleRestart(delayMinutes: Long) {
        val request = OneTimeWorkRequestBuilder<DownloadRestartWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .addTag(DownloadRestartWorker.TAG)
            .build()
        runCatching {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    override fun cancelRestart() {
        runCatching {
            WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "emaki_download_restart"
    }
}

/**
 * Reminder-only worker: it asks the foreground service to start again and never touches the
 * download queue or writes any state, so the service/engine remains the sole queue owner.
 */
class DownloadRestartWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val launched = AndroidDownloadServiceLauncher(applicationContext).start()
        return if (launched) Result.success() else Result.retry()
    }

    companion object {
        const val TAG = "emaki_download_restart"
    }
}
