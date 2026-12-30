package com.emaki.download

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadRestartTest {
    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @Test
    fun schedulerEnqueuesUniqueNetworkConstrainedWorkAndCancelsIt() {
        val scheduler = WorkManagerDownloadRestartScheduler(app)
        scheduler.scheduleRestart(15)

        val workManager = WorkManager.getInstance(app)
        val enqueued = workManager
            .getWorkInfosForUniqueWork(WorkManagerDownloadRestartScheduler.UNIQUE_WORK_NAME)
            .get()
        assertEquals(1, enqueued.size)
        assertEquals(WorkInfo.State.ENQUEUED, enqueued.single().state)
        assertEquals(true, enqueued.single().tags.contains(DownloadRestartWorker.TAG))

        scheduler.cancelRestart()
        val cancelled = workManager
            .getWorkInfosForUniqueWork(WorkManagerDownloadRestartScheduler.UNIQUE_WORK_NAME)
            .get()
        assertEquals(WorkInfo.State.CANCELLED, cancelled.single().state)
    }

    @Test
    fun restartWorkerOnlyStartsDownloadService() = runBlocking {
        val worker = TestListenableWorkerBuilder<DownloadRestartWorker>(app).build()
        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)

        val started = shadowOf(app).nextStartedService
        assertNotNull("Worker must ask the foreground service to start", started)
        assertEquals(DownloadServiceActions.ACTION_START, started.action)
        assertEquals(DownloadService::class.java.name, started.component?.className)
    }
}
