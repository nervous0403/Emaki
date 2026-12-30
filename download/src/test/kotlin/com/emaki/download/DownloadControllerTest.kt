package com.emaki.download

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadControllerTest {
    private class RecordingLauncher : DownloadServiceLauncher {
        var calls: Int = 0
            private set

        override fun start(): Boolean {
            calls += 1
            return true
        }
    }

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var repository: DownloadRepository
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() = runBlocking {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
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

    private fun newController(
        pageSource: TestPageSource,
        fetcher: com.emaki.domain.reader.PageBytesFetcher,
        launcher: RecordingLauncher = RecordingLauncher(),
        settings: com.emaki.domain.settings.SettingsRepository = testSettings(),
    ): Pair<DownloadEngine, DownloadControllerImpl> {
        val engine = testEngine(
            repository = repository,
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = settings,
            scope = newScope(),
        )
        return engine to DownloadControllerImpl(engine, launcher)
    }

    @Test
    fun controllerStartsServiceOnlyForWorkAndDelegatesReads() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val launcher = RecordingLauncher()
        val (engine, controller) = newController(
            pageSource = TestPageSource(pageCount = 3),
            fetcher = fetcher,
            launcher = launcher,
            settings = testSettings(concurrentTasks = 3),
        )
        val taskId = enqueueTask(repository, pageCount = 3)
        controller.start()
        assertEquals(1, launcher.calls)

        engine.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        awaitPageStatus(repository, taskId, 2, DownloadPageStatus.DONE)

        val paused = controller.pause(taskId).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.PAUSED, paused.task.status)
        assertEquals(1, launcher.calls)
        assertEquals(DownloadEnginePhase.PAUSED, engine.state.value.phase)

        blockPage1 = false
        val resumed = controller.resume(taskId).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.DOWNLOADING, resumed.task.status)
        assertEquals(2, launcher.calls)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        val deleted = controller.delete(listOf(taskId)).successOrThrow()
        assertEquals(listOf(taskId), deleted.deletedTaskIds)
        assertEquals(2, launcher.calls)
        assertNull(repository.getTask(taskId).successOrThrow())
    }

    @Test
    fun controllerRetryAndRetryPageStartServiceAndRecover() = runBlocking {
        val broken = AtomicBoolean(true)
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 0 && broken.get()) {
                AppResult.Failure(AppError.Parse(pageType = "page_image", missingFields = listOf("content_type")))
            } else {
                AppResult.Success(TEST_JPEG)
            }
        }
        val launcher = RecordingLauncher()
        val (engine, controller) = newController(
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcher,
            launcher = launcher,
            settings = testSettings(concurrentTasks = 2),
        )
        val taskId = enqueueTask(repository, gid = 3001L, pageCount = 2)
        engine.startQueue()
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.FAILED)
        assertEquals(0, launcher.calls)

        broken.set(false)
        val retried = controller.retry(taskId).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.QUEUED, retried.task.status)
        assertEquals(1, launcher.calls)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        broken.set(true)
        val taskId2 = enqueueTask(repository, gid = 3002L, pageCount = 2)
        engine.startQueue()
        awaitTaskStatus(repository, taskId2, DownloadTaskStatus.FAILED)
        assertEquals(1, launcher.calls)

        broken.set(false)
        val retriedPage = controller.retryPage(taskId2, 0).successOrThrow().appliedOrThrow()
        assertEquals(DownloadPageStatus.PENDING, retriedPage.page.status)
        assertEquals(2, launcher.calls)
        awaitTaskStatus(repository, taskId2, DownloadTaskStatus.COMPLETED)
        assertTrue(repository.getPages(taskId2).successOrThrow().all { it.status == DownloadPageStatus.DONE })
    }

    @Test
    fun controllerRetryPageResumesPausedTask() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val launcher = RecordingLauncher()
        val (engine, controller) = newController(
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcher,
            launcher = launcher,
            settings = testSettings(concurrentTasks = 2),
        )
        val taskId = enqueueTask(repository, pageCount = 2)
        controller.start()
        engine.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        controller.pause(taskId).successOrThrow().appliedOrThrow()
        assertEquals(1, launcher.calls)

        blockPage1 = false
        val retried = controller.retryPage(taskId, 1).successOrThrow().appliedOrThrow()
        assertEquals(DownloadPageStatus.PENDING, retried.page.status)
        assertEquals(2, launcher.calls)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        val indices = fetcher.requests.map { DownloadAddressIndex(it) }
        assertEquals(1, indices.count { it == 0 })
        assertEquals(2, indices.count { it == 1 })
    }

    @Test
    fun controllerRetryPageRequeuesActiveTaskWithoutRedownloadingCompletedPages() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val launcher = RecordingLauncher()
        val (engine, controller) = newController(
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcher,
            launcher = launcher,
            settings = testSettings(concurrentTasks = 2),
        )
        val taskId = enqueueTask(repository, pageCount = 2)
        engine.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)

        blockPage1 = false
        val retried = controller.retryPage(taskId, 1).successOrThrow().appliedOrThrow()
        assertEquals(DownloadPageStatus.PENDING, retried.page.status)
        assertEquals(1, launcher.calls)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        val indices = fetcher.requests.map { DownloadAddressIndex(it) }
        assertEquals(1, indices.count { it == 0 })
        assertEquals(2, indices.count { it == 1 })
        val pages = repository.getPages(taskId).successOrThrow()
        assertTrue(pages.all { it.status == DownloadPageStatus.DONE })
        assertTrue(pages.all { File(it.filePath!!).isFile })
        delay(50)
        assertFalse(engine.state.value.active)
    }
}
