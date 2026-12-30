package com.emaki.download

import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.download.DownloadTaskStatus

/**
 * Policy for Android 15+ `dataSync` foreground service time limits. When the system timeout
 * arrives the engine checkpoints the active task back into the queue (keeping completed pages),
 * and WorkManager only requests the service to start again later; it never writes queue state.
 */
object DownloadTimeoutPolicy {
    /** Android 15 allows 6 hours of `dataSync` foreground service time per 24 hours. */
    const val DATA_SYNC_TIMEOUT_HOURS = 6
    const val RESTART_DELAY_MINUTES = 15L

    private val unfinishedStatuses = setOf(
        DownloadTaskStatus.QUEUED,
        DownloadTaskStatus.RESOLVING,
        DownloadTaskStatus.DOWNLOADING,
        DownloadTaskStatus.PAUSED,
    )

    fun requiresRestart(tasks: List<DownloadTask>): Boolean = tasks.any { it.status in unfinishedStatuses }

    /** Interrupted tasks return to QUEUED so a later service start/resume continues remaining pages. */
    fun checkpointEventFor(status: DownloadTaskStatus): DownloadTaskEvent? = when (status) {
        DownloadTaskStatus.RESOLVING, DownloadTaskStatus.DOWNLOADING -> DownloadTaskEvent.ReconcileInterrupted
        else -> null
    }

    /** Queued work is preferred for the timeout notification because it can resume automatically. */
    fun timeoutDisplayTask(tasks: List<DownloadTask>): DownloadTask? =
        tasks.firstOrNull {
            it.status == DownloadTaskStatus.QUEUED ||
                it.status == DownloadTaskStatus.RESOLVING ||
                it.status == DownloadTaskStatus.DOWNLOADING
        } ?: tasks.firstOrNull { it.status == DownloadTaskStatus.PAUSED }
}
