package com.emaki.download

import android.app.Application
import androidx.room.Room
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.network.HttpClientFactory
import com.emaki.core.network.ImageHttpClient
import com.emaki.core.network.NetworkConfig
import com.emaki.core.network.RetryPolicy
import com.emaki.core.network.SiteProfile
import com.emaki.data.reader.PageBytesFetcherImpl
import com.emaki.data.repository.DownloadRepositoryImpl
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.SettingsRepository
import com.emaki.core.testing.FakeSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.CookieJar
import okhttp3.mockwebserver.MockWebServer
import org.junit.rules.TemporaryFolder
import java.io.File

internal const val TEST_NOW_MILLIS = 1_700_000_000_000L

internal val TEST_JPEG: ByteArray = byteArrayOf(
    0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46,
) + "emaki-page".toByteArray()

internal class FakeClock(var nowMillis: Long = TEST_NOW_MILLIS) : Clock {
    override fun nowEpochMillis(): Long = nowMillis
}

internal class FakeDownloadNetworkMonitor(initialOnline: Boolean = true) : DownloadNetworkMonitor {
    private val state = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = state
    var startCount: Int = 0
        private set
    var stopCount: Int = 0
        private set

    override fun start() {
        startCount += 1
    }

    override fun stop() {
        stopCount += 1
    }

    fun setOnline(online: Boolean) {
        state.value = online
    }
}

internal class TestPageSource(
    var pageCount: Int = 3,
    var imageUrlFor: (Int) -> String = { index -> "https://img.test/gallery/$index.jpg" },
    var referer: String = "https://e-hentai.org/g/1/tok/",
) : ReaderPageSource {
    val pageListRequests = mutableListOf<ReaderGalleryRef>()
    val resolveRequests = mutableListOf<Int>()
    var onPageList: (suspend (ReaderGalleryRef) -> AppResult<ReaderPageList>)? = null
    var onResolvePage: (suspend (ReaderGalleryRef, ReaderPage) -> AppResult<ReaderPageAddress>)? = null

    override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> {
        pageListRequests += gallery
        onPageList?.let { return it(gallery) }
        return AppResult.Success(
            ReaderPageList(
                gallery = gallery,
                pages = (0 until pageCount).map { index ->
                    ReaderPage(index = index, pageUrl = "${referer}page/$index")
                },
            ),
        )
    }

    override suspend fun resolvePage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<ReaderPageAddress> {
        resolveRequests += page.index
        onResolvePage?.let { return it(gallery, page) }
        return AppResult.Success(
            ReaderPageAddress.Remote(
                imageUrl = imageUrlFor(page.index),
                referer = referer,
                pageUrl = page.pageUrl,
            ),
        )
    }
}

internal class TestPageFetcher(
    var onFetch: suspend (Int?, ReaderPageAddress) -> AppResult<ByteArray> = { _, _ ->
        AppResult.Success(TEST_JPEG)
    },
) : PageBytesFetcher {
    val requests = mutableListOf<ReaderPageAddress>()

    override suspend fun fetch(address: ReaderPageAddress): AppResult<ByteArray> {
        requests += address
        return onFetch(pageIndex(address), address)
    }

    private fun pageIndex(address: ReaderPageAddress): Int? {
        val remote = address as? ReaderPageAddress.Remote ?: return null
        return Regex("""/(\d+)\.(jpg|jpeg|png|webp|gif)(\?|$)""")
            .find(remote.imageUrl)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
    }
}

internal fun pageIndexFromUrl(url: String): Int? =
    Regex("""/(\d+)\.(jpg|jpeg|png|webp|gif)(\?|$)""").find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()

internal fun testDatabase(app: Application): EmakiDatabase =
    Room.inMemoryDatabaseBuilder(app, EmakiDatabase::class.java)
        .allowMainThreadQueries()
        .build()

internal suspend fun seedDefaultLabel(db: EmakiDatabase) {
    db.downloadDao().insertLabel(
        DownloadLabelEntity(
            id = DownloadLabelEntity.DEFAULT_ID,
            name = DownloadLabelEntity.DEFAULT_NAME,
            isDefault = true,
            sortOrder = 0,
            createdAt = 0L,
        ),
    )
}

internal fun testRepository(
    db: EmakiDatabase,
    clock: FakeClock = FakeClock(),
    ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
): DownloadRepository = DownloadRepositoryImpl(
    downloadDao = db.downloadDao(),
    clock = clock,
    ioDispatcher = ioDispatcher,
)

internal fun testSettings(concurrentTasks: Int = 3): SettingsRepository =
    FakeSettingsRepository(
        AppSettings(download = DownloadSettings(concurrentTasks = concurrentTasks)),
    )

internal fun testStorage(
    root: File,
    ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
): DownloadPageStorage = LocalDownloadPageStorage(root, ioDispatcher)

internal fun testEngine(
    repository: DownloadRepository,
    pageSource: ReaderPageSource,
    fetcher: PageBytesFetcher,
    storage: DownloadPageStorage,
    settings: SettingsRepository = testSettings(),
    networkMonitor: DownloadNetworkMonitor = FakeDownloadNetworkMonitor(),
    delays: MutableList<Long> = mutableListOf(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
): DownloadEngine = DownloadEngine(
    repository = repository,
    pageSource = pageSource,
    bytesFetcher = fetcher,
    pageStorage = storage,
    settingsRepository = settings,
    networkMonitor = networkMonitor,
    delayMillis = { delays += it },
    scope = scope,
)

internal fun httpImageFetcher(clock: Clock = FakeClock()): PageBytesFetcher {
    val factory = HttpClientFactory(
        config = NetworkConfig(retry = RetryPolicy(maxAttempts = 1)),
        clock = clock,
        delayBeforeRetry = { },
        cookieJar = CookieJar.NO_COOKIES,
    )
    val imageClient = ImageHttpClient(
        httpClient = factory.createImageClient(),
        policy = factory.createSiteNetworkPolicy(SiteProfile.EHENTAI),
    )
    return PageBytesFetcherImpl(imageClient)
}

internal suspend fun enqueueTask(
    repository: DownloadRepository,
    gid: Long = 1001L,
    pageCount: Int = 3,
    title: String = "Test Gallery",
): Long = (repository.enqueue(
    DownloadRequest(
        gid = gid,
        token = "tok-$gid",
        title = title,
        pageCount = pageCount,
    ),
) as AppResult.Success).value.taskId

internal suspend fun awaitUntil(
    timeoutMillis: Long = 8_000L,
    description: String = "condition",
    condition: suspend () -> Boolean,
) {
    val deadline = System.nanoTime() + timeoutMillis * 1_000_000L
    while (System.nanoTime() < deadline) {
        if (condition()) return
        delay(10)
    }
    error("Timed out waiting for $description")
}

internal suspend fun awaitTaskStatus(
    repository: DownloadRepository,
    taskId: Long,
    status: DownloadTaskStatus,
    timeoutMillis: Long = 8_000L,
) {
    awaitUntil(timeoutMillis, "task $taskId -> $status") {
        ((repository.getTask(taskId) as? AppResult.Success)?.value)?.status == status
    }
}

internal suspend fun awaitPageStatus(
    repository: DownloadRepository,
    taskId: Long,
    pageIndex: Int,
    status: DownloadPageStatus,
    timeoutMillis: Long = 8_000L,
) {
    awaitUntil(timeoutMillis, "page $taskId/$pageIndex -> $status") {
        val pages = (repository.getPages(taskId) as? AppResult.Success)?.value.orEmpty()
        pages.firstOrNull { it.pageIndex == pageIndex }?.status == status
    }
}

internal fun TemporaryFolder.freshStorageRoot(): File = newFolder("downloads")

internal fun <T> AppResult<T>.successOrThrow(): T = when (this) {
    is AppResult.Success -> value
    is AppResult.Failure -> throw AssertionError("Expected success but got $error")
}

internal fun DownloadTaskUpdate.appliedOrThrow(): DownloadTaskUpdate.Applied =
    this as? DownloadTaskUpdate.Applied ?: throw AssertionError("Expected applied update but got $this")

internal fun DownloadPageUpdate.appliedOrThrow(): DownloadPageUpdate.Applied =
    this as? DownloadPageUpdate.Applied ?: throw AssertionError("Expected applied update but got $this")

internal fun DownloadAddressIndex(address: ReaderPageAddress): Int? =
    (address as? ReaderPageAddress.Remote)?.let { pageIndexFromUrl(it.imageUrl) }
