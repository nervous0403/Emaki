package com.emaki.data.reader

import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeOfflineReaderPageSource
import com.emaki.core.testing.FakePageBytesFetcher
import com.emaki.domain.reader.AnimatedDecodeOutcome
import com.emaki.domain.reader.AnimatedPageDecoder
import com.emaki.domain.reader.AnimatedPageHandle
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageSpread
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPageContent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderPageContentLoaderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gallery = ReaderGalleryRef(gid = 21L, token = "tok21", title = "Animated")
    private val target = PageTargetSize(width = 100, height = 150)
    private val animatedBytes = byteArrayOf('G'.code.toByte(), 1, 2, 3, 4)
    private val staticBytes = byteArrayOf(0x7F, 1, 2, 3)

    private class PosterDecoder : PageDecoder<String> {
        var calls: Int = 0

        override suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<String>> {
            calls += 1
            return AppResult.Success(
                DecodedPage(
                    image = "poster:${bytes.size}",
                    width = target.width,
                    height = target.height,
                    byteSize = 1_000L,
                ),
            )
        }

        override fun release(page: DecodedPage<String>) = Unit
    }

    private class TestController : AnimatedPageHandle.Controller {
        var starts: Int = 0
        var stops: Int = 0
        var releases: Int = 0
        var playing: Boolean = false

        override fun start() {
            starts += 1
            playing = true
        }

        override fun stop() {
            stops += 1
            playing = false
        }

        override fun release() {
            releases += 1
            playing = false
        }

        override fun isPlaying(): Boolean = playing
    }

    private class AnimatedStringDecoder : AnimatedPageDecoder<String> {
        val controllers = mutableListOf<TestController>()
        var calls: Int = 0

        override fun isAnimated(bytes: ByteArray): Boolean = bytes.isNotEmpty() && bytes[0] == 'G'.code.toByte()

        override suspend fun decodeAnimation(
            bytes: ByteArray,
            target: PageTargetSize,
        ): AppResult<AnimatedDecodeOutcome<String>> {
            calls += 1
            val controller = TestController()
            controllers += controller
            return AppResult.Success(
                AnimatedDecodeOutcome.Animated(
                    AnimatedPageHandle(
                        image = "anim:$calls",
                        width = target.width,
                        height = target.height,
                        frameCount = 3,
                        byteSize = 500L,
                        controller = controller,
                    ),
                ),
            )
        }
    }

    @Test
    fun animatedPageUsesMemoryCacheAndReplaysFromDiskCache() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val source = FakeOfflineReaderPageSource(pageCount = 3)
        val fetcher = FakePageBytesFetcher { AppResult.Success(animatedBytes) }
        val animated = AnimatedStringDecoder()
        val decoder = ReaderPageContentDecoder(PosterDecoder(), animated)
        val memory = MemoryPageCache<ReaderPageContent<String, String>>(maxBytes = 100_000L)
        val disk = DiskPageCacheImpl(
            directory = tempFolder.newFolder(),
            maxBytes = 10_000L,
            ioDispatcher = dispatcher,
        )
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)
        val pages = (source.getPageList(gallery) as AppResult.Success).value.pages

        val first = loader.loadPage(gallery, pages[0], target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.LOCAL_FILE, first.loaded.origin)
        val content = first.loaded.page.image as ReaderPageContent.Animated
        assertNotNull(content.animation)
        assertEquals(1_500L, first.loaded.page.byteSize)
        assertEquals(1, animated.calls)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(1, fetcher.requests.size)

        val second = loader.loadPage(gallery, pages[0], target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.MEMORY, second.loaded.origin)
        assertSame(content.animation, (second.loaded.page.image as ReaderPageContent.Animated).animation)
        assertEquals(1, animated.calls)

        loader.clearMemory()
        val third = loader.loadPage(gallery, pages[0], target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.DISK, third.loaded.origin)
        val replayed = third.loaded.page.image as ReaderPageContent.Animated
        assertEquals(2, animated.calls)
        assertNotSame(content.animation, replayed.animation)
        assertEquals("anim:2", replayed.animation?.image)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(1, fetcher.requests.size)
    }

    @Test
    fun prefetchNeighborsWarmsAnimatedPagesIntoMemoryCache() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val source = FakeOfflineReaderPageSource(pageCount = 3)
        val fetcher = FakePageBytesFetcher { AppResult.Success(animatedBytes) }
        val animated = AnimatedStringDecoder()
        val decoder = ReaderPageContentDecoder(PosterDecoder(), animated)
        val memory = MemoryPageCache<ReaderPageContent<String, String>>(maxBytes = 100_000L)
        val disk = DiskPageCacheImpl(
            directory = tempFolder.newFolder(),
            maxBytes = 10_000L,
            ioDispatcher = dispatcher,
        )
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)
        val pages = (source.getPageList(gallery) as AppResult.Success).value.pages

        val first = loader.loadPage(gallery, pages[1], target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.LOCAL_FILE, first.loaded.origin)
        assertEquals(1, animated.calls)

        loader.prefetchNeighbors(
            gallery = gallery,
            pages = pages,
            currentIndex = 1,
            target = target,
            spread = PageSpread.SINGLE,
            scope = this,
        ).join()
        assertEquals(3, animated.calls)

        val forward = loader.loadPage(gallery, pages[2], target) as PageLoadResult.Success
        val backward = loader.loadPage(gallery, pages[0], target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.MEMORY, forward.loaded.origin)
        assertEquals(PageLoadOrigin.MEMORY, backward.loaded.origin)
        assertEquals(3, animated.calls)
        assertEquals(3, source.resolveRequests.size)
    }

    @Test
    fun memoryCacheEvictionReleasesAnimatedHandles() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val source = FakeOfflineReaderPageSource(pageCount = 3)
        val fetcher = FakePageBytesFetcher { AppResult.Success(animatedBytes) }
        val animated = AnimatedStringDecoder()
        val decoder = ReaderPageContentDecoder(PosterDecoder(), animated)
        val memory = MemoryPageCache<ReaderPageContent<String, String>>(
            maxBytes = 2_500L,
            onEvict = { _, page ->
                (page.image as? ReaderPageContent.Animated)?.animation?.release()
            },
        )
        val disk = DiskPageCacheImpl(
            directory = tempFolder.newFolder(),
            maxBytes = 10_000L,
            ioDispatcher = dispatcher,
        )
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)
        val pages = (source.getPageList(gallery) as AppResult.Success).value.pages

        loader.loadPage(gallery, pages[0], target)
        assertEquals(1, memory.size)
        assertEquals(0, animated.controllers[0].releases)

        loader.loadPage(gallery, pages[1], target)
        assertEquals(1, memory.size)
        assertEquals(1, animated.controllers[0].releases)
        assertEquals(0, animated.controllers[1].releases)

        loader.clearMemory()
        assertEquals(0, memory.size)
        assertEquals(1, animated.controllers[1].releases)
    }

    @Test
    fun staticPagesNeverInvokeTheAnimatedDecoder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val source = FakeOfflineReaderPageSource(pageCount = 1)
        val fetcher = FakePageBytesFetcher { AppResult.Success(staticBytes) }
        val animated = AnimatedStringDecoder()
        val poster = PosterDecoder()
        val decoder = ReaderPageContentDecoder(poster, animated)
        val memory = MemoryPageCache<ReaderPageContent<String, String>>(maxBytes = 10_000L)
        val disk = DiskPageCacheImpl(
            directory = tempFolder.newFolder(),
            maxBytes = 10_000L,
            ioDispatcher = dispatcher,
        )
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)
        val pages = (source.getPageList(gallery) as AppResult.Success).value.pages

        val loaded = (loader.loadPage(gallery, pages[0], target) as PageLoadResult.Success).loaded
        assertTrue(loaded.page.image is ReaderPageContent.Static)
        assertEquals(1_000L, loaded.page.byteSize)
        assertEquals(0, animated.calls)
        assertEquals(1, poster.calls)
    }
}
