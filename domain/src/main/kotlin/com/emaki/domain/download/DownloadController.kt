package com.emaki.domain.download

import com.emaki.core.common.result.AppResult

/**
 * Single control surface for the download queue. UI and notifications must drive start, pause,
 * resume, cancel, retry, page retry and delete through this contract; only the `:download`
 * implementation owns the foreground service and queue engine.
 */
interface DownloadController {
    /** Starts or resumes queue processing through the foreground download service. */
    fun start()

    /** Stops the queue engine and checkpoints the active task. */
    suspend fun stop(): AppResult<Unit>

    /** Pauses the given task, cancelling in-flight page requests while keeping completed pages. */
    suspend fun pause(taskId: Long): AppResult<DownloadTaskUpdate>

    /** Resumes a paused task and continues downloading its remaining pages. */
    suspend fun resume(taskId: Long): AppResult<DownloadTaskUpdate>

    /** Cancels the given task: resets its pages and cleans up its files. */
    suspend fun cancel(taskId: Long): AppResult<DownloadTaskUpdate>

    /** Manually retries a failed task, resetting its retry counters and page attempts. */
    suspend fun retry(taskId: Long): AppResult<DownloadTaskUpdate>

    /** Retries a single page and makes sure its task continues downloading. */
    suspend fun retryPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate>

    /** Deletes tasks together with their page rows and downloaded files. */
    suspend fun delete(taskIds: List<Long>): AppResult<DownloadDeleteResult>
}
