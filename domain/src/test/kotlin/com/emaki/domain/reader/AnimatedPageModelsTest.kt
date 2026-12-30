package com.emaki.domain.reader

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedPageModelsTest {
    private fun gifBytes(
        width: Int = 4,
        height: Int = 4,
        frames: Int = 1,
        delayCs: Int = 5,
        globalColorTable: Boolean = false,
        localColorTable: Boolean = false,
        trailer: Boolean = true,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        out.write(width and 0xFF)
        out.write((width shr 8) and 0xFF)
        out.write(height and 0xFF)
        out.write((height shr 8) and 0xFF)
        out.write(if (globalColorTable) 0x80 else 0x00)
        out.write(0)
        out.write(0)
        if (globalColorTable) repeat(6) { out.write(0) }
        repeat(frames) {
            out.write(0x21)
            out.write(0xF9)
            out.write(0x04)
            out.write(0x00)
            out.write(delayCs and 0xFF)
            out.write((delayCs shr 8) and 0xFF)
            out.write(0x00)
            out.write(0x00)
            out.write(0x2C)
            repeat(4) { out.write(0) }
            out.write(width and 0xFF)
            out.write((width shr 8) and 0xFF)
            out.write(height and 0xFF)
            out.write((height shr 8) and 0xFF)
            out.write(if (localColorTable) 0x80 else 0x00)
            if (localColorTable) repeat(6) { out.write(0) }
            out.write(0x02)
            out.write(0x02)
            out.write(0x4C)
            out.write(0x01)
            out.write(0x00)
        }
        if (trailer) out.write(0x3B)
        return out.toByteArray()
    }

    @Test
    fun inspectsGifLogicalScreenFramesAndDuration() {
        val single = GifAnimationInspector.inspect(gifBytes(width = 12, height = 7, frames = 1, delayCs = 4))
        assertNotNull(single)
        assertEquals(12, single!!.width)
        assertEquals(7, single.height)
        assertEquals(1, single.frameCount)
        assertFalse(single.isAnimated)
        assertEquals(40L, single.totalDurationMs)

        val animated = GifAnimationInspector.inspect(gifBytes(width = 8, height = 6, frames = 12, delayCs = 5))
        assertNotNull(animated)
        assertEquals(8, animated!!.width)
        assertEquals(6, animated.height)
        assertEquals(12, animated.frameCount)
        assertTrue(animated.isAnimated)
        assertEquals(600L, animated.totalDurationMs)
    }

    @Test
    fun skipsGlobalAndLocalColorTables() {
        val info = GifAnimationInspector.inspect(
            gifBytes(width = 16, height = 9, frames = 3, globalColorTable = true, localColorTable = true),
        )
        assertNotNull(info)
        assertEquals(3, info!!.frameCount)
        assertEquals(16, info.width)
        assertEquals(9, info.height)
    }

    @Test
    fun rejectsNonGifAndMalformedInputs() {
        assertFalse(GifAnimationInspector.isGif(ByteArray(0)))
        assertFalse(GifAnimationInspector.isGif(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
        assertFalse(
            GifAnimationInspector.isGif(
                "GIF89a".toByteArray(Charsets.US_ASCII) + ByteArray(4),
            ),
        )
        assertNull(GifAnimationInspector.inspect("not a gif".toByteArray(Charsets.US_ASCII)))

        val zeroScreen = gifBytes(width = 0, height = 4)
        assertNull(GifAnimationInspector.inspect(zeroScreen))

        val noFrames = gifBytes(frames = 1).let { bytes ->
            // Cut right after the header + logical screen descriptor + GCT-less bytes before the first block.
            bytes.copyOfRange(0, 13)
        }
        assertNull(GifAnimationInspector.inspect(noFrames))
    }

    @Test
    fun truncatedStreamReportsObservedFrames() {
        val full = gifBytes(frames = 4)
        val truncated = full.copyOfRange(0, full.size - 20)
        val info = GifAnimationInspector.inspect(truncated)
        assertNotNull(info)
        assertTrue(info!!.frameCount in 2..3)
    }

    @Test
    fun frameLimitStopsScanning() {
        val info = GifAnimationInspector.inspect(gifBytes(frames = 10), frameLimit = 3)
        assertNotNull(info)
        assertEquals(3, info!!.frameCount)
        assertTrue(info.isAnimated)
        assertEquals(2, GifAnimationInspector.inspect(gifBytes(frames = 10), frameLimit = 2)?.frameCount)
    }

    @Test
    fun limitsReportViolationReasons() {
        val base = GifInfo(width = 100, height = 100, frameCount = 4, totalDurationMs = 100)
        assertEquals(null, AnimatedPageLimits().violation(base))

        assertEquals(
            AnimatedPageLimits.REASON_TOO_MANY_FRAMES,
            AnimatedPageLimits(maxFrames = 3).violation(base),
        )
        assertEquals(
            AnimatedPageLimits.REASON_TOO_MANY_PIXELS,
            AnimatedPageLimits(maxPixels = 100L * 100L - 1).violation(base),
        )
        assertEquals(
            AnimatedPageLimits.REASON_TOO_LARGE,
            AnimatedPageLimits(maxMemoryBytes = 1_000L).violation(base),
        )
        // 100*100*4*4 frames = 160_000 bytes fits the default budget.
        assertEquals(160_000L, AnimatedPageLimits().memoryBytes(100, 100, 4))
    }

    @Test
    fun memoryEstimateCapsFrameCharge() {
        val limits = AnimatedPageLimits(frameChargeCap = 8)
        val capped = limits.memoryBytes(10, 20, frameCount = 500)
        assertEquals(10L * 20L * 4L * 8L, capped)
        assertEquals(10L * 20L * 4L * 2L, limits.memoryBytes(10, 20, frameCount = 2))
        assertEquals(limits.frameScanLimit, limits.maxFrames + 1)
    }

    @Test
    fun animatedHandleDelegatesPlaybackToController() {
        var starts = 0
        var stops = 0
        var releases = 0
        var playing = false
        val controller = object : AnimatedPageHandle.Controller {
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
        val handle = AnimatedPageHandle(
            image = "animation",
            width = 10,
            height = 20,
            frameCount = 3,
            byteSize = 640L,
            controller = controller,
        )
        assertFalse(handle.isPlaying)
        handle.start()
        assertTrue(handle.isPlaying)
        handle.stop()
        assertFalse(handle.isPlaying)
        handle.release()
        assertEquals(1, starts)
        assertEquals(1, stops)
        assertEquals(1, releases)

        val noOp = AnimatedPageHandle<String>(image = "x", width = 1, height = 1, frameCount = 1, byteSize = 0L)
        noOp.start()
        noOp.stop()
        noOp.release()
        assertFalse(noOp.isPlaying)
    }

    @Test
    fun animatedHandleRequiresPositiveDimensions() {
        val failures = runCatching {
            AnimatedPageHandle<String>(image = "x", width = 0, height = 1, frameCount = 1, byteSize = 0L)
        }
        assertTrue(failures.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun readerPageContentAggregatesDimensionsAndByteSize() {
        val poster = DecodedPage(image = "poster", width = 100, height = 150, byteSize = 1_000L)
        val handle = AnimatedPageHandle(image = "anim", width = 100, height = 150, frameCount = 3, byteSize = 2_000L)
        val static = ReaderPageContent.Static(poster)
        assertEquals(100, static.width)
        assertEquals(150, static.height)
        assertEquals(1_000L, static.byteSize)

        val animated = ReaderPageContent.Animated(poster = poster, animation = handle, frameCount = 3)
        assertEquals(100, animated.width)
        assertEquals(150, animated.height)
        assertEquals(3_000L, animated.byteSize)
        assertFalse(animated.firstFrameOnly)

        val firstFrameOnly = ReaderPageContent.Animated<String, String>(
            poster = poster,
            animation = null,
            frameCount = 3,
            firstFrameOnly = true,
        )
        assertEquals(1_000L, firstFrameOnly.byteSize)
        assertTrue(firstFrameOnly.firstFrameOnly)
    }

    @Test
    fun firstFrameOnlyMustMatchMissingAnimation() {
        val poster = DecodedPage(image = "poster", width = 10, height = 10, byteSize = 10L)
        val handle = AnimatedPageHandle<String>(image = "anim", width = 10, height = 10, frameCount = 2, byteSize = 10L)
        val missingFlag = runCatching {
            ReaderPageContent.Animated<String, String>(poster = poster, animation = null, frameCount = 2, firstFrameOnly = false)
        }
        assertTrue(missingFlag.exceptionOrNull() is IllegalArgumentException)
        val extraFlag = runCatching {
            ReaderPageContent.Animated(poster = poster, animation = handle, frameCount = 2, firstFrameOnly = true)
        }
        assertTrue(extraFlag.exceptionOrNull() is IllegalArgumentException)
    }
}
