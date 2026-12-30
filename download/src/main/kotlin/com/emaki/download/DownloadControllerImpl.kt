package com.emaki.download

import android.content.Context
import androidx.core.content.ContextCompat
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.download.DownloadTaskUpdate

/** Starts the single foreground download service; workers and UI go through this entry. */
interface DownloadServiceLauncher {
    fun start(): Boolean
}

class AndroidDownloadServiceLauncher(context: Context) : DownloadServiceLauncher {
    private val appContext = context.applicationContext

    override fun start(): Boolean = runCatching {
        val intent = DownloadServiceActions.intent(appContext, DownloadServiceActions.ACTION_START)
        ContextCompat.startForegroundService(appContext, intent)
    }.isSuccess
}

/** Domain control surface: routes queue commands to the engine and starts the service for work. */
class DownloadControllerImpl(
    private val engine: DownloadEngine,
    private val launcher: DownloadServiceLauncher,
) : DownloadController {
    override fun start() {
        launcher.start()
    }

    override suspend fun stop() = engine.stop()

    override suspend fun pause(taskId: Long) = engine.pause(taskId)

    override suspend fun resume(taskId: Long) = engine.resume(taskId).also { result ->
        if (result is com.emaki.core.common.result.AppResult.Success &&
            result.value is DownloadTaskUpdate.Applied
        ) {
            launcher.start()
        }
    }

    override suspend fun cancel(taskId: Long) = engine.cancel(taskId)

    override suspend fun retry(taskId: Long) = engine.retry(taskId).also { result ->
        if (result is com.emaki.core.common.result.AppResult.Success &&
            result.value is DownloadTaskUpdate.Applied
        ) {
            launcher.start()
        }
    }

    override suspend fun retryPage(taskId: Long, pageIndex: Int): com.emaki.core.common.result.AppResult<DownloadPageUpdate> {
        val result = engine.retryPage(taskId, pageIndex)
        if (result is com.emaki.core.common.result.AppResult.Success) {
            launcher.start()
        }
        return result
    }

    override suspend fun delete(taskIds: List<Long>) = engine.delete(taskIds)
}
