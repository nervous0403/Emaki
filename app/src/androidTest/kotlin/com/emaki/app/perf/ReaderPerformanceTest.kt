package com.emaki.app.perf

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeHistoryRepository
import com.emaki.core.testing.FakeReaderOriginalImageLoader
import com.emaki.core.testing.FakeReadingProgressRecorder
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.data.reader.AndroidAnimatedPageDecoder
import com.emaki.data.reader.AndroidPageDecoder
import com.emaki.data.reader.DiskPageCacheImpl
import com.emaki.data.reader.MemoryPageCache
import com.emaki.data.reader.ReaderPageContentDecoder
import com.emaki.data.reader.ReaderPageLoaderImpl
import com.emaki.data.reader.ReaderThumbnailLoaderImpl
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageContent
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.reader.ReaderPageLoader
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.ReadingSettings
import com.emaki.feature.reader.ReaderPageUiState
import com.emaki.feature.reader.ReaderPagesState
import com.emaki.feature.reader.ReaderRoute
import com.emaki.feature.reader.ReaderViewModel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

/**
 * On-device reader performance harness (E5-04): 120 synthetic pages through the real page
 * pipeline (Remote source + ImageDecoder + memory/disk LRU + prefetch) driven by the real reader
 * UI, measuring first-screen time, 30 consecutive page turns, frame metrics (jank, p95/max),
 * process PSS peak and cache hit origins. Reports are written as JSON under the app's external
 * files directory and mirrored to logcat (`EmakiPerf`).
 */
@RunWith(AndroidJUnit4::class)
class ReaderPerformanceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun readerSinglePage120PagesTurns30Times() {
        setOrientation(portrait = true)
        runScenario(spread = false)
    }

    @Test
    fun readerExpandedSpread120PagesTurns30Times() {
        setOrientation(portrait = false)
        runScenario(spread = true)
    }

    private fun setOrientation(portrait: Boolean) {
        composeRule.runOnUiThread {
            composeRule.activity.requestedOrientation = if (portrait) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
        }
        val expected = if (portrait) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.activity.resources.configuration.orientation == expected
        }
        composeRule.waitForIdle()
    }

    private fun runScenario(spread: Boolean) {
        val pageCount = PAGE_COUNT
        val turns = TURN_COUNT
        val jpegs = List(3) { index -> createSyntheticJpeg(index + 1) }
        val source = SyntheticPageSource(pageCount)
        val fetcher = SyntheticPageFetcher(jpegs, FETCH_DELAY_MILLIS)
        val runCacheDir = File(context.cacheDir, "reader_perf_${System.currentTimeMillis()}")
        val diskCache = DiskPageCacheImpl(
            directory = runCacheDir,
            maxBytes = 256L * 1024 * 1024,
            ioDispatcher = kotlinx.coroutines.Dispatchers.IO,
        )
        val memoryCache = MemoryPageCache<ReaderPageContent<Bitmap, Drawable>>(64L * 1024 * 1024)
        val decoder = ReaderPageContentDecoder(
            staticDecoder = AndroidPageDecoder(),
            animatedDecoder = AndroidAnimatedPageDecoder(),
        )
        val loader = RecordingPageLoader(
            ReaderPageLoaderImpl(
                source = source,
                bytesFetcher = fetcher,
                decoder = decoder,
                memoryCache = memoryCache,
                diskCache = diskCache,
                logSink = { Log.d(TAG, it) },
            ),
        )
        val settings = FakeSettingsRepository(
            AppSettings(
                reading = ReadingSettings(),
                onboarding = OnboardingSettings(readerGuideSeen = true),
            ),
        )
        val viewModel = ReaderViewModel(
            pageSource = source,
            pageLoader = loader,
            thumbnailLoader = ReaderThumbnailLoaderImpl(
                source = source,
                bytesFetcher = fetcher,
                decoder = AndroidPageDecoder(),
                diskCache = diskCache,
            ),
            originalImageLoader = FakeReaderOriginalImageLoader(),
            pageDiskCache = diskCache,
            galleryRepository = FakeGalleryRepository(),
            downloadRepository = com.emaki.core.testing.FakeDownloadRepository(),
            historyRepository = FakeHistoryRepository(),
            progressRecorder = FakeReadingProgressRecorder(),
            bookmarksRepository = FakeBookmarksRepository(),
            settingsRepository = settings,
            clock = object : Clock {
                override fun nowEpochMillis(): Long = System.currentTimeMillis()
            },
            savedStateHandle = SavedStateHandle(),
        )

        val activity = composeRule.activity
        val window = activity.window
        val frameHandler = Handler(Looper.getMainLooper())
        val frameLock = Any()
        val frameDurations = ArrayList<Long>(2048)
        val frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (total > 0) synchronized(frameLock) { frameDurations += total }
        }
        window.addOnFrameMetricsAvailableListener(frameListener, frameHandler)

        val baselinePssKb = samplePssKb()
        var peakPssKb = baselinePssKb
        val startMillis = SystemClock.elapsedRealtime()

        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                ReaderRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "perf",
                    title = "性能校验画廊",
                    onBack = {},
                    hudAutoHideMillis = Long.MAX_VALUE,
                    noticeAutoDismissMillis = Long.MAX_VALUE,
                )
            }
        }

        composeRule.waitUntil(TIMEOUT_MILLIS) {
            val state = viewModel.uiState.value
            state.pagesState is ReaderPagesState.Ready &&
                state.pageState is ReaderPageUiState.Ready &&
                (!spread || (
                    state.spreadEnabled &&
                        (state.secondaryPageIndex == null || state.secondaryPageState is ReaderPageUiState.Ready)
                    ))
        }
        composeRule.waitForIdle()
        val firstScreenMs = SystemClock.elapsedRealtime() - startMillis
        peakPssKb = maxOf(peakPssKb, samplePssKb())
        val firstScreenFrames = synchronized(frameLock) { frameDurations.toList() }
        synchronized(frameLock) { frameDurations.clear() }

        val turnLatencies = ArrayList<Long>(turns)
        var advancedTurns = 0
        val startIndex = viewModel.uiState.value.currentIndex
        var lastIndex = startIndex
        for (turn in 0 until turns) {
            val before = SystemClock.elapsedRealtime()
            composeRule.runOnUiThread { viewModel.nextPage() }
            val expected = viewModel.uiState.value.currentIndex
            composeRule.waitUntil(TIMEOUT_MILLIS) {
                val state = viewModel.uiState.value
                state.currentIndex == expected &&
                    state.pageState is ReaderPageUiState.Ready &&
                    (!state.spreadEnabled ||
                        state.secondaryPageIndex == null ||
                        state.secondaryPageState is ReaderPageUiState.Ready)
            }
            composeRule.waitForIdle()
            turnLatencies += SystemClock.elapsedRealtime() - before
            lastIndex = viewModel.uiState.value.currentIndex
            if (lastIndex > startIndex) advancedTurns += 1
            peakPssKb = maxOf(peakPssKb, samplePssKb())
        }
        val turnFrames = synchronized(frameLock) { frameDurations.toList() }

        window.removeOnFrameMetricsAvailableListener(frameListener)
        val refreshRateHz = refreshRateHz(activity)
        val intervalMs = 1000.0 / refreshRateHz
        val state = viewModel.uiState.value
        val origins = loader.origins.toList()
        val memoryHits = origins.count { it == PageLoadOrigin.MEMORY }
        val diskHits = origins.count { it == PageLoadOrigin.DISK }
        val networkLoads = origins.count { it == PageLoadOrigin.NETWORK }
        val sourceFetches = fetcher.fetchCount.get()

        val report = JSONObject().apply {
            put("scenario", if (spread) "spread" else "single")
            put("deviceModel", Build.MODEL)
            put("sdk", Build.VERSION.SDK_INT)
            put("refreshRateHz", refreshRateHz)
            put("pageCount", pageCount)
            put("turns", turns)
            put("spreadEnabled", state.spreadEnabled)
            put("firstScreenMs", firstScreenMs)
            put("firstScreenFrames", frameStats(firstScreenFrames, intervalMs))
            put("turnFrames", frameStats(turnFrames, intervalMs))
            put("turnLatencyMs", latencyStats(turnLatencies))
            put("pagesAdvanced", lastIndex - startIndex)
            put("advancedTurns", advancedTurns)
            put("pssKb", JSONObject().apply {
                put("baseline", baselinePssKb)
                put("peak", peakPssKb)
                put("delta", peakPssKb - baselinePssKb)
            })
            put("cache", JSONObject().apply {
                put("loads", origins.size)
                put("memoryHits", memoryHits)
                put("diskHits", diskHits)
                put("networkLoads", networkLoads)
                put("sourceFetches", sourceFetches)
                put("memoryHitRate", if (origins.isEmpty()) 0.0 else memoryHits.toDouble() / origins.size)
            })
        }
        val reportFile = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "reader_perf_${if (spread) "spread" else "single"}.json",
        )
        reportFile.parentFile?.mkdirs()
        reportFile.writeText(report.toString(2))
        Log.i(TAG, "PERF " + report.toString())

        assertTrue("pages list should be ready", state.pagesState is ReaderPagesState.Ready)
        assertTrue("current page should be rendered", state.pageState is ReaderPageUiState.Ready)
        assertEquals("spread mode mismatch", spread, state.spreadEnabled)
        assertEquals("expected 30 page turns", turns, advancedTurns)
        assertTrue("source fetches should stay below page count ($sourceFetches/$pageCount)", sourceFetches < pageCount)
        assertTrue("peak PSS ${peakPssKb}KB exceeds budget ${PSS_BUDGET_KB}KB", peakPssKb <= PSS_BUDGET_KB)

        runCacheDir.deleteRecursively()
        runCatching { reportFile.copyTo(File(context.filesDir, reportFile.name), overwrite = true) }
        viewModel.exit()
    }

    private fun samplePssKb(): Int {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        val info = manager.getProcessMemoryInfo(intArrayOf(Process.myPid()))
        return info.firstOrNull()?.totalPss ?: 0
    }

    private fun refreshRateHz(activity: ComponentActivity): Float {
        val rate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display?.refreshRate ?: 60f
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay.refreshRate
        }
        return if (rate > 1f) rate else 60f
    }

    private fun frameStats(frames: List<Long>, intervalMs: Double): JSONObject {
        val ms = frames.map { it / 1_000_000.0 }.sorted()
        val count = ms.size
        val jankThreshold = intervalMs * 2.0
        val jank = ms.count { it > jankThreshold }
        val overBudget = ms.count { it > intervalMs }
        return JSONObject().apply {
            put("frames", count)
            put("budgetMs", intervalMs)
            put("jankThresholdMs", jankThreshold)
            put("jankFrames", jank)
            put("jankRate", if (count == 0) 0.0 else jank.toDouble() / count)
            put("overBudgetFrames", overBudget)
            put("overBudgetRate", if (count == 0) 0.0 else overBudget.toDouble() / count)
            put("p50Ms", percentile(ms, 0.50))
            put("p90Ms", percentile(ms, 0.90))
            put("p95Ms", percentile(ms, 0.95))
            put("maxMs", ms.lastOrNull() ?: 0.0)
        }
    }

    private fun latencyStats(latencies: List<Long>): JSONObject {
        val sorted = latencies.sorted()
        return JSONObject().apply {
            put("p50Ms", percentile(sorted.map { it.toDouble() }, 0.50))
            put("p95Ms", percentile(sorted.map { it.toDouble() }, 0.95))
            put("maxMs", sorted.lastOrNull() ?: 0L)
            put("meanMs", if (sorted.isEmpty()) 0.0 else sorted.sum().toDouble() / sorted.size)
        }
    }

    private fun percentile(sorted: List<Double>, fraction: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val index = ((sorted.size - 1) * fraction).roundToInt().coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }

    private fun createSyntheticJpeg(seed: Int): ByteArray {
        val width = 1600
        val height = 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(236, 230 - seed * 3, 216))
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(42, 37, 32) }
        val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(214, 205, 188) }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(217, 72, 31) }
        val frame = Paint(ink).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
        }
        val margin = width * 0.06f
        canvas.drawRect(RectF(margin, margin, width - margin, height - margin), frame)
        canvas.drawRect(margin + 70f, 160f, width * 0.55f, 190f, ink)
        canvas.drawRoundRect(RectF(width - margin - 160f, 150f, width - margin, 250f), 14f, 14f, accent)
        val panel = RectF(margin + 70f, 340f, width - margin - 70f, height * 0.68f)
        canvas.drawRect(panel, soft)
        val hills = Path().apply {
            moveTo(panel.left, panel.bottom)
            lineTo(panel.left, panel.bottom - height * 0.16f)
            quadTo(width * 0.36f, panel.bottom - height * 0.30f, width * 0.56f, panel.bottom - height * 0.14f)
            quadTo(width * 0.73f, panel.bottom - height * 0.05f, panel.right, panel.bottom - height * 0.22f)
            lineTo(panel.right, panel.bottom)
            close()
        }
        canvas.drawPath(hills, ink)
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(120, 110, 96) }
        for (index in 0 until 6) {
            val y = height * 0.74f + index * 62f
            canvas.drawRoundRect(RectF(margin + 70f, y, width - margin - 70f - (if (index % 2 == 0) 0f else 260f), y + 22f), 10f, 10f, body)
        }
        val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 37, 32)
            textSize = 72f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText((seed * 37).toString(), width - margin - 70f, height - 100f, number)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 84, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private class SyntheticPageSource(private val count: Int) : ReaderPageSource {
        override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> =
            AppResult.Success(
                ReaderPageList(
                    gallery = gallery,
                    pages = (0 until count).map { index -> ReaderPage(index = index) },
                ),
            )

        override suspend fun resolvePage(
            gallery: ReaderGalleryRef,
            page: ReaderPage,
        ): AppResult<ReaderPageAddress> = AppResult.Success(
            ReaderPageAddress.Remote(
                imageUrl = "synthetic://page/${page.index}",
                referer = "https://example.invalid/reader",
            ),
        )
    }

    private class SyntheticPageFetcher(
        private val jpegs: List<ByteArray>,
        private val delayMillis: Long,
    ) : PageBytesFetcher {
        val fetchCount = AtomicInteger(0)

        override suspend fun fetch(address: ReaderPageAddress): AppResult<ByteArray> {
            fetchCount.incrementAndGet()
            if (delayMillis > 0) delay(delayMillis)
            val pageIndex = ((address as? ReaderPageAddress.Remote)?.imageUrl ?: "0").substringAfterLast('/').toIntOrNull() ?: 0
            return AppResult.Success(jpegs[pageIndex % jpegs.size])
        }
    }

    private class RecordingPageLoader(
        private val delegate: ReaderPageLoader<ReaderPageContent<Bitmap, Drawable>>,
    ) : ReaderPageLoader<ReaderPageContent<Bitmap, Drawable>> {
        val origins = ArrayList<PageLoadOrigin>()

        override suspend fun loadPage(
            gallery: ReaderGalleryRef,
            page: ReaderPage,
            target: PageTargetSize,
        ): PageLoadResult<ReaderPageContent<Bitmap, Drawable>> {
            val result = delegate.loadPage(gallery, page, target)
            if (result is PageLoadResult.Success) origins += result.loaded.origin
            return result
        }

        override fun prefetchNeighbors(
            gallery: ReaderGalleryRef,
            pages: List<ReaderPage>,
            currentIndex: Int,
            target: PageTargetSize,
            spread: com.emaki.domain.reader.PageSpread,
            scope: CoroutineScope,
        ): Job = delegate.prefetchNeighbors(gallery, pages, currentIndex, target, spread, scope)

        override fun cancelPrefetch() = delegate.cancelPrefetch()

        override fun clearMemory() = delegate.clearMemory()
    }

    private companion object {
        const val TAG = "EmakiPerf"
        const val PAGE_COUNT = 120
        const val TURN_COUNT = 30
        const val FETCH_DELAY_MILLIS = 8L
        const val TIMEOUT_MILLIS = 20_000L
        const val PSS_BUDGET_KB = 512 * 1024
    }
}
