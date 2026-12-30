package com.emaki.download

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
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
import org.robolectric.annotation.Config
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@Suppress("DEPRECATION")
class DownloadEngineTest {
    @get:Rule
    val server = MockWebServer()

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

    private fun newEngine(
        pageSource: TestPageSource,
        fetcher: com.emaki.domain.reader.PageBytesFetcher,
        storage: DownloadPageStorage,
        settings: com.emaki.domain.settings.SettingsRepository = testSettings(),
        networkMonitor: DownloadNetworkMonitor = FakeDownloadNetworkMonitor(),
        delays: MutableList<Long> = mutableListOf(),
        scope: CoroutineScope = newScope(),
    ): DownloadEngine = testEngine(
        repository = repository,
        pageSource = pageSource,
        fetcher = fetcher,
        storage = storage,
        settings = settings,
        networkMonitor = networkMonitor,
        delays = delays,
        scope = scope,
    )

    private fun imageResponse(index: Int): MockResponse =
        MockResponse()
            .setHeader("Content-Type", "image/jpeg")
            .setBody("page-$index")

    private fun galleryAwareSource(pageCounts: Map<Long, Int>): TestPageSource {
        val source = TestPageSource()
        source.onPageList = { gallery ->
            val count = pageCounts.getValue(gallery.gid)
            AppResult.Success(
                ReaderPageList(
                    gallery = gallery,
                    pages = (0 until count).map { index ->
                        ReaderPage(index = index, pageUrl = "https://e-hentai.org/s/${gallery.gid}/$index")
                    },
                ),
            )
        }
        source.onResolvePage = { gallery, page ->
            AppResult.Success(
                ReaderPageAddress.Remote(
                    imageUrl = "https://img.test/g/${gallery.gid}/${page.index}.jpg",
                    referer = "https://e-hentai.org/g/${gallery.gid}/tok-${gallery.gid}/",
                    pageUrl = page.pageUrl,
                ),
            )
        }
        return source
    }

    private fun ReaderPageAddress.urlGidAndIndex(): Pair<Long, Int>? {
        val url = (this as? ReaderPageAddress.Remote)?.imageUrl ?: return null
        val match = Regex("""/g/(\d+)/(\d+)\.jpg""").find(url) ?: return null
        return match.groupValues[1].toLong() to match.groupValues[2].toInt()
    }

    @Test
    fun mockServerDownloadsAllPagesWritesFilesAndCompletesTask() = runBlocking {
        val paths = Collections.synchronizedList(mutableListOf<String>())
        val referers = Collections.synchronizedList(mutableListOf<String?>())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                paths += path
                referers += request.getHeader("Referer")
                return imageResponse(pageIndexFromUrl(path) ?: 0)
            }
        }
        val base = server.url("/").toString()
        val pageSource = TestPageSource(
            pageCount = 3,
            imageUrlFor = { index -> server.url("/img/$index.jpg").toString() },
            referer = base + "g/1/tok/",
        )
        val root = tempFolder.freshStorageRoot()
        val taskId = enqueueTask(repository, pageCount = 3, title = "HTTP Gallery")
        val fetcher = httpImageFetcher()
        val engine = newEngine(pageSource, fetcher, testStorage(root))

        engine.startQueue()
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        val task = repository.getTask(taskId).successOrThrow()!!
        assertEquals(DownloadTaskStatus.COMPLETED, task.status)
        assertNotNull(task.completedAt)
        assertNull(task.errorMessage)
        val pages = repository.getPages(taskId).successOrThrow()
        assertEquals(3, pages.size)
        pages.forEach { page ->
            assertEquals(DownloadPageStatus.DONE, page.status)
            val path = page.filePath!!
            val file = File(path)
            assertTrue("missing ${page.filePath}", file.isFile)
            assertEquals("page-${page.pageIndex}".toByteArray().toList(), file.readBytes().toList())
            assertEquals(file.length(), page.sizeBytes)
        }
        assertEquals(3, paths.size)
        assertEquals(setOf("/img/0.jpg", "/img/1.jpg", "/img/2.jpg"), paths.toSet())
        assertEquals(1, pageSource.pageListRequests.size)
        assertEquals(setOf(0, 1, 2), pageSource.resolveRequests.toSet())
        assertTrue(referers.all { it == base + "g/1/tok/" })
    }

    @Test
    fun mockServerRetriesFailedPageWithBackoffAndSkipsCompletedPages() = runBlocking {
        val attemptsByPage = ConcurrentHashMap<Int, AtomicInteger>()
        val paths = Collections.synchronizedList(mutableListOf<String>())
        val failureLock = Any()
        var failuresLeft = 2
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                paths += path
                val index = pageIndexFromUrl(path) ?: 0
                attemptsByPage.computeIfAbsent(index) { AtomicInteger() }.incrementAndGet()
                val fail = synchronized(failureLock) {
                    if (index == 1 && failuresLeft > 0) {
                        failuresLeft -= 1
                        true
                    } else {
                        false
                    }
                }
                return if (fail) {
                    MockResponse().setResponseCode(500).setBody("error")
                } else {
                    imageResponse(index)
                }
            }
        }
        val pageSource = TestPageSource(
            pageCount = 3,
            imageUrlFor = { index -> server.url("/img/$index.jpg").toString() },
        )
        val delays = mutableListOf<Long>()
        val taskId = enqueueTask(repository, pageCount = 3)
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = httpImageFetcher(),
            storage = testStorage(tempFolder.freshStorageRoot()),
            delays = delays,
        )

        engine.startQueue()
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        assertEquals(listOf(500L, 1_000L), delays)
        assertEquals(1, attemptsByPage.getValue(0).get())
        assertEquals(3, attemptsByPage.getValue(1).get())
        assertEquals(1, attemptsByPage.getValue(2).get())
        val task = repository.getTask(taskId).successOrThrow()!!
        assertEquals(2, task.retryCount)
        assertNull(task.errorMessage)
        val pages = repository.getPages(taskId).successOrThrow()
        assertEquals(3, pages[1].attemptCount)
        assertTrue(pages.all { it.status == DownloadPageStatus.DONE })
        assertEquals(5, paths.size)
    }

    @Test
    fun nonRetryableFailureLeavesTaskFailedWithoutAutoRetryAndManualRetryRecovers() = runBlocking {
        val broken = AtomicBoolean(true)
        val requestsByPage = ConcurrentHashMap<Int, AtomicInteger>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val index = pageIndexFromUrl(path) ?: 0
                requestsByPage.computeIfAbsent(index) { AtomicInteger() }.incrementAndGet()
                return if (index == 1 && broken.get()) {
                    MockResponse().setHeader("Content-Type", "text/html").setBody("<html>login</html>")
                } else {
                    imageResponse(index)
                }
            }
        }
        val pageSource = TestPageSource(
            pageCount = 3,
            imageUrlFor = { index -> server.url("/img/$index.jpg").toString() },
        )
        val delays = mutableListOf<Long>()
        val taskId = enqueueTask(repository, pageCount = 3)
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = httpImageFetcher(),
            storage = testStorage(tempFolder.freshStorageRoot()),
            delays = delays,
        )

        engine.startQueue()
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.FAILED)

        val failedTask = repository.getTask(taskId).successOrThrow()!!
        assertEquals(0, failedTask.retryCount)
        assertEquals("error_parse", failedTask.errorMessage)
        assertTrue(delays.isEmpty())
        val failedPage = repository.getPages(taskId).successOrThrow().first { it.pageIndex == 1 }
        assertEquals(DownloadPageStatus.FAILED, failedPage.status)
        assertEquals(1, failedPage.attemptCount)
        awaitUntil(5_000L, "engine idle after failure") {
            engine.state.value.phase == DownloadEnginePhase.IDLE
        }

        broken.set(false)
        val retried = engine.retry(taskId).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.QUEUED, retried.task.status)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        assertEquals(1, requestsByPage.getValue(0).get())
        assertEquals(2, requestsByPage.getValue(1).get())
        assertEquals(1, requestsByPage.getValue(2).get())
        val recoveredPage = repository.getPages(taskId).successOrThrow().first { it.pageIndex == 1 }
        assertEquals(DownloadPageStatus.DONE, recoveredPage.status)
        assertEquals(1, recoveredPage.attemptCount)
    }

    @Test
    fun pausedTaskCancelsInFlightRequestAndResumeOnlyDownloadsRemainingPages() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = TestPageSource(pageCount = 3)
        val settings = testSettings(concurrentTasks = 3)
        val taskId = enqueueTask(repository, pageCount = 3)
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = settings,
        )

        engine.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        awaitPageStatus(repository, taskId, 2, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskId).successOrThrow().first().filePath!!
        assertTrue(File(page0Path).isFile)

        val paused = engine.pause(taskId).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.PAUSED, paused.task.status)
        assertEquals(DownloadEnginePhase.PAUSED, engine.state.value.phase)
        val pagesAfterPause = repository.getPages(taskId).successOrThrow()
        assertEquals(DownloadPageStatus.DONE, pagesAfterPause[0].status)
        assertEquals(page0Path, pagesAfterPause[0].filePath)
        assertEquals(DownloadPageStatus.DONE, pagesAfterPause[2].status)
        assertEquals(DownloadPageStatus.PENDING, pagesAfterPause[1].status)
        assertTrue(File(page0Path).isFile)
        val requestsAtPause = fetcher.requests.size
        delay(150)
        assertEquals("paused task must not issue network requests", requestsAtPause, fetcher.requests.size)

        blockPage1 = false
        val resumed = engine.resume(taskId).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.DOWNLOADING, resumed.task.status)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        val pages = repository.getPages(taskId).successOrThrow()
        assertTrue(pages.all { it.status == DownloadPageStatus.DONE })
        assertTrue(File(page0Path).isFile)
        val requestedIndices = fetcher.requests.map { DownloadAddressIndex(it) }
        assertEquals(1, requestedIndices.count { it == 0 })
        assertEquals(2, requestedIndices.count { it == 1 })
        assertEquals(1, requestedIndices.count { it == 2 })
        assertEquals(4, fetcher.requests.size)
    }

    @Test
    fun pageConcurrencyIsBoundedByDownloadSettings() = runBlocking {
        val inFlight = AtomicInteger(0)
        val maxInFlight = AtomicInteger(0)
        val twoArrived = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val fetcher = TestPageFetcher { _, _ ->
            val current = inFlight.incrementAndGet()
            maxInFlight.updateAndGet { maxOf(it, current) }
            if (current == 2) twoArrived.complete(Unit)
            gate.await()
            inFlight.decrementAndGet()
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = TestPageSource(pageCount = 5)
        val taskId = enqueueTask(repository, pageCount = 5)
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 2),
        )

        engine.startQueue()
        withTimeout(5_000L) { twoArrived.await() }
        delay(150)
        assertEquals(2, maxInFlight.get())
        gate.complete(Unit)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        assertEquals(2, maxInFlight.get())
        assertEquals(5, fetcher.requests.size)
        assertTrue(repository.getPages(taskId).successOrThrow().all { it.status == DownloadPageStatus.DONE })
    }

    @Test
    fun cancelAndDeleteCleanFilesAndRowsWhileStoppingNetworkRequests() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = TestPageSource(pageCount = 2)
        val settings = testSettings(concurrentTasks = 2)
        val root = tempFolder.freshStorageRoot()
        val taskA = enqueueTask(repository, gid = 2001L, pageCount = 2, title = "Cancel Me")
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(root),
            settings = settings,
        )

        engine.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskA, 0, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskA).successOrThrow().first().filePath!!
        assertTrue(File(page0Path).isFile)

        val canceled = engine.cancel(taskA).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.CANCELED, canceled.task.status)
        assertFalse("cancel must delete downloaded files", File(page0Path).exists())
        val keptTask = repository.getTask(taskA).successOrThrow()
        assertNotNull("cancel keeps the task row", keptTask)
        val pagesAfterCancel = repository.getPages(taskA).successOrThrow()
        assertTrue(pagesAfterCancel.all { it.status == DownloadPageStatus.PENDING && it.filePath == null })
        val requestsAfterCancel = fetcher.requests.size
        delay(150)
        assertEquals(requestsAfterCancel, fetcher.requests.size)

        blockPage1 = false
        val taskB = enqueueTask(repository, gid = 2002L, pageCount = 2, title = "Delete Me")
        engine.startQueue()
        awaitTaskStatus(repository, taskB, DownloadTaskStatus.COMPLETED)
        val taskBFiles = repository.getPages(taskB).successOrThrow().mapNotNull { it.filePath }
        assertEquals(2, taskBFiles.size)
        assertTrue(taskBFiles.all { File(it).isFile })
        val deleted = engine.delete(listOf(taskB)).successOrThrow()
        assertEquals(listOf(taskB), deleted.deletedTaskIds)
        assertNull(repository.getTask(taskB).successOrThrow())
        assertTrue(repository.getPages(taskB).successOrThrow().isEmpty())
        assertTrue(taskBFiles.none { File(it).exists() })

        val pageC1Started = CompletableDeferred<Unit>()
        val blockC = AtomicBoolean(true)
        val fetcherForC = TestPageFetcher { index, _ ->
            if (index == 1 && blockC.get()) {
                pageC1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val taskC = enqueueTask(repository, gid = 2003L, pageCount = 2, title = "Delete Active")
        val engineC = newEngine(
            pageSource = TestPageSource(pageCount = 2),
            fetcher = fetcherForC,
            storage = testStorage(root),
            settings = settings,
        )
        engineC.startQueue()
        withTimeout(5_000L) { pageC1Started.await() }
        awaitPageStatus(repository, taskC, 0, DownloadPageStatus.DONE)
        val taskCPath = repository.getPages(taskC).successOrThrow().first().filePath!!
        assertTrue(File(taskCPath).isFile)
        val deletedActive = engineC.delete(listOf(taskC)).successOrThrow()
        assertEquals(listOf(taskC), deletedActive.deletedTaskIds)
        assertFalse(File(taskCPath).exists())
        assertNull(repository.getTask(taskC).successOrThrow())
    }

    @Test
    fun restartAfterProcessDeathRepairsQueueAndSkipsCompletedPages() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher1 = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = TestPageSource(pageCount = 3)
        val settings = testSettings(concurrentTasks = 3)
        val root = tempFolder.freshStorageRoot()
        val taskId = enqueueTask(repository, pageCount = 3)
        val scope1 = newScope()
        val engine1 = newEngine(
            pageSource = pageSource,
            fetcher = fetcher1,
            storage = testStorage(root),
            settings = settings,
            scope = scope1,
        )
        engine1.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        awaitPageStatus(repository, taskId, 2, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskId).successOrThrow().first().filePath!!
        val page2Path = repository.getPages(taskId).successOrThrow().first { it.pageIndex == 2 }.filePath!!
        val beforeKill = repository.getTask(taskId).successOrThrow()!!
        assertEquals(DownloadTaskStatus.DOWNLOADING, beforeKill.status)
        val beforePages = repository.getPages(taskId).successOrThrow()
        assertEquals(DownloadPageStatus.DONE, beforePages[0].status)
        assertEquals(DownloadPageStatus.DOWNLOADING, beforePages[1].status)
        assertEquals(DownloadPageStatus.DONE, beforePages[2].status)

        val scopeJob = scope1.coroutineContext[Job]!!
        scope1.cancel()
        scopeJob.join()
        assertEquals(
            DownloadTaskStatus.DOWNLOADING,
            repository.getTask(taskId).successOrThrow()!!.status,
        )

        blockPage1 = false
        val fetcher2 = TestPageFetcher { _, _ -> AppResult.Success(TEST_JPEG) }
        val engine2 = newEngine(
            pageSource = TestPageSource(pageCount = 3),
            fetcher = fetcher2,
            storage = testStorage(root),
            settings = settings,
            scope = newScope(),
        )
        engine2.startQueue()
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        assertTrue(File(page0Path).isFile)
        assertTrue(File(page2Path).isFile)
        val resumedIndices = fetcher2.requests.mapNotNull { DownloadAddressIndex(it) }
        assertEquals(listOf(1), resumedIndices)
        assertEquals(1, fetcher2.requests.size)
        val pages = repository.getPages(taskId).successOrThrow()
        assertTrue(pages.all { it.status == DownloadPageStatus.DONE })
        assertEquals(page0Path, pages[0].filePath)
        assertEquals(page2Path, pages[2].filePath)
    }

    @Test
    fun offlineStartWaitsForNetworkWithoutConsumingAttempts() = runBlocking {
        val monitor = FakeDownloadNetworkMonitor(initialOnline = false)
        val pageSource = TestPageSource(pageCount = 2)
        val fetcher = TestPageFetcher()
        val taskId = enqueueTask(repository, pageCount = 2)
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            networkMonitor = monitor,
        )

        engine.startQueue()
        awaitUntil(5_000L, "waiting for network") {
            engine.state.value.phase == DownloadEnginePhase.WAITING_FOR_NETWORK
        }
        val waitingTask = repository.getTask(taskId).successOrThrow()!!
        assertEquals(DownloadTaskStatus.RESOLVING, waitingTask.status)
        delay(150)
        assertTrue(pageSource.pageListRequests.isEmpty())
        assertTrue(fetcher.requests.isEmpty())

        monitor.setOnline(true)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)
        assertEquals(1, pageSource.pageListRequests.size)
        assertTrue(repository.getPages(taskId).successOrThrow().all { it.attemptCount == 1 })
    }

    @Test
    fun midDownloadOfflineWaitRetriesSamePageAttemptAfterReconnect() = runBlocking {
        val monitor = FakeDownloadNetworkMonitor(initialOnline = true)
        val droppedOnce = AtomicBoolean(false)
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && droppedOnce.compareAndSet(false, true)) {
                monitor.setOnline(false)
                AppResult.Failure(AppError.Offline)
            } else {
                AppResult.Success(TEST_JPEG)
            }
        }
        val pageSource = TestPageSource(pageCount = 2)
        val taskId = enqueueTask(repository, pageCount = 2)
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 1),
            networkMonitor = monitor,
        )

        engine.startQueue()
        awaitUntil(5_000L, "waiting for network after drop") {
            engine.state.value.phase == DownloadEnginePhase.WAITING_FOR_NETWORK
        }
        val page1Waiting = repository.getPages(taskId).successOrThrow().first { it.pageIndex == 1 }
        assertEquals(DownloadPageStatus.DOWNLOADING, page1Waiting.status)
        assertEquals(1, page1Waiting.attemptCount)
        val requestsWhileOffline = fetcher.requests.size
        delay(150)
        assertEquals(requestsWhileOffline, fetcher.requests.size)

        monitor.setOnline(true)
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)
        val pages = repository.getPages(taskId).successOrThrow()
        assertTrue(pages.all { it.status == DownloadPageStatus.DONE })
        assertEquals(1, pages.first { it.pageIndex == 1 }.attemptCount)
        assertEquals(2, fetcher.requests.count { DownloadAddressIndex(it) == 1 })
        assertEquals(1, fetcher.requests.count { DownloadAddressIndex(it) == 0 })
    }

    @Test
    fun timeoutCheckpointsInterruptedTaskKeepsCompletedPagesAndResumesAfterRestart() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = TestPageSource(pageCount = 3)
        val settings = testSettings(concurrentTasks = 3)
        val root = tempFolder.freshStorageRoot()
        val taskId = enqueueTask(repository, pageCount = 3, title = "Timeout Gallery")
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(root),
            settings = settings,
        )

        engine.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        awaitPageStatus(repository, taskId, 2, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskId).successOrThrow().first().filePath!!
        val page2Path = repository.getPages(taskId).successOrThrow().first { it.pageIndex == 2 }.filePath!!
        assertTrue(File(page0Path).isFile)
        assertTrue(File(page2Path).isFile)

        val state = engine.handleTimeout()
        assertEquals(DownloadEnginePhase.PAUSED, state.phase)
        assertEquals(DownloadTaskStatus.QUEUED, state.taskStatus)
        assertEquals(taskId, state.taskId)
        assertEquals("Timeout Gallery", state.title)
        assertEquals(2, state.progress!!.donePages)
        val taskAfterTimeout = repository.getTask(taskId).successOrThrow()!!
        assertEquals(DownloadTaskStatus.QUEUED, taskAfterTimeout.status)
        val pagesAfterTimeout = repository.getPages(taskId).successOrThrow()
        assertEquals(DownloadPageStatus.DONE, pagesAfterTimeout[0].status)
        assertEquals(page0Path, pagesAfterTimeout[0].filePath)
        assertEquals(DownloadPageStatus.PENDING, pagesAfterTimeout[1].status)
        assertEquals(DownloadPageStatus.DONE, pagesAfterTimeout[2].status)
        assertEquals(page2Path, pagesAfterTimeout[2].filePath)
        assertTrue(File(page0Path).isFile)
        assertTrue(File(page2Path).isFile)
        val requestsAtTimeout = fetcher.requests.size
        delay(150)
        assertEquals(requestsAtTimeout, fetcher.requests.size)

        blockPage1 = false
        engine.startQueue()
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)

        assertEquals(1, fetcher.requests.count { DownloadAddressIndex(it) == 0 })
        assertEquals(2, fetcher.requests.count { DownloadAddressIndex(it) == 1 })
        assertEquals(1, fetcher.requests.count { DownloadAddressIndex(it) == 2 })
        assertTrue(repository.getPages(taskId).successOrThrow().all { it.status == DownloadPageStatus.DONE })
        assertTrue(File(page0Path).isFile)
        assertTrue(File(page2Path).isFile)
    }

    @Test
    fun pauseDuringResolvingWaitsForResolutionThenPausesWithoutPageRequests() = runBlocking {
        val listStarted = CompletableDeferred<Unit>()
        val listGate = CompletableDeferred<Unit>()
        val pageSource = TestPageSource(pageCount = 2)
        pageSource.onPageList = { gallery ->
            listStarted.complete(Unit)
            listGate.await()
            AppResult.Success(
                ReaderPageList(
                    gallery = gallery,
                    pages = (0 until 2).map { index ->
                        ReaderPage(index = index, pageUrl = "https://e-hentai.org/s/abc/$index")
                    },
                ),
            )
        }
        val fetcher = TestPageFetcher()
        val taskId = enqueueTask(repository, pageCount = 2)
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
        )

        engine.startQueue()
        withTimeout(5_000L) { listStarted.await() }
        val pauseJob = async { engine.pause(taskId) }
        delay(200)
        listGate.complete(Unit)
        val paused = withTimeout(5_000L) { pauseJob.await() }.successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.PAUSED, paused.task.status)
        assertEquals(DownloadEnginePhase.PAUSED, engine.state.value.phase)
        assertTrue("paused resolution must not request page images", fetcher.requests.isEmpty())
        assertTrue(
            repository.getPages(taskId).successOrThrow().all { it.status == DownloadPageStatus.PENDING },
        )
    }

    @Test
    fun stopCheckpointsActiveDownloadAsPausedAndResumeContinuesRemainingPages() = runBlocking {
        val page1Started = CompletableDeferred<Unit>()
        var blockPage1 = true
        val fetcher = TestPageFetcher { index, _ ->
            if (index == 1 && blockPage1) {
                page1Started.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val taskId = enqueueTask(repository, pageCount = 3)
        val engine = newEngine(
            pageSource = TestPageSource(pageCount = 3),
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 3),
        )

        engine.startQueue()
        withTimeout(5_000L) { page1Started.await() }
        awaitPageStatus(repository, taskId, 0, DownloadPageStatus.DONE)
        awaitPageStatus(repository, taskId, 2, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskId).successOrThrow().first().filePath!!

        engine.stop().successOrThrow()
        val stoppedTask = repository.getTask(taskId).successOrThrow()!!
        assertEquals(DownloadTaskStatus.PAUSED, stoppedTask.status)
        assertEquals(DownloadEnginePhase.PAUSED, engine.state.value.phase)
        val pagesAfterStop = repository.getPages(taskId).successOrThrow()
        assertEquals(DownloadPageStatus.DONE, pagesAfterStop[0].status)
        assertEquals(DownloadPageStatus.PENDING, pagesAfterStop[1].status)
        assertEquals(DownloadPageStatus.DONE, pagesAfterStop[2].status)
        assertTrue(File(page0Path).isFile)
        val requestsAtStop = fetcher.requests.size
        delay(150)
        assertEquals(requestsAtStop, fetcher.requests.size)

        blockPage1 = false
        engine.resume(taskId).successOrThrow().appliedOrThrow()
        awaitTaskStatus(repository, taskId, DownloadTaskStatus.COMPLETED)
        val indices = fetcher.requests.map { DownloadAddressIndex(it) }
        assertEquals(1, indices.count { it == 0 })
        assertEquals(2, indices.count { it == 1 })
        assertEquals(1, indices.count { it == 2 })
        assertTrue(repository.getPages(taskId).successOrThrow().all { it.status == DownloadPageStatus.DONE })
        assertTrue(File(page0Path).isFile)
    }

    @Test
    fun pauseActiveTaskAdvancesQueueToNextQueuedTaskAndResumeKeepsSingleActiveTask() = runBlocking {
        val gidA = 3001L
        val gidB = 3002L
        val taskA = enqueueTask(repository, gid = gidA, pageCount = 2, title = "Active")
        val taskB = enqueueTask(repository, gid = gidB, pageCount = 1, title = "Next")
        val aBlocked = CompletableDeferred<Unit>()
        val blockFirstAttempt = AtomicBoolean(true)
        val fetcher = TestPageFetcher { _, address ->
            val url = (address as? ReaderPageAddress.Remote)?.imageUrl.orEmpty()
            if (url.contains("/g/$gidA/1.jpg") && blockFirstAttempt.compareAndSet(true, false)) {
                aBlocked.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = galleryAwareSource(mapOf(gidA to 2, gidB to 1))
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 2),
        )

        engine.startQueue()
        withTimeout(5_000L) { aBlocked.await() }
        awaitPageStatus(repository, taskA, 0, DownloadPageStatus.DONE)
        delay(150)
        // Single-active-task invariant: the queued task is untouched while the active one runs.
        assertEquals(DownloadTaskStatus.QUEUED, repository.getTask(taskB).successOrThrow()!!.status)
        assertEquals(listOf(gidA), pageSource.pageListRequests.map { it.gid })
        assertTrue(fetcher.requests.mapNotNull { it.urlGidAndIndex() }.none { it.first == gidB })

        val paused = engine.pause(taskA).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.PAUSED, paused.task.status)
        awaitTaskStatus(repository, taskB, DownloadTaskStatus.COMPLETED)
        assertEquals(DownloadTaskStatus.PAUSED, repository.getTask(taskA).successOrThrow()!!.status)
        assertEquals(listOf(gidA, gidB), pageSource.pageListRequests.map { it.gid })
        val afterPause = fetcher.requests.mapNotNull { it.urlGidAndIndex() }
        assertEquals(1, afterPause.count { it == gidA to 0 })
        assertEquals(1, afterPause.count { it == gidA to 1 })
        assertEquals(1, afterPause.count { it == gidB to 0 })

        engine.resume(taskA).successOrThrow().appliedOrThrow()
        awaitTaskStatus(repository, taskA, DownloadTaskStatus.COMPLETED)
        assertEquals(listOf(gidA, gidB), pageSource.pageListRequests.map { it.gid })
        val finalRequests = fetcher.requests.mapNotNull { it.urlGidAndIndex() }
        assertEquals(1, finalRequests.count { it == gidA to 0 })
        assertEquals(2, finalRequests.count { it == gidA to 1 })
        assertEquals(1, finalRequests.count { it == gidB to 0 })
        assertTrue(
            repository.getPages(taskA).successOrThrow().all { it.status == DownloadPageStatus.DONE },
        )
        assertTrue(
            repository.getPages(taskB).successOrThrow().all { it.status == DownloadPageStatus.DONE },
        )
    }

    @Test
    fun cancelActiveTaskAdvancesQueueToNextTaskAndCleansCanceledFiles() = runBlocking {
        val gidA = 3101L
        val gidB = 3102L
        val taskA = enqueueTask(repository, gid = gidA, pageCount = 2, title = "Cancel Active")
        val taskB = enqueueTask(repository, gid = gidB, pageCount = 1, title = "Next After Cancel")
        val aBlocked = CompletableDeferred<Unit>()
        val fetcher = TestPageFetcher { _, address ->
            val url = (address as? ReaderPageAddress.Remote)?.imageUrl.orEmpty()
            if (url.contains("/g/$gidA/1.jpg")) {
                aBlocked.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = galleryAwareSource(mapOf(gidA to 2, gidB to 1))
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 2),
        )

        engine.startQueue()
        withTimeout(5_000L) { aBlocked.await() }
        awaitPageStatus(repository, taskA, 0, DownloadPageStatus.DONE)
        val page0Path = repository.getPages(taskA).successOrThrow().first().filePath!!
        assertTrue(File(page0Path).isFile)

        val canceled = engine.cancel(taskA).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.CANCELED, canceled.task.status)
        assertFalse(File(page0Path).exists())

        awaitTaskStatus(repository, taskB, DownloadTaskStatus.COMPLETED)
        assertEquals(DownloadTaskStatus.CANCELED, repository.getTask(taskA).successOrThrow()!!.status)
        assertTrue(
            repository.getPages(taskA).successOrThrow().all { it.status == DownloadPageStatus.PENDING },
        )
        assertTrue(
            repository.getPages(taskB).successOrThrow().all { it.status == DownloadPageStatus.DONE },
        )
        assertEquals(listOf(gidA, gidB), pageSource.pageListRequests.map { it.gid })
        val requestsAfterCancel = fetcher.requests.size
        delay(150)
        assertEquals(requestsAfterCancel, fetcher.requests.size)
    }

    @Test
    fun cancelingOrDeletingQueuedTasksBehindActiveTaskSkipsThemWhenQueueAdvances() = runBlocking {
        val gidA = 3201L
        val gidB = 3202L
        val gidC = 3203L
        val gidD = 3204L
        val taskA = enqueueTask(repository, gid = gidA, pageCount = 2, title = "Active")
        val taskB = enqueueTask(repository, gid = gidB, pageCount = 1, title = "Will Cancel")
        val taskC = enqueueTask(repository, gid = gidC, pageCount = 1, title = "Will Delete")
        val taskD = enqueueTask(repository, gid = gidD, pageCount = 1, title = "Next")
        val aBlocked = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val fetcher = TestPageFetcher { _, address ->
            val url = (address as? ReaderPageAddress.Remote)?.imageUrl.orEmpty()
            if (url.contains("/g/$gidA/1.jpg")) {
                aBlocked.complete(Unit)
                gate.await()
            }
            AppResult.Success(TEST_JPEG)
        }
        val pageSource = galleryAwareSource(mapOf(gidA to 2, gidB to 1, gidC to 1, gidD to 1))
        val engine = newEngine(
            pageSource = pageSource,
            fetcher = fetcher,
            storage = testStorage(tempFolder.freshStorageRoot()),
            settings = testSettings(concurrentTasks = 2),
        )

        engine.startQueue()
        withTimeout(5_000L) { aBlocked.await() }
        awaitPageStatus(repository, taskA, 0, DownloadPageStatus.DONE)

        val canceled = engine.cancel(taskB).successOrThrow().appliedOrThrow()
        assertEquals(DownloadTaskStatus.CANCELED, canceled.task.status)
        val deleted = engine.delete(listOf(taskC)).successOrThrow()
        assertEquals(listOf(taskC), deleted.deletedTaskIds)
        assertEquals(listOf(gidA), pageSource.pageListRequests.map { it.gid })

        gate.complete(Unit)
        awaitTaskStatus(repository, taskA, DownloadTaskStatus.COMPLETED)
        awaitTaskStatus(repository, taskD, DownloadTaskStatus.COMPLETED)
        assertEquals(DownloadTaskStatus.CANCELED, repository.getTask(taskB).successOrThrow()!!.status)
        assertNull(repository.getTask(taskC).successOrThrow())
        assertEquals(listOf(gidA, gidD), pageSource.pageListRequests.map { it.gid })
        val requestedGids = fetcher.requests.mapNotNull { it.urlGidAndIndex()?.first }
        assertTrue(gidB !in requestedGids)
        assertTrue(gidC !in requestedGids)
        assertEquals(1, requestedGids.count { it == gidD })
    }
}
