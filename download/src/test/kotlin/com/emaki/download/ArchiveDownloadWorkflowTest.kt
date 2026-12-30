package com.emaki.download

import android.app.Application
import androidx.room.Room
import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.network.HttpClientFactory
import com.emaki.core.network.NetworkConfig
import com.emaki.core.network.RetryPolicy
import com.emaki.core.testing.FakeDownloadArchiveImporter
import com.emaki.data.reader.OfflineFirstReaderPageSource
import com.emaki.data.remote.ArchiveRemoteClientImpl
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.repository.DownloadRepositoryImpl
import com.emaki.domain.download.ArchiveDownloadRequest
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.download.ArchiveRemoteClient
import com.emaki.domain.download.ArchiveRequestOutcome
import com.emaki.domain.download.DiskSpaceProbe
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadImportRequest
import com.emaki.domain.download.DownloadImportedPage
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.gallery.ArchiveOptionKind
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPageAddress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@Suppress("DEPRECATION")
class ArchiveDownloadWorkflowTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var repository: DownloadRepositoryImpl
    private lateinit var rootDir: File
    private lateinit var importer: ArchiveDownloadImporter
    private val clock = FakeClock()
    private val scopes = mutableListOf<CoroutineScope>()
    private val notifierUpdates = mutableListOf<List<ArchiveDownloadTask>>()
    private var availableBytes = Long.MAX_VALUE
    private val spaceProbe = DiskSpaceProbe { availableBytes }
    private val notifier = object : ArchiveDownloadNotifier {
        override fun update(tasks: List<ArchiveDownloadTask>) {
            synchronized(notifierUpdates) { notifierUpdates += tasks }
        }
    }

    @Before
    fun setUp() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        db = testDatabase(app)
        seedDefaultLabel(db)
        repository = DownloadRepositoryImpl(db.downloadDao(), clock)
        rootDir = File(tempFolder.root, "downloads").apply { mkdirs() }
        importer = ArchiveDownloadImporter(repository, rootDir)
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        db.close()
    }

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }

    private fun workflow(
        remote: ArchiveRemoteClient = FakeArchiveRemoteClient(),
        importer: DownloadArchiveImporter = this.importer,
        maxPollAttempts: Int = 3,
        delayMillis: suspend (Long) -> Unit = { },
    ): ArchiveDownloadWorkflow = ArchiveDownloadWorkflow(
        repository = repository,
        importer = importer,
        remoteClient = remote,
        diskSpaceProbe = spaceProbe,
        rootDir = rootDir,
        clock = clock,
        delayMillis = delayMillis,
        pollIntervalMillis = 5L,
        maxPollAttempts = maxPollAttempts,
        scope = newScope(),
        notifier = notifier,
    )

    private fun request(
        gid: Long = 4373431L,
        token: String = "4b7c0cab85",
        title: String = "[Group] Archive Test",
        optionKey: String = "org",
        optionLabel: String = "Download Original Archive",
        kind: ArchiveOptionKind = ArchiveOptionKind.DIRECT,
        labelId: Long = DownloadLabelEntity.DEFAULT_ID,
    ) = ArchiveDownloadRequest(
        gid = gid,
        token = token,
        title = title,
        optionKey = optionKey,
        optionLabel = optionLabel,
        optionKind = kind,
        optionSize = "145.5 MiB",
        optionCost = "Free!",
        labelId = labelId,
        labelName = "默认",
    )

    private suspend fun awaitArchiveStatus(
        workflow: ArchiveDownloadWorkflow,
        taskId: String,
        status: ArchiveDownloadStatus,
        timeoutMillis: Long = 8_000L,
    ): ArchiveDownloadTask {
        awaitUntil(timeoutMillis, "archive $taskId -> $status") {
            workflow.tasks.value.firstOrNull { it.id == taskId }?.status == status
        }
        return workflow.tasks.value.first { it.id == taskId }
    }

    @Test
    fun mockServerArchiveDownloadExtractsImportsAndIsOfflineReadable() = runBlocking {
        val zip = testZipBytes()
        val base = server.url("/").toString()
        val readyHtml = "<div id=\"db\"><p>Your archive is ready.</p>" +
            "<p><a href=\"${base}download/archive.zip\">Click Here To Start Downloading</a></p></div>"
        val queuedHtml = "<div id=\"db\"><p>This gallery is currently being archived. Please check back later.</p></div>"
        server.enqueue(MockResponse().setHeader("Content-Type", "text/html").setBody(queuedHtml))
        server.enqueue(MockResponse().setHeader("Content-Type", "text/html").setBody(readyHtml))
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/zip")
                .setBody(Buffer().write(zip)),
        )
        db.downloadDao().insertLabel(
            DownloadLabelEntity(id = 2L, name = "归档", isDefault = false, sortOrder = 1, createdAt = 0L),
        )
        val httpClient = HttpClientFactory(
            config = NetworkConfig(retry = RetryPolicy(maxAttempts = 1)),
            delayBeforeRetry = { },
        ).createSiteClient()
        val source = SiteContentSource(
            httpClient = httpClient,
            baseUrlProvider = { base },
            connectivity = ConnectivityChecker { true },
        )
        val remote = ArchiveRemoteClientImpl(source)

        val wf = workflow(remote = remote)
        val started = (wf.start(request(labelId = 2L)) as AppResult.Success).value
        assertFalse(started.alreadyActive)
        val completed = awaitArchiveStatus(wf, started.task.id, ArchiveDownloadStatus.COMPLETED)
        assertNotNull(completed.importedTaskId)
        val importedId = completed.importedTaskId!!
        val task = (repository.getTask(importedId) as AppResult.Success).value!!
        assertEquals(DownloadTaskStatus.COMPLETED, task.status)
        assertEquals(4373431L, task.sourceGid)
        assertEquals(2L, task.labelId)
        assertEquals("[Group] Archive Test", task.title)
        assertEquals(2, task.pageCount)

        val pages = (repository.getPages(importedId) as AppResult.Success).value
        assertEquals(listOf(0, 1), pages.map { it.pageIndex })
        pages.forEach { assertTrue(File(it.filePath!!).isFile) }
        assertArrayEquals(TEST_JPEG_PAGE_1, File(pages[0].filePath!!).readBytes())
        assertArrayEquals(TEST_JPEG_PAGE_2, File(pages[1].filePath!!).readBytes())

        val remoteSource = TestPageSource()
        val offline = OfflineFirstReaderPageSource(remoteSource, repository)
        val gallery = ReaderGalleryRef(gid = task.gid, token = task.token, title = task.title)
        val listing = (offline.getPageList(gallery) as AppResult.Success).value
        assertEquals(2, listing.pages.size)
        assertEquals(2, listing.offline?.availablePages)
        assertTrue(remoteSource.pageListRequests.isEmpty())
        listing.pages.forEach { page ->
            val address = (offline.resolvePage(gallery, page) as AppResult.Success).value
            assertTrue(address is ReaderPageAddress.LocalFile)
            assertArrayEquals(
                if (page.index == 0) TEST_JPEG_PAGE_1 else TEST_JPEG_PAGE_2,
                File((address as ReaderPageAddress.LocalFile).path).readBytes(),
            )
        }

        assertTrue(rootDir.listFiles().orEmpty().none { it.name.startsWith(".archive_") })
        val firstPost = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("POST", firstPost.method)
        assertEquals("/archiver.php?gid=4373431&token=4b7c0cab85", firstPost.path)
        assertEquals("dltype=org&dlcheck=Download+Original+Archive", firstPost.body.readUtf8())
    }

    @Test
    fun queuedArchivePollsUntilReadyThenDownloads() = runBlocking {
        val polls = mutableListOf<Long>()
        val remote = FakeArchiveRemoteClient().apply {
            onRequest = { _, _, _, _, _ -> AppResult.Success(ArchiveRequestOutcome.Queued) }
            onCheck = { gid, _, _ ->
                polls += gid
                if (polls.size < 2) {
                    AppResult.Success(ArchiveRequestOutcome.Queued)
                } else {
                    AppResult.Success(ArchiveRequestOutcome.Ready("https://example.test/archive.zip"))
                }
            }
        }
        val wf = workflow(remote = remote)
        val started = (wf.start(request()) as AppResult.Success).value
        val done = awaitArchiveStatus(wf, started.task.id, ArchiveDownloadStatus.COMPLETED)

        assertEquals(2, polls.size)
        assertEquals(listOf("https://example.test/archive.zip"), remote.downloadCalls)
        assertNotNull(done.importedTaskId)
        assertEquals(1, notifierUpdates.last().count { it.status == ArchiveDownloadStatus.COMPLETED })
    }

    @Test
    fun pollTimeoutAndServerErrorsFailWithReadableCodesAndNoTempFiles() = runBlocking {
        val timeoutRemote = FakeArchiveRemoteClient().apply {
            onRequest = { _, _, _, _, _ -> AppResult.Success(ArchiveRequestOutcome.Queued) }
            onCheck = { _, _, _ -> AppResult.Success(ArchiveRequestOutcome.Queued) }
        }
        val timeoutWorkflow = workflow(remote = timeoutRemote, maxPollAttempts = 2)
        val starting = (timeoutWorkflow.start(request()) as AppResult.Success).value
        val timedOut = awaitArchiveStatus(timeoutWorkflow, starting.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(DownloadErrors.ARCHIVE_NOT_READY, timedOut.errorCode)
        assertEquals(2, timeoutRemote.checkCalls.size)
        assertNoTempFiles()
        assertEquals(0, repository.observeTasks().first().size)

        val fundsRemote = FakeArchiveRemoteClient().apply {
            onRequest = { _, _, _, _, _ -> AppResult.Success(ArchiveRequestOutcome.InsufficientFunds) }
        }
        val fundsWorkflow = workflow(remote = fundsRemote)
        val fundsTask = (fundsWorkflow.start(request()) as AppResult.Success).value
        val funds = awaitArchiveStatus(fundsWorkflow, fundsTask.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(DownloadErrors.ARCHIVE_INSUFFICIENT_FUNDS, funds.errorCode)
        assertTrue(fundsRemote.downloadCalls.isEmpty())

        val expiredRemote = FakeArchiveRemoteClient().apply {
            onDownload = { _, target, _ ->
                target.writeText("expired")
                AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_LINK_EXPIRED))
            }
        }
        val expiredWorkflow = workflow(remote = expiredRemote)
        val expiredTask = (expiredWorkflow.start(request()) as AppResult.Success).value
        val expired = awaitArchiveStatus(expiredWorkflow, expiredTask.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(DownloadErrors.ARCHIVE_LINK_EXPIRED, expired.errorCode)
        assertNoTempFiles()

        val networkRemote = FakeArchiveRemoteClient().apply {
            onRequest = { _, _, _, _, _ -> AppResult.Failure(AppError.Timeout) }
        }
        val networkWorkflow = workflow(remote = networkRemote)
        val networkTask = (networkWorkflow.start(request()) as AppResult.Success).value
        val network = awaitArchiveStatus(networkWorkflow, networkTask.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(AppError.Timeout.messageKey, network.errorCode)
    }

    @Test
    fun preparingArchivePollsLocatorUrlUntilReadyAndHathUnavailableFailsWithCode() = runBlocking {
        val pollUrl = "https://archive.example.test/archive/4373431/0123456789abcdef/abc123/1"
        val pollUrls = mutableListOf<String?>()
        var checks = 0
        val preparingRemote = FakeArchiveRemoteClient().apply {
            onRequest = { _, _, _, _, _ -> AppResult.Success(ArchiveRequestOutcome.Preparing(pollUrl)) }
            onCheck = { _, _, requestedPollUrl ->
                pollUrls += requestedPollUrl
                checks += 1
                if (checks < 2) {
                    AppResult.Success(ArchiveRequestOutcome.Preparing(pollUrl))
                } else {
                    AppResult.Success(ArchiveRequestOutcome.Ready("$pollUrl?start=1"))
                }
            }
        }
        val preparingWorkflow = workflow(remote = preparingRemote)
        val preparingTask = (preparingWorkflow.start(request()) as AppResult.Success).value
        val done = awaitArchiveStatus(preparingWorkflow, preparingTask.task.id, ArchiveDownloadStatus.COMPLETED)
        assertEquals(listOf<String?>(pollUrl, pollUrl), pollUrls)
        assertEquals(listOf("$pollUrl?start=1"), preparingRemote.downloadCalls)
        assertNotNull(done.importedTaskId)
        assertEquals(1, repository.observeTasks().first().size)

        val hathRemote = FakeArchiveRemoteClient().apply {
            onRequest = { _, _, _, _, _ -> AppResult.Success(ArchiveRequestOutcome.HathUnavailable) }
        }
        val hathWorkflow = workflow(remote = hathRemote)
        val hathTask = (hathWorkflow.start(request(gid = 4373432L)) as AppResult.Success).value
        val failed = awaitArchiveStatus(hathWorkflow, hathTask.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(DownloadErrors.ARCHIVE_HATH_UNAVAILABLE, failed.errorCode)
        assertTrue(hathRemote.downloadCalls.isEmpty())
        assertTrue(hathRemote.checkCalls.isEmpty())
        assertNoTempFiles()
    }

    @Test
    fun insufficientSpaceIsReportedBeforeRequestAndBeforeExtraction() = runBlocking {
        availableBytes = 1024L
        val remote = FakeArchiveRemoteClient()
        val wf = workflow(remote = remote)
        val started = (wf.start(request()) as AppResult.Success).value
        val failed = awaitArchiveStatus(wf, started.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE, failed.errorCode)
        assertTrue(remote.requestCalls.isEmpty())
        assertNoTempFiles()

        availableBytes = Long.MAX_VALUE
        val fakeImporter = FakeDownloadArchiveImporter()
        val fillDiskRemote = FakeArchiveRemoteClient().apply {
            onDownload = { _, target, onProgress ->
                val bytes = testZipBytes()
                target.writeBytes(bytes)
                onProgress(bytes.size.toLong(), bytes.size.toLong())
                availableBytes = 1024L
                AppResult.Success(bytes.size.toLong())
            }
        }
        val fillWorkflow = workflow(remote = fillDiskRemote, importer = fakeImporter)
        val fillTask = (fillWorkflow.start(request()) as AppResult.Success).value
        val filled = awaitArchiveStatus(fillWorkflow, fillTask.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE, filled.errorCode)
        assertTrue(fakeImporter.requests.isEmpty())
        assertNoTempFiles()
        assertEquals(0, repository.observeTasks().first().size)
    }

    @Test
    fun cancelDuringDownloadAndExtractionCleansTemporaryFiles() = runBlocking {
        val downloadStarted = CompletableDeferred<Unit>()
        val blockingRemote = FakeArchiveRemoteClient().apply {
            onDownload = { _, target, onProgress ->
                target.writeBytes(testZipBytes())
                onProgress(10L, 100L)
                downloadStarted.complete(Unit)
                awaitCancellation()
            }
        }
        val wf = workflow(remote = blockingRemote)
        val started = (wf.start(request()) as AppResult.Success).value
        downloadStarted.await()
        awaitUntil(8_000L, "archive downloading") {
            wf.tasks.value.firstOrNull { it.id == started.task.id }?.status == ArchiveDownloadStatus.DOWNLOADING
        }
        val temp = File(rootDir, ".archive_${started.task.id}.zip")
        assertTrue(temp.exists())
        val canceled = (wf.cancel(started.task.id) as AppResult.Success).value
        assertEquals(ArchiveDownloadStatus.CANCELED, canceled.status)
        assertFalse(temp.exists())
        assertNoTempFiles()
        assertEquals(0, repository.observeTasks().first().size)
        assertEquals(10L, wf.tasks.value.single().downloadedBytes)

        val importStarted = CompletableDeferred<Unit>()
        val blockingImporter = FakeDownloadArchiveImporter().apply {
            onImport = { _, _ ->
                importStarted.complete(Unit)
                awaitCancellation()
            }
        }
        val extractWorkflow = workflow(remote = FakeArchiveRemoteClient(), importer = blockingImporter)
        val extracting = (extractWorkflow.start(request()) as AppResult.Success).value
        importStarted.await()
        awaitUntil(8_000L, "archive extracting") {
            extractWorkflow.tasks.value.firstOrNull { it.id == extracting.task.id }?.status ==
                ArchiveDownloadStatus.EXTRACTING
        }
        assertTrue(File(rootDir, ".archive_${extracting.task.id}.zip").exists())
        val canceledExtract = (extractWorkflow.cancel(extracting.task.id) as AppResult.Success).value
        assertEquals(ArchiveDownloadStatus.CANCELED, canceledExtract.status)
        assertNoTempFiles()
        assertEquals(0, repository.observeTasks().first().size)
    }

    @Test
    fun duplicateImportsAndActiveRequestsAreRejected() = runBlocking {
        repository.importCompletedTask(
            DownloadImportRequest(
                title = "已有导入",
                pageCount = 1,
                totalBytes = 10L,
                pages = listOf(DownloadImportedPage(0, "/tmp/p.jpg", 10L)),
                sourceGid = 4373431L,
            ),
        )
        val remote = FakeArchiveRemoteClient()
        val wf = workflow(remote = remote)
        val duplicate = wf.start(request())
        assertTrue(duplicate is AppResult.Failure)
        assertEquals(
            AppError.Storage(detail = DownloadErrors.ARCHIVE_ALREADY_IMPORTED),
            (duplicate as AppResult.Failure).error,
        )
        assertTrue(remote.requestCalls.isEmpty())

        val downloadStarted = CompletableDeferred<Unit>()
        val secondRemote = FakeArchiveRemoteClient().apply {
            onDownload = { _, target, _ ->
                target.writeBytes(testZipBytes())
                downloadStarted.complete(Unit)
                awaitCancellation()
            }
        }
        val secondWorkflow = workflow(remote = secondRemote)
        val first = (secondWorkflow.start(request(gid = 9001L)) as AppResult.Success).value
        downloadStarted.await()
        val again = (secondWorkflow.start(request(gid = 9001L)) as AppResult.Success).value
        assertTrue(again.alreadyActive)
        assertEquals(first.task.id, again.task.id)
        assertEquals(1, secondRemote.requestCalls.size)
        secondWorkflow.cancel(first.task.id)

        availableBytes = Long.MAX_VALUE
        val duplicateImporter = FakeDownloadArchiveImporter().apply {
            onImport = { _, _ ->
                AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_ALREADY_IMPORTED))
            }
        }
        val importerWorkflow = workflow(remote = FakeArchiveRemoteClient(), importer = duplicateImporter)
        val importTask = (importerWorkflow.start(request(gid = 9002L)) as AppResult.Success).value
        val failed = awaitArchiveStatus(importerWorkflow, importTask.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals(DownloadErrors.ARCHIVE_ALREADY_IMPORTED, failed.errorCode)
        assertNoTempFiles()
        assertEquals(1, duplicateImporter.requests.size)
    }

    @Test
    fun retryAfterFailureRunsAgainAndStaleTempFilesAreCleanedOnStartup() = runBlocking {
        val stale = File(rootDir, ".archive_stale.zip").apply { writeText("stale") }
        val keep = File(rootDir, "keep.txt").apply { writeText("keep") }
        var attempts = 0
        val remote = FakeArchiveRemoteClient().apply {
            onRequest = { _, _, _, _, _ ->
                attempts += 1
                if (attempts == 1) {
                    AppResult.Failure(AppError.Network())
                } else {
                    AppResult.Success(ArchiveRequestOutcome.Ready("https://example.test/archive.zip"))
                }
            }
        }
        val wf = workflow(remote = remote)
        assertFalse(stale.exists())
        assertTrue(keep.exists())

        val started = (wf.start(request()) as AppResult.Success).value
        val failed = awaitArchiveStatus(wf, started.task.id, ArchiveDownloadStatus.FAILED)
        assertEquals("error_network", failed.errorCode)
        val retried = (wf.retry(started.task.id) as AppResult.Success).value
        assertEquals(ArchiveDownloadStatus.QUEUED, retried.status)
        assertEquals(null, retried.errorCode)

        val done = awaitArchiveStatus(wf, started.task.id, ArchiveDownloadStatus.COMPLETED)
        assertNotNull(done.importedTaskId)
        assertEquals(2, attempts)
        assertEquals(2, remote.requestCalls.size)

        wf.dismiss(started.task.id)
        assertTrue(wf.tasks.value.isEmpty())
        val wrongStatus = workflow().retry("missing")
        assertTrue(wrongStatus is AppResult.Failure)
    }

    @Test
    fun notifierReceivesProgressAndTerminalStates() = runBlocking {
        val progressRemote = FakeArchiveRemoteClient().apply {
            onDownload = { _, target, onProgress ->
                val bytes = testZipBytes()
                target.writeBytes(bytes)
                onProgress(bytes.size.toLong() / 2, bytes.size.toLong())
                onProgress(bytes.size.toLong(), bytes.size.toLong())
                AppResult.Success(bytes.size.toLong())
            }
        }
        val wf = workflow(remote = progressRemote)
        val started = (wf.start(request()) as AppResult.Success).value
        awaitArchiveStatus(wf, started.task.id, ArchiveDownloadStatus.COMPLETED)

        synchronized(notifierUpdates) {
            assertTrue(
                notifierUpdates.any { tasks ->
                    tasks.any {
                        it.status == ArchiveDownloadStatus.DOWNLOADING &&
                            it.downloadedBytes == testZipBytes().size.toLong()
                    }
                },
            )
            assertTrue(
                notifierUpdates.any { tasks ->
                    tasks.any { it.status == ArchiveDownloadStatus.WAITING || it.status == ArchiveDownloadStatus.REQUESTING }
                },
            )
            assertEquals(
                ArchiveDownloadStatus.COMPLETED,
                notifierUpdates.last().single().status,
            )
        }
    }

    private fun assertNoTempFiles() {
        assertTrue(
            "Unexpected temp files: ${rootDir.listFiles().orEmpty().map { it.name }}",
            rootDir.listFiles().orEmpty().none { it.name.startsWith(".archive_") },
        )
    }

    private class FakeArchiveRemoteClient : ArchiveRemoteClient {
        var onRequest: suspend (
            Long,
            String,
            ArchiveOptionKind,
            String,
            String,
        ) -> AppResult<ArchiveRequestOutcome> = { _, _, _, _, _ ->
            AppResult.Success(ArchiveRequestOutcome.Ready("https://example.test/archive.zip"))
        }
        var onCheck: suspend (Long, String, String?) -> AppResult<ArchiveRequestOutcome> = { _, _, _ ->
            AppResult.Success(ArchiveRequestOutcome.Queued)
        }
        var onDownload: suspend (String, File, (Long, Long?) -> Unit) -> AppResult<Long> = { _, target, onProgress ->
            val bytes = testZipBytes()
            target.writeBytes(bytes)
            onProgress(bytes.size.toLong(), bytes.size.toLong())
            AppResult.Success(bytes.size.toLong())
        }
        val requestCalls = mutableListOf<Long>()
        val checkCalls = mutableListOf<Long>()
        val downloadCalls = mutableListOf<String>()

        override suspend fun requestArchive(
            gid: Long,
            token: String,
            kind: ArchiveOptionKind,
            optionKey: String,
            optionLabel: String,
        ): AppResult<ArchiveRequestOutcome> {
            requestCalls += gid
            return onRequest(gid, token, kind, optionKey, optionLabel)
        }

        override suspend fun checkArchive(
            gid: Long,
            token: String,
            pollUrl: String?,
        ): AppResult<ArchiveRequestOutcome> {
            checkCalls += gid
            return onCheck(gid, token, pollUrl)
        }

        override suspend fun downloadArchive(
            downloadUrl: String,
            target: File,
            onProgress: (Long, Long?) -> Unit,
        ): AppResult<Long> {
            downloadCalls += downloadUrl
            return onDownload(downloadUrl, target, onProgress)
        }
    }

    private companion object {
        val TEST_JPEG_PAGE_1 = TEST_JPEG + "page-one".toByteArray()
        val TEST_JPEG_PAGE_2 = TEST_JPEG + "page-two".toByteArray()

        fun testZipBytes(): ByteArray {
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                listOf("page_2.jpg" to TEST_JPEG_PAGE_2, "page_1.jpg" to TEST_JPEG_PAGE_1).forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
            return output.toByteArray()
        }
    }
}
