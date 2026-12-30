package com.emaki.app.perf

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.util.Base64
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
import com.emaki.core.testing.FakeDownloadRepository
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
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device animated GIF verification (E9-01): real GIF fixtures through the real decode pipeline
 * (AndroidPageDecoder poster + AndroidAnimatedPageDecoder AnimatedImageDrawable) and the reader UI.
 * Verifies auto-play, page-turn stop, spread sync pause/resume and resource release on eviction.
 */
@RunWith(AndroidJUnit4::class)
class ReaderAnimationInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun singleAnimatedPageAutoPlaysAndStopsWhenLeaving() {
        setOrientation(portrait = true)
        val animatedBytes = gifBytes(GIF_RED)
        val staticBytes = syntheticJpeg()
        val scene = buildScene(
            pageCount = 3,
            fetchBytes = { index -> if (index == 0) animatedBytes else staticBytes },
        )
        openReader(scene, startPage = null)

        composeRule.waitUntil(TIMEOUT_MILLIS) {
            val state = scene.viewModel.uiState.value
            state.pagesState is ReaderPagesState.Ready && state.pageState is ReaderPageUiState.Ready
        }
        val firstHandle = (scene.viewModel.uiState.value.pageState as ReaderPageUiState.Ready).animation
        assertNotNull("animated GIF page must expose a playback handle", firstHandle)
        assertTrue("multi-frame GIF should report frames: ${firstHandle!!.frameCount}", firstHandle.frameCount >= 2)
        assertTrue(
            "GIF logical size should be preserved: ${firstHandle.width}x${firstHandle.height}",
            firstHandle.width == 240 && firstHandle.height == 360,
        )
        composeRule.waitUntil(TIMEOUT_MILLIS) { firstHandle.isPlaying }
        assertTrue(scene.viewModel.uiState.value.animationPlaying)

        composeRule.runOnUiThread { scene.viewModel.nextPage() }
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            val state = scene.viewModel.uiState.value
            state.currentIndex == 1 && state.pageState is ReaderPageUiState.Ready
        }
        assertFalse("leaving the animated page must stop playback", firstHandle.isPlaying)
        val staticReady = scene.viewModel.uiState.value.pageState as ReaderPageUiState.Ready
        assertNull("static page must not carry an animation", staticReady.animation)
        assertFalse(scene.viewModel.uiState.value.hasPlayableAnimation)

        composeRule.runOnUiThread {
            scene.viewModel.exit()
            scene.memoryCache.clear()
        }
        composeRule.waitForIdle()
        assertFalse(firstHandle.isPlaying)
    }

    @Test
    fun spreadAnimatedPagesPlayPauseResumeAndReleaseTogether() {
        setOrientation(portrait = false)
        val red = gifBytes(GIF_RED)
        val ink = gifBytes(GIF_INK)
        val staticBytes = syntheticJpeg()
        val scene = buildScene(
            pageCount = 4,
            fetchBytes = { index ->
                when (index) {
                    1 -> red
                    2 -> ink
                    else -> staticBytes
                }
            },
        )
        openReader(scene, startPage = 2)

        composeRule.waitUntil(TIMEOUT_MILLIS) {
            val state = scene.viewModel.uiState.value
            state.pagesState is ReaderPagesState.Ready &&
                state.spreadEnabled &&
                state.pageState is ReaderPageUiState.Ready &&
                state.secondaryPageState is ReaderPageUiState.Ready
        }
        val state = scene.viewModel.uiState.value
        val primary = (state.pageState as ReaderPageUiState.Ready).animation
        val secondary = (state.secondaryPageState as ReaderPageUiState.Ready).animation
        assertNotNull("primary spread page should be animated", primary)
        assertNotNull("secondary spread page should be animated", secondary)
        composeRule.waitUntil(TIMEOUT_MILLIS) { primary!!.isPlaying && secondary!!.isPlaying }

        composeRule.runOnUiThread { scene.viewModel.toggleAnimation() }
        composeRule.waitUntil(TIMEOUT_MILLIS) { !primary!!.isPlaying && !secondary!!.isPlaying }
        assertFalse(scene.viewModel.uiState.value.animationPlaying)

        composeRule.runOnUiThread { scene.viewModel.toggleAnimation() }
        composeRule.waitUntil(TIMEOUT_MILLIS) { primary!!.isPlaying && secondary!!.isPlaying }

        composeRule.runOnUiThread { scene.viewModel.nextPage() }
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            val current = scene.viewModel.uiState.value
            current.currentIndex != 1 && current.pageState is ReaderPageUiState.Ready
        }
        assertFalse("primary animation stops when leaving the spread", primary!!.isPlaying)
        assertFalse("secondary animation stops when leaving the spread", secondary!!.isPlaying)

        composeRule.runOnUiThread {
            scene.viewModel.exit()
            scene.memoryCache.clear()
        }
        composeRule.waitForIdle()
        assertFalse(primary.isPlaying)
        assertFalse(secondary.isPlaying)
    }

    private class Scene(
        val viewModel: ReaderViewModel,
        val memoryCache: MemoryPageCache<ReaderPageContent<Bitmap, Drawable>>,
    )

    private fun buildScene(
        pageCount: Int,
        fetchBytes: (Int) -> ByteArray,
    ): Scene {
        val source = object : ReaderPageSource {
            override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> =
                AppResult.Success(
                    ReaderPageList(
                        gallery = gallery,
                        pages = (0 until pageCount).map { index -> ReaderPage(index = index) },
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
        val fetcher = object : PageBytesFetcher {
            override suspend fun fetch(address: ReaderPageAddress): AppResult<ByteArray> {
                val index = ((address as? ReaderPageAddress.Remote)?.imageUrl ?: "0")
                    .substringAfterLast('/')
                    .toIntOrNull() ?: 0
                return AppResult.Success(fetchBytes(index))
            }
        }
        val diskCache = DiskPageCacheImpl(
            directory = File(context.cacheDir, "reader_animation_${System.currentTimeMillis()}"),
            maxBytes = 32L * 1024 * 1024,
        )
        val memoryCache = MemoryPageCache<ReaderPageContent<Bitmap, Drawable>>(
            maxBytes = 64L * 1024 * 1024,
            onEvict = { _, page -> (page.image as? ReaderPageContent.Animated)?.animation?.release() },
        )
        val decoder = ReaderPageContentDecoder(
            staticDecoder = AndroidPageDecoder(),
            animatedDecoder = AndroidAnimatedPageDecoder(),
        )
        val loader: ReaderPageLoader<ReaderPageContent<Bitmap, Drawable>> = ReaderPageLoaderImpl(
            source = source,
            bytesFetcher = fetcher,
            decoder = decoder,
            memoryCache = memoryCache,
            diskCache = diskCache,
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
            downloadRepository = FakeDownloadRepository(),
            historyRepository = FakeHistoryRepository(),
            progressRecorder = FakeReadingProgressRecorder(),
            bookmarksRepository = FakeBookmarksRepository(),
            settingsRepository = FakeSettingsRepository(
                AppSettings(
                    reading = ReadingSettings(),
                    onboarding = OnboardingSettings(readerGuideSeen = true),
                ),
            ),
            clock = object : Clock {
                override fun nowEpochMillis(): Long = System.currentTimeMillis()
            },
            savedStateHandle = SavedStateHandle(),
        )
        return Scene(viewModel, memoryCache)
    }

    private fun openReader(scene: Scene, startPage: Int?) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                ReaderRoute(
                    viewModel = scene.viewModel,
                    gid = 1L,
                    token = "anim",
                    title = "动图夹具画廊",
                    startPage = startPage,
                    onBack = {},
                    hudAutoHideMillis = Long.MAX_VALUE,
                    noticeAutoDismissMillis = Long.MAX_VALUE,
                )
            }
        }
        composeRule.waitForIdle()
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

    private fun gifBytes(base64: String): ByteArray =
        Base64.decode(base64, Base64.DEFAULT)

    private fun syntheticJpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(236, 230, 216))
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 20_000L

        private const val GIF_RED =
            "R0lGODlh8ABoAYEAAPr27tlIHwAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACAAAACwAAAAA8ABoAQAI/wADCBxIsKDBgwgT" +
            "KlzIsKHDhxAjSpxIsaLFixgzatzIsaPHjyBDihxJsqTJkyhTqlzJsqXLlzBjypxJs6bNmzhz6tzJs6fPn0CDCh1KtKjRo0iTKl3K" +
            "tKnTp1CjSp1KtarVq1izat3KtavXr2DDih1LtqzZs2jTql3Ltq3bt3Djyp1Lt67du3jz6t3Lt6/fv4ADCx5MuLDhw4gTK17MuLHj" +
            "x5AjS55MubLly5gza97MubPnz6BDix5NurTp06hTawXAurVrAKpvvp5NG3bsl7Vzz76tUrfv2rxL/h6+OzhI4siLG9+YvLnr5Rqd" +
            "S2cN/eL069UpXt+ePeL2790dfv8fH37h+PPlEZ5fn97gevTtB75nH3/++/r24afPrz88f/r+/UdegAIOmF2B/UGHoIHVLQjegQ4+" +
            "qGCE3DVIIXYWXigdhBo6x2GHyX0IInEijvhbiSbqhmKKwGXIom/dvQhjjDLmRmCNyrmI43M37mhbjzu25yN1Qg6Jn4/xBYBkkkrW" +
            "yKRAOD4J5YtSypdilQSZiGVBIG7p3oVeHkRhmOotSGZCCJ5pXn5qNmRfmxBJCKd3Hs6J0Yx25qnnnnz26eefgAYq6KCEFmrooYgm" +
            "quiijDbq6KOQRirppJRWaumlmGaq6aacdurpp6CGKuqopJZq6qmopqrqqqy26uqrsMb/KuustNZq66245qrrrrz26uuvwAYr7LDE" +
            "Fmvsscgmq+yyzDbr7LPQRivttNRWa+212Gar7bbcduvtt+CGK+645JZr7rnopqvuuuy26+678MYr77z01mvvvfjmq+++/Pbr778A" +
            "ByzwwAQXbPDBCCes8MIMN+zwwxBHLLFPQ1ZssZkmXazxxvdlzPHHIDd3Usgkl2yjxyanbPLIKrccMssux6wxzDLXvKRwNuccJco6" +
            "96wlzz4HDSbQQhedJtFGJ80m0ko3naBITkc9H81SVz0d1VZnjRzWWnetItNeh80jzmKXneNIZqc9Nklqt811212/DXfWcs9ddd12" +
            "R4133k3vKc130n7/XXTgggdNeOE9T6z44ow37vjjkEcu+eSUV2755ZhnrvnmLAUEACH5BAAIAAAALB4APABVAFEAgfr27tlIHwAA" +
            "AAAAAAj/AAMIHEiwoMGDCBMqXMiwocOHECNKnEixosWLGDNq3Mixo8ePIEOKHEmypMmTKFOqXMmypcuXMGPKnEmzps2bOHPqNAmg" +
            "p8+fAHYuBEq0aFChA40qJbpzqVOjN59KZTpzqlWqL69q/Zl1q9ejK7+KDSt2LMqyaE+iXVtyrduRbuOKjPsWJF25Hu/Szau3Lse+" +
            "fjUCxit4MNvChg9jTBzYImPFFx+nXSx5suPKZSlj/qp589bOnq+CDj11NOmnpk8vTa0aauTWpV/DRs16dk/Etovizg10N2+fG3/3" +
            "Di4c+N/ifIUn//1Rud3cc6FHh922tdrTKUmTxdySu0vJMRnTDwQc9W7TzEgFek2P0GnGgAAh+QQACAAAACw2AFAAVQBRAIH69u7Z" +
            "SB8AAAAAAAAI/wADCBxIsKDBgwgTKlzIsKHDhxAjSpxIsaLFixgzatzIsaPHjyBDihxJsqTJkyhTqlzJsqXLlzBjypxJs6bNmzhz" +
            "6jQJoKfPnwB2LgRKtGhQoQONKiW6c6lTozefSmU6c6pVqi+vav2ZdavXoyu/ig0rdizKsmhPol1bcq3bkW7jioz7FiRduR7v0s2r" +
            "ty7Hvn41AsYreDDbwoYPY0wc2CJjxRcfp10sebLjymUpY/6qefPWzp6vgg49dTTpp6ZPL02tGmrk1qVfw0bNenZPxLaL4s4NdDdv" +
            "nxt/9w4uHPjf4nyFJ//9Ubnd3HOhR4fdtrXa0ylJk8XckrtLyTEZ0w8EHPVu08xIBXpNj9BpxoAAIfkEAAgAAAAsTgBkAFUAUQCB" +
            "+vbu2UgfAAAAAAAACP8AAwgcSLCgwYMIEypcyLChw4cQI0qcSLGixYsYM2rcyLGjx48gQ4ocSbKkyZMoU6pcybKly5cwY8qcSbOm" +
            "zZs4c+o0CaCnz58Adi4ESrRoUKEDjSolunOpU6M3n0plOnOqVaovr2r9mXWr16Mrv4oNK3YsyrJoT6JdW3Kt25Fu44qM+xYkXbke" +
            "79LNq7cux75+NQLGK3gw28KGD2NMHNgiY8UXH6ddLHmy48plKWP+qnnz1s6er4IOPXU06aemTy9NrRpq5NalX8NGzXp2T8S2i+LO" +
            "DXQ3b58bf/cOLhz43+J8hSf//VG53dxzoUeH3ba12tMpSZPF3JK7S8kxGdMPBBz1btPMSAV6TY/QacaAACH5BAAIAAAALGYAeABV" +
            "AFEAgfr27tlIHwAAAAAAAAj/AAMIHEiwoMGDCBMqXMiwocOHECNKnEixosWLGDNq3Mixo8ePIEOKHEmypMmTKFOqXMmypcuXMGPK" +
            "nEmzps2bOHPqNAmgp8+fAHYuBEq0aFChA40qJbpzqVOjN59KZTpzqlWqL69q/Zl1q9ejK7+KDSt2LMqyaE+iXVtyrduRbuOKjPsW" +
            "JF25Hu/Szau3Lse+fjUCxit4MNvChg9jTBzYImPFFx+nXSx5suPKZSlj/qp589bOnq+CDj11NOmnpk8vTa0aauTWpV/DRs16dk/E" +
            "tovizg10N2+fG3/3Di4c+N/ifIUn//1Rud3cc6FHh922tdrTKUmTxdySu0vJMRnTDwQc9W7TzEgFek2P0GnGgAAh+QQACAAAACx+" +
            "AIwAVQBRAIH69u7ZSB8AAAAAAAAI/wADCBxIsKDBgwgTKlzIsKHDhxAjSpxIsaLFixgzatzIsaPHjyBDihxJsqTJkyhTqlzJsqXL" +
            "lzBjypxJs6bNmzhz6jQJoKfPnwB2LgRKtGhQoQONKiW6c6lTozefSmU6c6pVqi+vav2ZdavXoyu/ig0rdizKsmhPol1bcq3bkW7j" +
            "ioz7FiRduR7v0s2rty7Hvn41AsYreDDbwoYPY0wc2CJjxRcfp10sebLjymUpY/6qefPWzp6vgg49dTTpp6ZPL02tGmrk1qVfw0bN" +
            "enZPxLaL4s4NdDdvnxt/9w4uHPjf4nyFJ//9Ubnd3HOhR4fdtrXa0ylJk8XckrtLyTEZ0w8EHPVu08xIBXpNj9BpxoAAOw=="

        private const val GIF_INK =
            "R0lGODlh8ABoAYEAANlIHyolIAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACAAAACwAAAAA8ABoAQAI/wADCBxIsKDBgwgT" +
            "KlzIsKHDhxAjSpxIsaLFixgzatzIsaPHjyBDihxJsqTJkyhTqlzJsqXLlzBjypxJs6bNmzhz6tzJs6fPn0CDCh1KtKjRo0iTKl3K" +
            "tKnTp1CjSp1KtarVq1izat3KtavXr2DDih1LtqzZs2jTql3Ltq3bt3Djyp1Lt67du3jz6t3Lt6/fv4ADCx5MuLDhw4gTK17MuLHj" +
            "x5AjS55MubLly5gza97MubPnz6BDix5NurTp06hTawXAurVrAKpvvp5NG3bsl7Vzz76tUrfv2rxL/h6+OzhI4siLG9+YvLnr5Rqd" +
            "S2cN/eL069UpXt+ePeL2790dfv8fH37h+PPlEZ5fn97gevTtB75nH3/++/r24afPrz88f/r+/UdegAIOmF2B/UGHoIHVLQjegQ4+" +
            "qGCE3DVIIXYWXigdhBo6x2GHyX0IInEijvhbiSbqhmKKwGXIom/dvQhjjDLmRmCNyrmI43M37mhbjzu25yN1Qg6Jn4/xBYBkkkrW" +
            "yKRAOD4J5YtSypdilQSZiGVBIG7p3oVeHkRhmOotSGZCCJ5pXn5qNmRfmxBJCKd3Hs6J0Yx25qnnnnz26eefgAYq6KCEFmrooYgm" +
            "quiijDbq6KOQRirppJRWaumlmGaq6aacdurpp6CGKuqopJZq6qmopqrqqqy26uqrsMb/KuustNZq66245qrrrrz26uuvwAYr7LDE" +
            "Fmvsscgmq+yyzDbr7LPQRivttNRWa+212Gar7bbcduvtt+CGK+645JZr7rnopqvuuuy26+678MYr77z01mvvvfjmq+++/Pbr778A" +
            "ByzwwAQXbPDBCCes8MIMN+zwwxBHLLFPQ1ZssZkmXazxxvdlzPHHIDd3Usgkl2yjxyanbPLIKrccMssux6wxzDLXvKRwNuccJco6" +
            "96wlzz4HDSbQQhedJtFGJ80m0ko3naBITkc9H81SVz0d1VZnjRzWWnetItNeh80jzmKXneNIZqc9Nklqt811212/DXfWcs9ddd12" +
            "R4133k3vKc130n7/XXTgggdNeOE9T6z44ow37vjjkEcu+eSUV2755ZhnrvnmLAUEACH5BAAIAAAALB4APABVAFEAgdlIHyolIAAA" +
            "AAAAAAj/AAMIHEiwoMGDCBMqXMiwocOHECNKnEixosWLGDNq3Mixo8ePIEOKHEmypMmTKFOqXMmypcuXMGPKnEmzps2bOHPqNAmg" +
            "p8+fAHYuBEq0aFChA40qJbpzqVOjN59KZTpzqlWqL69q/Zl1q9ejK7+KDSt2LMqyaE+iXVtyrduRbuOKjPsWJF25Hu/Szau3Lse+" +
            "fjUCxit4MNvChg9jTBzYImPFFx+nXSx5suPKZSlj/qp589bOnq+CDj11NOmnpk8vTa0aauTWpV/DRs16dk/Etovizg10N2+fG3/3" +
            "Di4c+N/ifIUn//1Rud3cc6FHh922tdrTKUmTxdySu0vJMRnTDwQc9W7TzEgFek2P0GnGgAAh+QQACAAAACw2AFAAVQBRAIHZSB8q" +
            "JSAAAAAAAAAI/wADCBxIsKDBgwgTKlzIsKHDhxAjSpxIsaLFixgzatzIsaPHjyBDihxJsqTJkyhTqlzJsqXLlzBjypxJs6bNmzhz" +
            "6jQJoKfPnwB2LgRKtGhQoQONKiW6c6lTozefSmU6c6pVqi+vav2ZdavXoyu/ig0rdizKsmhPol1bcq3bkW7jioz7FiRduR7v0s2r" +
            "ty7Hvn41AsYreDDbwoYPY0wc2CJjxRcfp10sebLjymUpY/6qefPWzp6vgg49dTTpp6ZPL02tGmrk1qVfw0bNenZPxLaL4s4NdDdv" +
            "nxt/9w4uHPjf4nyFJ//9Ubnd3HOhR4fdtrXa0ylJk8XckrtLyTEZ0w8EHPVu08xIBXpNj9BpxoAAIfkEAAgAAAAsTgBkAFUAUQCB" +
            "2UgfKiUgAAAAAAAACP8AAwgcSLCgwYMIEypcyLChw4cQI0qcSLGixYsYM2rcyLGjx48gQ4ocSbKkyZMoU6pcybKly5cwY8qcSbOm" +
            "zZs4c+o0CaCnz58Adi4ESrRoUKEDjSolunOpU6M3n0plOnOqVaovr2r9mXWr16Mrv4oNK3YsyrJoT6JdW3Kt25Fu44qM+xYkXbke" +
            "79LNq7cux75+NQLGK3gw28KGD2NMHNgiY8UXH6ddLHmy48plKWP+qnnz1s6er4IOPXU06aemTy9NrRpq5NalX8NGzXp2T8S2i+LO" +
            "DXQ3b58bf/cOLhz43+J8hSf//VG53dxzoUeH3ba12tMpSZPF3JK7S8kxGdMPBBz1btPMSAV6TY/QacaAACH5BAAIAAAALGYAeABV" +
            "AFEAgdlIHyolIAAAAAAAAAj/AAMIHEiwoMGDCBMqXMiwocOHECNKnEixosWLGDNq3Mixo8ePIEOKHEmypMmTKFOqXMmypcuXMGPK" +
            "nEmzps2bOHPqNAmgp8+fAHYuBEq0aFChA40qJbpzqVOjN59KZTpzqlWqL69q/Zl1q9ejK7+KDSt2LMqyaE+iXVtyrduRbuOKjPsW" +
            "JF25Hu/Szau3Lse+fjUCxit4MNvChg9jTBzYImPFFx+nXSx5suPKZSlj/qp589bOnq+CDj11NOmnpk8vTa0aauTWpV/DRs16dk/E" +
            "tovizg10N2+fG3/3Di4c+N/ifIUn//1Rud3cc6FHh922tdrTKUmTxdySu0vJMRnTDwQc9W7TzEgFek2P0GnGgAAh+QQACAAAACx+" +
            "AIwAVQBRAIHZSB8qJSAAAAAAAAAI/wADCBxIsKDBgwgTKlzIsKHDhxAjSpxIsaLFixgzatzIsaPHjyBDihxJsqTJkyhTqlzJsqXL" +
            "lzBjypxJs6bNmzhz6jQJoKfPnwB2LgRKtGhQoQONKiW6c6lTozefSmU6c6pVqi+vav2ZdavXoyu/ig0rdizKsmhPol1bcq3bkW7j" +
            "ioz7FiRduR7v0s2rty7Hvn41AsYreDDbwoYPY0wc2CJjxRcfp10sebLjymUpY/6qefPWzp6vgg49dTTpp6ZPL02tGmrk1qVfw0bN" +
            "enZPxLaL4s4NdDdvnxt/9w4uHPjf4nyFJ//9Ubnd3HOhR4fdtrXa0ylJk8XckrtLyTEZ0w8EHPVu08xIBXpNj9BpxoAAOw=="
    }
}
