package com.emaki.download

import android.content.Context
import android.content.Intent

object DownloadServiceActions {
    const val ACTION_START = "com.emaki.download.action.START"
    const val ACTION_STOP = "com.emaki.download.action.STOP"
    const val ACTION_PAUSE_TASK = "com.emaki.download.action.PAUSE_TASK"
    const val ACTION_RESUME_TASK = "com.emaki.download.action.RESUME_TASK"
    const val ACTION_CANCEL_TASK = "com.emaki.download.action.CANCEL_TASK"
    const val ACTION_RETRY_TASK = "com.emaki.download.action.RETRY_TASK"
    const val ACTION_RETRY_PAGE = "com.emaki.download.action.RETRY_PAGE"

    const val EXTRA_TASK_ID = "com.emaki.download.extra.TASK_ID"
    const val EXTRA_PAGE_INDEX = "com.emaki.download.extra.PAGE_INDEX"

    const val NOTIFICATION_ID = 0x0D10
    const val CHANNEL_ID = "emaki_downloads"

    fun intent(
        context: Context,
        action: String,
        taskId: Long? = null,
        pageIndex: Int? = null,
    ): Intent = Intent(context, DownloadService::class.java).setAction(action).apply {
        taskId?.let { putExtra(EXTRA_TASK_ID, it) }
        pageIndex?.let { putExtra(EXTRA_PAGE_INDEX, it) }
    }
}
