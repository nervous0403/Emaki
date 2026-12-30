package com.emaki.download

import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.download.DownloadTaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTimeoutPolicyTest {
    private fun task(id: Long, status: DownloadTaskStatus): DownloadTask = DownloadTask(
        id = id,
        gid = id,
        token = "tok-$id",
        title = "Task $id",
        status = status,
    )

    @Test
    fun requiresRestartOnlyForUnfinishedStatuses() {
        assertFalse(DownloadTimeoutPolicy.requiresRestart(emptyList()))
        listOf(
            DownloadTaskStatus.QUEUED,
            DownloadTaskStatus.RESOLVING,
            DownloadTaskStatus.DOWNLOADING,
            DownloadTaskStatus.PAUSED,
        ).forEach { status ->
            assertTrue(status.name, DownloadTimeoutPolicy.requiresRestart(listOf(task(1, status))))
        }
        listOf(
            DownloadTaskStatus.COMPLETED,
            DownloadTaskStatus.FAILED,
            DownloadTaskStatus.CANCELED,
        ).forEach { status ->
            assertFalse(status.name, DownloadTimeoutPolicy.requiresRestart(listOf(task(1, status))))
        }
    }

    @Test
    fun interruptedTasksCheckpointBackToQueued() {
        assertEquals(
            DownloadTaskEvent.ReconcileInterrupted,
            DownloadTimeoutPolicy.checkpointEventFor(DownloadTaskStatus.DOWNLOADING),
        )
        assertEquals(
            DownloadTaskEvent.ReconcileInterrupted,
            DownloadTimeoutPolicy.checkpointEventFor(DownloadTaskStatus.RESOLVING),
        )
        assertNull(DownloadTimeoutPolicy.checkpointEventFor(DownloadTaskStatus.QUEUED))
        assertNull(DownloadTimeoutPolicy.checkpointEventFor(DownloadTaskStatus.PAUSED))
        assertNull(DownloadTimeoutPolicy.checkpointEventFor(DownloadTaskStatus.COMPLETED))
    }

    @Test
    fun timeoutDisplayTaskPrefersQueuedWorkOverPausedWork() {
        val paused = task(1, DownloadTaskStatus.PAUSED)
        val queued = task(2, DownloadTaskStatus.QUEUED)
        assertEquals(queued, DownloadTimeoutPolicy.timeoutDisplayTask(listOf(paused, queued)))
        assertEquals(paused, DownloadTimeoutPolicy.timeoutDisplayTask(listOf(paused)))
        assertNull(DownloadTimeoutPolicy.timeoutDisplayTask(listOf(task(3, DownloadTaskStatus.COMPLETED))))
        assertEquals(6, DownloadTimeoutPolicy.DATA_SYNC_TIMEOUT_HOURS)
        assertEquals(15L, DownloadTimeoutPolicy.RESTART_DELAY_MINUTES)
    }
}
