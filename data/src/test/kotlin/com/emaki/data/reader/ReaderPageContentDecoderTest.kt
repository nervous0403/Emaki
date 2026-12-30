package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.AnimatedDecodeOutcome
import com.emaki.domain.reader.AnimatedPageDecoder
import com.emaki.domain.reader.AnimatedPageHandle
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderPageContent
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPageContentDecoderTest {
    private val target = PageTargetSize(width = 100, height = 150)

    private fun gifBytes(frames: Int = 3): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(4, 0, 4, 0, 0, 0, 0))
        repeat(frames) {
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x00, 5, 0, 0x00, 0x00))
            out.write(byteArrayOf(0x2C, 0, 0, 0, 0, 4, 0, 4, 0, 0x00, 0x02, 0x02, 0x4C, 0x01, 0x00))
        }
        out.write(0x3B)
        return out.toByteArray()
    }

    private class RecordingStaticDecoder : PageDecoder<String> {
        val decodeTargets = mutableListOf<PageTargetSize>()
        val released = mutableListOf<DecodedPage<String>>()
        var onDecode: (ByteArray, PageTargetSize) -> AppResult<DecodedPage<String>> = { bytes, target ->
            AppResult.Success(
                DecodedPage(
                    image = "poster:${bytes.size}",
                    width = target.width,
                    height = target.height,
                    byteSize = 1_000L,
                ),
            )
        }

        override suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<String>> {
            decodeTargets += target
            return onDecode(bytes, target)
        }

        override fun release(page: DecodedPage<String>) {
            released += page
        }
    }

    private class FakeAnimatedStringDecoder(
        var animated: (ByteArray) -> Boolean = { true },
        var onDecode: suspend (ByteArray, PageTargetSize) -> AppResult<AnimatedDecodeOutcome<String>> = { _, _ ->
            AppResult.Failure(AppError.Decode("unset"))
        },
    ) : AnimatedPageDecoder<String> {
        var decodeCalls: Int = 0
        val decodeTargets = mutableListOf<PageTargetSize>()

        override fun isAnimated(bytes: ByteArray): Boolean = animated(bytes)

        override suspend fun decodeAnimation(
            bytes: ByteArray,
            target: PageTargetSize,
        ): AppResult<AnimatedDecodeOutcome<String>> {
            decodeCalls += 1
            decodeTargets += target
            return onDecode(bytes, target)
        }
    }

    private fun handle(bytes: Long = 2_000L, frames: Int = 3): AnimatedPageHandle<String> = AnimatedPageHandle(
        image = "anim",
        width = 100,
        height = 150,
        frameCount = frames,
        byteSize = bytes,
    )

    @Test
    fun staticPageGoesThroughStaticDecoderOnly() = runTest {
        val static = RecordingStaticDecoder()
        val animated = FakeAnimatedStringDecoder(animated = { false })
        val decoder = ReaderPageContentDecoder(static, animated)

        val result = (decoder.decode(byteArrayOf(1, 2, 3), target) as AppResult.Success).value
        assertEquals(listOf(target), static.decodeTargets)
        assertEquals(0, animated.decodeCalls)

        val content = result.image
        assertTrue(content is ReaderPageContent.Static)
        content as ReaderPageContent.Static
        assertEquals("poster:3", content.page.image)
        assertEquals(100, content.width)
        assertEquals(150, content.height)
        assertEquals(1_000L, content.byteSize)
        assertEquals(100, result.width)
        assertEquals(150, result.height)
        assertEquals(1_000L, result.byteSize)
    }

    @Test
    fun staticDecodeFailureSkipsAnimatedPathAndPropagates() = runTest {
        val static = RecordingStaticDecoder().apply {
            onDecode = { _, _ -> AppResult.Failure(AppError.Decode("bad poster")) }
        }
        val animated = FakeAnimatedStringDecoder(animated = { true })
        val decoder = ReaderPageContentDecoder(static, animated)

        val result = decoder.decode(byteArrayOf(1), target)
        assertEquals(AppResult.Failure(AppError.Decode("bad poster")), result)
        assertEquals(0, animated.decodeCalls)
        assertTrue(static.released.isEmpty())
    }

    @Test
    fun animatedBytesCombinePosterAndPlaybackHandle() = runTest {
        val static = RecordingStaticDecoder()
        val animationHandle = handle()
        val animated = FakeAnimatedStringDecoder(
            animated = { true },
            onDecode = { _, _ -> AppResult.Success(AnimatedDecodeOutcome.Animated(animationHandle)) },
        )
        val decoder = ReaderPageContentDecoder(static, animated)

        val result = (decoder.decode(gifBytes(frames = 3), target) as AppResult.Success).value
        assertEquals(1, animated.decodeCalls)
        assertEquals(listOf(target), animated.decodeTargets)
        val content = result.image as ReaderPageContent.Animated
        assertEquals("poster:${gifBytes(frames = 3).size}", content.poster.image)
        assertSame(animationHandle, content.animation)
        assertEquals(3, content.frameCount)
        assertFalse(content.firstFrameOnly)
        assertEquals(1_000L + 2_000L, content.byteSize)
        assertEquals(content.byteSize, result.byteSize)
        assertEquals(100, result.width)
        assertEquals(150, result.height)
    }

    @Test
    fun firstFrameOnlyOutcomeMarksFallbackAndUsesPosterBudget() = runTest {
        val static = RecordingStaticDecoder()
        val animated = FakeAnimatedStringDecoder(
            animated = { true },
            onDecode = { _, _ -> AppResult.Success(AnimatedDecodeOutcome.FirstFrameOnly) },
        )
        val decoder = ReaderPageContentDecoder(static, animated)

        val result = (decoder.decode(gifBytes(frames = 4), target) as AppResult.Success).value
        val content = result.image as ReaderPageContent.Animated
        assertNull(content.animation)
        assertTrue(content.firstFrameOnly)
        assertEquals(4, content.frameCount)
        assertEquals(1_000L, content.byteSize)
        assertEquals(1_000L, result.byteSize)
    }

    @Test
    fun animatedDecodeFailureReleasesPosterAndSurfacesDecodeError() = runTest {
        val static = RecordingStaticDecoder()
        val animated = FakeAnimatedStringDecoder(
            animated = { true },
            onDecode = { _, _ -> AppResult.Failure(AppError.Decode("out_of_memory")) },
        )
        val decoder = ReaderPageContentDecoder(static, animated)

        val result = decoder.decode(gifBytes(), target)
        assertEquals(AppResult.Failure(AppError.Decode("out_of_memory")), result)
        assertEquals(1, static.released.size)
        assertEquals("poster:${gifBytes().size}", static.released.single().image)
    }

    @Test
    fun releaseFreesPosterAndAnimation() = runTest {
        val static = RecordingStaticDecoder()
        var releases = 0
        val animationHandle = AnimatedPageHandle(
            image = "anim",
            width = 100,
            height = 150,
            frameCount = 3,
            byteSize = 2_000L,
            controller = object : AnimatedPageHandle.Controller {
                override fun start() = Unit
                override fun stop() = Unit
                override fun release() {
                    releases += 1
                }
                override fun isPlaying(): Boolean = false
            },
        )
        val animated = FakeAnimatedStringDecoder(
            animated = { bytes -> bytes.isNotEmpty() && bytes[0] == 'G'.code.toByte() },
            onDecode = { _, _ -> AppResult.Success(AnimatedDecodeOutcome.Animated(animationHandle)) },
        )
        val decoder = ReaderPageContentDecoder(static, animated)

        val staticPage = (decoder.decode(byteArrayOf(9), target) as AppResult.Success).value
        decoder.release(staticPage)
        assertEquals(1, static.released.size)
        assertEquals(0, releases)

        val animatedPage = (decoder.decode(gifBytes(), target) as AppResult.Success).value
        decoder.release(animatedPage)
        assertEquals(2, static.released.size)
        assertEquals(1, releases)
    }

    @Test
    fun missingAnimatedDecoderKeepsGifAsStatic() = runTest {
        val static = RecordingStaticDecoder()
        val decoder = ReaderPageContentDecoder<String, String>(static, animatedDecoder = null)

        val result = (decoder.decode(gifBytes(), target) as AppResult.Success).value
        assertTrue(result.image is ReaderPageContent.Static)
    }
}
