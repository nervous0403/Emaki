package com.emaki.app.perf

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.feature.gallery.GalleryListStatus
import com.emaki.feature.gallery.GalleryScreen
import com.emaki.feature.gallery.GalleryScreenState
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.roundToInt

/**
 * On-device long-list scroll harness (E8-03): renders the real gallery grid with 120 synthetic
 * items (no network, no thumbnails) and performs 30 swipe-up gestures while collecting
 * [FrameMetrics.TOTAL_DURATION] and process PSS. Reports are written as JSON under the app's
 * external files directory and mirrored to logcat (`EmakiPerf`). Mirrors the E5-04 reader
 * harness so list jank, long-list memory and first-screen time can be compared across builds.
 */
@RunWith(AndroidJUnit4::class)
class GalleryScrollPerformanceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun galleryGrid120ItemsScrolls30Times() {
        val items = (1..ITEM_COUNT).map { index -> FakeGalleryData.summary(index = index) }
        val state = GalleryScreenState(
            items = items,
            listStatus = GalleryListStatus.Content,
            totalPages = 52,
        )
        val gridState = LazyStaggeredGridState()
        val activity = composeRule.activity
        val window = activity.window
        val frameHandler = Handler(Looper.getMainLooper())
        val frameLock = Any()
        val frameDurations = ArrayList<Long>(4096)
        val frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (total > 0) synchronized(frameLock) { frameDurations += total }
        }
        window.addOnFrameMetricsAvailableListener(frameListener, frameHandler)

        val baselinePssKb = samplePssKb()
        var peakPssKb = baselinePssKb
        val startNanos = System.nanoTime()

        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryScreen(
                    state = state,
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = {},
                    onJumpToPage = {},
                    compact = true,
                    gridState = gridState,
                )
            }
        }
        composeRule.waitForIdle()
        val firstScreenMs = (System.nanoTime() - startNanos) / 1_000_000
        val firstScreenFrames = synchronized(frameLock) { frameDurations.toList() }
        synchronized(frameLock) { frameDurations.clear() }

        var swipes = 0
        repeat(SCROLL_COUNT) {
            val before = gridState.firstVisibleItemIndex
            composeRule.onNodeWithTag("gallery_grid").performTouchInput { swipeUp() }
            composeRule.waitForIdle()
            if (gridState.firstVisibleItemIndex > before) swipes += 1
            peakPssKb = maxOf(peakPssKb, samplePssKb())
        }
        val scrollFrames = synchronized(frameLock) { frameDurations.toList() }

        window.removeOnFrameMetricsAvailableListener(frameListener)
        val refreshRateHz = refreshRateHz(activity)
        val intervalMs = 1000.0 / refreshRateHz
        val report = JSONObject().apply {
            put("scenario", "gallery_grid_120")
            put("deviceModel", Build.MODEL)
            put("sdk", Build.VERSION.SDK_INT)
            put("refreshRateHz", refreshRateHz)
            put("itemCount", ITEM_COUNT)
            put("scrollGestures", SCROLL_COUNT)
            put("advancedScrolls", swipes)
            put("firstVisibleItemIndex", gridState.firstVisibleItemIndex)
            put("firstScreenMs", firstScreenMs)
            put("firstScreenFrames", frameStats(firstScreenFrames, intervalMs))
            put("scrollFrames", frameStats(scrollFrames, intervalMs))
            put("pssKb", JSONObject().apply {
                put("baseline", baselinePssKb)
                put("peak", peakPssKb)
                put("delta", peakPssKb - baselinePssKb)
            })
        }
        val reportFile = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            "e8_03_gallery_scroll.json",
        )
        reportFile.parentFile?.mkdirs()
        reportFile.writeText(report.toString(2))
        Log.i(TAG, "PERF " + report.toString())

        assertTrue("gallery feed should scroll ($swipes/$SCROLL_COUNT)", swipes > 0)
        assertTrue(
            "first visible item should advance (${gridState.firstVisibleItemIndex})",
            gridState.firstVisibleItemIndex > 0,
        )
        assertTrue("peak PSS ${peakPssKb}KB exceeds budget ${PSS_BUDGET_KB}KB", peakPssKb <= PSS_BUDGET_KB)
        runCatching { reportFile.copyTo(File(context.filesDir, reportFile.name), overwrite = true) }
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

    private fun percentile(sorted: List<Double>, fraction: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val index = ((sorted.size - 1) * fraction).roundToInt().coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }

    private companion object {
        const val TAG = "EmakiPerf"
        const val ITEM_COUNT = 120
        const val SCROLL_COUNT = 30
        const val PSS_BUDGET_KB = 512 * 1024
    }
}
