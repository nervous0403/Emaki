package com.emaki.domain.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReaderModelsTest {
    private val target = PageTargetSize(width = 1080, height = 1920)

    @Test
    fun fitInsideDownscalesPreservingAspectAndNeverUpscales() {
        assertEquals(PageDimensions(1080, 1620), PageSampling.fitInside(4000, 6000, target))
        assertEquals(PageDimensions(1080, 608), PageSampling.fitInside(4000, 2250, target))
        assertEquals(PageDimensions(1080, 1920), PageSampling.fitInside(1080, 1920, target))
        // Small originals stay at their native size instead of being blown up.
        assertEquals(PageDimensions(320, 240), PageSampling.fitInside(320, 240, target))
        assertEquals(PageDimensions(1, 1920), PageSampling.fitInside(1, 10000, target))
        assertEquals(PageDimensions(1080, 1920), PageSampling.fitInside(0, 0, target))
    }

    @Test
    fun sampleSizeUsesPowerOfTwoThatStillCoversTarget() {
        assertEquals(1, PageSampling.sampleSizeFor(1080, 1920, target))
        assertEquals(1, PageSampling.sampleSizeFor(600, 800, target))
        assertEquals(2, PageSampling.sampleSizeFor(4000, 6000, target))
        assertEquals(4, PageSampling.sampleSizeFor(5000, 8000, target))
        assertEquals(8, PageSampling.sampleSizeFor(16000, 20000, target))
        assertEquals(1, PageSampling.sampleSizeFor(0, 1000, target))

        val computed = PageSampling.sampleSizeFor(4000, 6000, target)
        assertEquals(2, computed)
        assertEquals(true, 4000 / computed >= target.width && 6000 / computed >= target.height)
        assertEquals(false, 4000 / (computed * 2) >= target.width && 6000 / (computed * 2) >= target.height)
    }

    @Test
    fun prefetchPlannerFollowsSingleAndSpreadRadiiWithBounds() {
        assertEquals(listOf(1, 2), PagePrefetchPlanner.neighborIndices(0, 4, PageSpread.DOUBLE))
        assertEquals(listOf(2, 0, 3), PagePrefetchPlanner.neighborIndices(1, 4, PageSpread.DOUBLE))
        assertEquals(listOf(3, 1), PagePrefetchPlanner.neighborIndices(2, 4, PageSpread.SINGLE))
        assertEquals(listOf(4, 2, 1), PagePrefetchPlanner.neighborIndices(3, 5, PageSpread.DOUBLE))
        assertEquals(listOf(1, 2), PagePrefetchPlanner.neighborIndices(0, 3, PageSpread.DOUBLE))
        assertEquals(emptyList<Int>(), PagePrefetchPlanner.neighborIndices(0, 1, PageSpread.SINGLE))
        assertEquals(emptyList<Int>(), PagePrefetchPlanner.neighborIndices(-1, 4, PageSpread.SINGLE))
        assertEquals(emptyList<Int>(), PagePrefetchPlanner.neighborIndices(4, 4, PageSpread.SINGLE))
        assertEquals(1, PagePrefetchPlanner.radius(PageSpread.SINGLE))
        assertEquals(2, PagePrefetchPlanner.radius(PageSpread.DOUBLE))
    }

    @Test
    fun pageListExposesNeighborsByIndexAndModelValidation() {
        val gallery = ReaderGalleryRef(gid = 42, token = "tok42", title = "Gallery")
        val pages = (0 until 5).map { ReaderPage(index = it, pageUrl = "https://e-hentai.org/s/0e82cbc893/42-${it + 1}") }
        val list = ReaderPageList(gallery = gallery, pages = pages, previewPages = 2)

        assertEquals(5, list.pageCount)
        assertEquals(3, list.pageAt(2)!!.pageNumber)
        assertEquals(listOf(2, 0, 3), list.neighbors(1, PageSpread.DOUBLE).map { it.index })
        assertEquals(listOf(4, 2), list.neighbors(3, PageSpread.SINGLE).map { it.index })
        assertEquals(listOf(1), list.neighbors(0, PageSpread.SINGLE).map { it.index })

        assertThrows(IllegalArgumentException::class.java) { ReaderGalleryRef(0, "tok") }
        assertThrows(IllegalArgumentException::class.java) { ReaderGalleryRef(1, " ") }
        assertThrows(IllegalArgumentException::class.java) { ReaderPage(-1) }
        assertThrows(IllegalArgumentException::class.java) { PageTargetSize(0, 100) }
        assertThrows(IllegalArgumentException::class.java) { PageCacheKey(0, 0, target) }
        assertThrows(IllegalArgumentException::class.java) { PageDiskKey(1, -1) }
        assertThrows(IllegalArgumentException::class.java) { DecodedPage("x", 0, 1, 0) }
    }

    @Test
    fun skipHathUrlHelperAppendsOnlySafeKeysAndPreservesQueryAndFragment() {
        assertEquals(
            "https://img.example/h/1.jpg?nl=26664-430636",
            ReaderImageUrls.withSkipHath("https://img.example/h/1.jpg", "26664-430636"),
        )
        assertEquals(
            "https://e-hentai.org/fullimg.php?gid=1&page=2&nl=12-34",
            ReaderImageUrls.withSkipHath("https://e-hentai.org/fullimg.php?gid=1&page=2", "12-34"),
        )
        assertEquals(
            "https://img.example/h/1.jpg?ks=1&nl=abc_D-9#frag",
            ReaderImageUrls.withSkipHath("https://img.example/h/1.jpg?ks=1#frag", "abc_D-9"),
        )
        assertEquals(
            "https://img.example/h/1.jpg?nl=existing",
            ReaderImageUrls.withSkipHath("https://img.example/h/1.jpg?nl=existing", "new-key"),
        )
        assertEquals("https://img.example/h/1.jpg", ReaderImageUrls.withSkipHath("https://img.example/h/1.jpg", "  "))
        assertEquals("https://img.example/h/1.jpg", ReaderImageUrls.withSkipHath("https://img.example/h/1.jpg", null))
        assertEquals(
            "https://img.example/h/1.jpg",
            ReaderImageUrls.withSkipHath("https://img.example/h/1.jpg", "bad key&x=1"),
        )
    }

    @Test
    fun imageMimeSniffingRecognizesFormatsAndFallsBackToUrlExtension() {
        assertEquals(
            PageImageMime.JPEG,
            PageImageMime.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)),
        )
        assertEquals(
            PageImageMime.PNG,
            PageImageMime.detect(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)),
        )
        assertEquals(PageImageMime.GIF, PageImageMime.detect("GIF89a".toByteArray()))
        assertEquals(PageImageMime.WEBP, PageImageMime.detect("RIFFxxxxWEBP".toByteArray()))
        assertEquals(PageImageMime.PNG, PageImageMime.detect(byteArrayOf(1, 2), "https://img.example/1.png?x=1"))
        assertEquals(PageImageMime.WEBP, PageImageMime.detect(byteArrayOf(), "https://img.example/a.WEBP"))
        assertEquals(PageImageMime.GIF, PageImageMime.detect(byteArrayOf(), "https://img.example/a.gif"))
        assertEquals(PageImageMime.JPEG, PageImageMime.detect(byteArrayOf(), null))
        assertEquals("jpg", PageImageMime.extensionFor("image/jpeg"))
        assertEquals("png", PageImageMime.extensionFor("image/png"))
        assertEquals("webp", PageImageMime.extensionFor("image/webp; charset=x"))
        assertEquals("gif", PageImageMime.extensionFor(PageImageMime.GIF))
    }
}
