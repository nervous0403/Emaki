package com.emaki.download

import android.app.Application
import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTaskStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadServiceRuntimeTest {
    private class RecordingHost : DownloadServiceRuntime.Host {
        var foreground: Notification? = null
        val foregroundNotifications = mutableListOf<Notification>()
        val posted = mutableListOf<Notification>()
        var detachCount = 0
        var removeCount = 0
        var cancelCount = 0
        var stopSelfCount = 0

        override fun startForeground(notification: Notification) {
            foreground = notification
            foregroundNotifications += notification
        }

        override fun notify(notification: Notification) {
            posted += notification
        }

        override fun cancelNotification() {
            cancelCount += 1
        }

        override fun stopForegroundDetach() {
            detachCount += 1
        }

        override fun stopForegroundRemove() {
            removeCount += 1
        }

        override fun stopSelf() {
            stopSelfCount += 1
        }

        fun allNotifications(): List<Notification> = foregroundNotifications + posted

        fun lastNotification(): Notification? = allNotifications().lastOrNull()
    }

    private class FakeWakeLock : DownloadWakeLock {
        var held = false
        var acquires = 0
        var releases = 0

        override fun acquire() {
            acquires += 1
            held = true
        }

        override fun release() {
            releases += 1
            held = false
        }
    }

    private class FakeRestartScheduler : DownloadRestartScheduler {
        val scheduledDelays = mutableListOf<Long>()
        var cancels = 0

        override fun scheduleRestart(delayMinutes: Long) {
            scheduledDelays += delayMinutes
        }

        override fun cancelRestart() {
            cancels += 1
        }
    }

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var app: Application
    private lateinit var db: EmakiDatabase
    private lateinit var repository: DownloadRepository
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() = runBlocking {
        app = org.robolectric.RuntimeEnvironment.getApplication()
        db = testDatabase(app)
        seedDefaultLabel(db)
        repository = testRepository(db)
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        db.close()
    }

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }

    private fun actionIntent(action: String, taskId: Long? = null, pageIndex: Int? = null): Intent =
        DownloadServiceActions.intent(app, action, taskId, pageIndex)

    private fun Notification.title(): String? =
        extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun Notification.text(): String? =
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    private fun Notification.actionTitles(): List<String> =
        actions.orEmpty().map { it.title.toString() }

    private fun Notification.savedIntent(index: Int): Intent =
        Shadows.shadowOf(actions[index].actionIntent).savedIntent

    @Test
    fun startCommandRunsForegroundUpdatesNotificationAndStopsWhenIdle() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        val page1Gate = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                page1Gate.await()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = TestPageSource(pageCount = 2)
        val settings = testSettings(concurrentTasks = 2)
        val networkMonitor = FakeDownloadNetworkMonitor()
        val engine = testEngine(
            repository = repository,
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = settings,
            networkMonitor = networkMonitor,
            scope = newScope(),
        )
        val host = RecordingHost()
        val wakeLock = FakeWakeLock()
        val scheduler = FakeRestartScheduler()
        val notifications = DownloadNotifications(app)
        val runtime = DownloadServiceRuntime(
            host = host,
            engine = engine,
            notifications = notifications,
            wakeLock = wakeLock,
            networkMonitor = networkMonitor,
            restartScheduler = scheduler,
            scope = newScope(),
        )
        val taskId = enqueueTask(repository, pageCount = 2, title = "Runtime Gallery")

        runtime.onCreate()
        val returned = runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_START))
        assertEquals(Service.START_STICKY, returned)
        assertNotNull(host.foreground)
        assertEquals(1, networkMonitor.startCount)
        assertTrue("ACTION_START must cancel scheduled restarts", scheduler.cancels >= 1)

        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        assertTrue(wakeLock.held)
        awaitUntil(5_000L, "running notification with progress") {
            host.allNotifications().any { notification ->
                notification.title() == "Runtime Gallery" &&
                    notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX) == 2 &&
                    notification.extras.getInt(Notification.EXTRA_PROGRESS) == 1
            }
        }
        val progressNotification = host.allNotifications().last {
            it.title() == "Runtime Gallery" &&
                it.extras.getInt(Notification.EXTRA_PROGRESS_MAX) == 2
        }
        assertEquals(listOf("暂停", "取消"), progressNotification.actionTitles())

        blockPage1 = false
        page1Gate.complete(Unit)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)
        awaitUntil(5_000L, "service stops after idle") {
            host.stopSelfCount >= 1 && host.removeCount >= 1 && host.cancelCount >= 1
        }
        assertFalse(wakeLock.held)
        runtime.onDestroy()
        assertEquals(1, networkMonitor.stopCount)
    }

    @Test
    fun pauseAndResumeActionsUpdatePausedNotificationAndContinueRemainingPages() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val networkMonitor = FakeDownloadNetworkMonitor()
        val engine = testEngine(
            repository = repository,
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 2),
            networkMonitor = networkMonitor,
            scope = newScope(),
        )
        val host = RecordingHost()
        val wakeLock = FakeWakeLock()
        val scheduler = FakeRestartScheduler()
        val runtime = DownloadServiceRuntime(
            host = host,
            engine = engine,
            notifications = DownloadNotifications(app),
            wakeLock = wakeLock,
            networkMonitor = networkMonitor,
            restartScheduler = scheduler,
            scope = newScope(),
        )
        val taskId = enqueueTask(repository, pageCount = 2, title = "Pausable Gallery")
        runtime.onCreate()
        runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_START))
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)

        runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_PAUSE_TASK, taskId))
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.PAUSED)
        awaitUntil(5_000L, "paused notification") { host.detachCount >= 1 && host.posted.isNotEmpty() }
        val pausedNotification = host.lastNotification()!!
        assertEquals("Pausable Gallery", pausedNotification.title())
        assertEquals("已暂停 · 1 / 2 页", pausedNotification.text())
        assertEquals(listOf("继续", "取消"), pausedNotification.actionTitles())
        val resumeIntent = pausedNotification.savedIntent(0)
        assertEquals(DownloadServiceActions.ACTION_RESUME_TASK, resumeIntent.action)
        assertEquals(taskId, resumeIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
        val cancelIntent = pausedNotification.savedIntent(1)
        assertEquals(DownloadServiceActions.ACTION_CANCEL_TASK, cancelIntent.action)
        assertEquals(taskId, cancelIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
        assertFalse(wakeLock.held)
        assertTrue(host.stopSelfCount >= 1)
        val requestsAtPause = fetcher.requests.size
        delay(150)
        assertEquals(requestsAtPause, fetcher.requests.size)

        blockPage1 = false
        runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_RESUME_TASK, taskId))
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)
        awaitUntil(5_000L, "service stops after completion") {
            host.removeCount >= 1 && host.cancelCount >= 1 && host.stopSelfCount >= 2
        }
        assertFalse(wakeLock.held)
        val indices = fetcher.requests.map { DownloadAddressIndex(it) }
        assertEquals(1, indices.count { it == 0 })
        assertEquals(2, indices.count { it == 1 })
        runtime.onDestroy()
    }

    @Test
    fun cancelActionCleansTaskAndRemovesNotification() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val networkMonitor = FakeDownloadNetworkMonitor()
        val engine = testEngine(
            repository = repository,
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 2),
            networkMonitor = networkMonitor,
            scope = newScope(),
        )
        val host = RecordingHost()
        val wakeLock = FakeWakeLock()
        val runtime = DownloadServiceRuntime(
            host = host,
            engine = engine,
            notifications = DownloadNotifications(app),
            wakeLock = wakeLock,
            networkMonitor = networkMonitor,
            restartScheduler = FakeRestartScheduler(),
            scope = newScope(),
        )
        val taskId = enqueueTask(repository, pageCount = 2, title = "Cancel Gallery")
        runtime.onCreate()
        runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_START))
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskId).successOrThrow().first().filePath!!
        assertTrue(File(page0Path).isFile)

        runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_CANCEL_TASK, taskId))
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.CANCELED)
        awaitUntil(5_000L, "cancel clears notification") {
            host.removeCount >= 1 && host.cancelCount >= 1 && host.stopSelfCount >= 1
        }
        assertFalse(File(page0Path).exists())
        assertNotNull(repository.getTask(taskId).successOrThrow())
        assertTrue(
            repository.getPages(taskId).successOrThrow().all {
                it.status == DownloadPageStatus.PENDING && it.filePath == null
            },
        )
        assertFalse(wakeLock.held)
        runtime.onDestroy()
    }

    @Test
    fun timeoutCheckpointPostsPausedNotificationSchedulesRestartAndResumesRemainingPages() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val networkMonitor = FakeDownloadNetworkMonitor()
        val root = tempFolder.freshStorageRoot()
        val engine = testEngine(
            repository = repository,
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcher,
            storage = testStorage(root),
            settings = testSettings(concurrentTasks = 2),
            networkMonitor = networkMonitor,
            scope = newScope(),
        )
        val host = RecordingHost()
        val wakeLock = FakeWakeLock()
        val scheduler = FakeRestartScheduler()
        val runtime = DownloadServiceRuntime(
            host = host,
            engine = engine,
            notifications = DownloadNotifications(app),
            wakeLock = wakeLock,
            networkMonitor = networkMonitor,
            restartScheduler = scheduler,
            scope = newScope(),
        )
        val taskId = enqueueTask(repository, pageCount = 2, title = "Timeout Gallery")
        runtime.onCreate()
        runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_START))
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskId).successOrThrow().first().filePath!!
        assertTrue(File(page0Path).isFile)

        runtime.onTimeout(startId = 1, fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        awaitUntil(5_000L, "timeout checkpoint notification") {
            scheduler.scheduledDelays.isNotEmpty() && host.detachCount >= 1 && host.stopSelfCount >= 1
        }
        assertEquals(listOf(15L), scheduler.scheduledDelays)
        val timeoutNotification = host.lastNotification()!!
        assertEquals("Timeout Gallery", timeoutNotification.title())
        assertEquals("下载已暂停，点击继续", timeoutNotification.text())
        assertEquals(listOf("继续", "取消"), timeoutNotification.actionTitles())
        assertEquals(DownloadServiceActions.ACTION_START, timeoutNotification.savedIntent(0).action)
        val cancelIntent = timeoutNotification.savedIntent(1)
        assertEquals(DownloadServiceActions.ACTION_CANCEL_TASK, cancelIntent.action)
        assertEquals(taskId, cancelIntent.getLongExtra(DownloadServiceActions.EXTRA_TASK_ID, -1L))
        assertFalse(wakeLock.held)
        val taskAfterTimeout = repository.getTask(taskId).successOrThrow()!!
        assertEquals(DownloadTaskStatus.QUEUED, taskAfterTimeout.status)
        val pagesAfterTimeout = repository.getPages(taskId).successOrThrow()
        assertEquals(DownloadPageStatus.DONE, pagesAfterTimeout[0].status)
        assertEquals(page0Path, pagesAfterTimeout[0].filePath)
        assertEquals(DownloadPageStatus.PENDING, pagesAfterTimeout[1].status)
        assertTrue(File(page0Path).isFile)
        val requestsAtTimeout = fetcher.requests.size
        delay(150)
        assertEquals(requestsAtTimeout, fetcher.requests.size)
        runtime.onDestroy()

        blockPage1 = false
        val host2 = RecordingHost()
        val wakeLock2 = FakeWakeLock()
        val scheduler2 = FakeRestartScheduler()
        val runtime2 = DownloadServiceRuntime(
            host = host2,
            engine = engine,
            notifications = DownloadNotifications(app),
            wakeLock = wakeLock2,
            networkMonitor = networkMonitor,
            restartScheduler = scheduler2,
            scope = newScope(),
        )
        runtime2.onCreate()
        runtime2.onStartCommand(actionIntent(DownloadServiceActions.ACTION_START))
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)
        awaitUntil(5_000L, "restarted service stops") {
            host2.stopSelfCount >= 1 && host2.removeCount >= 1 && host2.cancelCount >= 1
        }
        assertTrue(scheduler2.cancels >= 1)
        assertFalse(wakeLock2.held)
        val indices = fetcher.requests.map { DownloadAddressIndex(it) }
        assertEquals(1, indices.count { it == 0 })
        assertEquals(2, indices.count { it == 1 })
        assertTrue(File(page0Path).isFile)
        runtime2.onDestroy()
    }

    @Test
    fun serviceDestroyWhileActiveRequeuesInterruptedTaskSoNextStartSkipsCompletedPages() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val networkMonitor = FakeDownloadNetworkMonitor()
        val engine = testEngine(
            repository = repository,
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 2),
            networkMonitor = networkMonitor,
            scope = newScope(),
        )
        val host = RecordingHost()
        val wakeLock = FakeWakeLock()
        val runtime = DownloadServiceRuntime(
            host = host,
            engine = engine,
            notifications = DownloadNotifications(app),
            wakeLock = wakeLock,
            networkMonitor = networkMonitor,
            restartScheduler = FakeRestartScheduler(),
            scope = newScope(),
        )
        val taskId = enqueueTask(repository, pageCount = 2, title = "Recoverable Gallery")
        runtime.onCreate()
        runtime.onStartCommand(actionIntent(DownloadServiceActions.ACTION_START))
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskId).successOrThrow().first().filePath!!
        assertTrue(File(page0Path).isFile)

        runtime.onDestroy()
        awaitUntil(5_000L, "task requeued after service destroy") {
            repository.getTask(taskId).successOrThrow()?.status == DownloadTaskStatus.QUEUED
        }
        val pagesAfterDestroy = repository.getPages(taskId).successOrThrow()
        assertEquals(DownloadPageStatus.DONE, pagesAfterDestroy[0].status)
        assertEquals(page0Path, pagesAfterDestroy[0].filePath)
        assertEquals(DownloadPageStatus.PENDING, pagesAfterDestroy[1].status)
        assertTrue(File(page0Path).isFile)

        blockPage1 = false
        val host2 = RecordingHost()
        val wakeLock2 = FakeWakeLock()
        val runtime2 = DownloadServiceRuntime(
            host = host2,
            engine = engine,
            notifications = DownloadNotifications(app),
            wakeLock = wakeLock2,
            networkMonitor = networkMonitor,
            restartScheduler = FakeRestartScheduler(),
            scope = newScope(),
        )
        runtime2.onCreate()
        runtime2.onStartCommand(actionIntent(DownloadServiceActions.ACTION_START))
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)
        val indices = fetcher.requests.map { DownloadAddressIndex(it) }
        assertEquals(1, indices.count { it == 0 })
        assertEquals(2, indices.count { it == 1 })
        assertTrue(File(page0Path).isFile)
        runtime2.onDestroy()
    }
}
