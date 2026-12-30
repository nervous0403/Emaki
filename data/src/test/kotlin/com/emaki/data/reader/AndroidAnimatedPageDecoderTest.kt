package com.emaki.data.reader

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.AnimatedDecodeOutcome
import com.emaki.domain.reader.AnimatedPageLimits
import com.emaki.domain.reader.PageTargetSize
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class AndroidAnimatedPageDecoderTest {
    private val target = PageTargetSize(width = 100, height = 200)

    private fun gifBytes(
        width: Int = 40,
        height: Int = 30,
        frames: Int = 3,
        delayCs: Int = 5,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        out.write(width and 0xFF)
        out.write((width shr 8) and 0xFF)
        out.write(height and 0xFF)
        out.write((height shr 8) and 0xFF)
        repeat(3) { out.write(0) }
        repeat(frames) {
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x00))
            out.write(delayCs and 0xFF)
            out.write((delayCs shr 8) and 0xFF)
            out.write(byteArrayOf(0x00, 0x00, 0x2C))
            repeat(4) { out.write(0) }
            out.write(width and 0xFF)
            out.write((width shr 8) and 0xFF)
            out.write(height and 0xFF)
            out.write((height shr 8) and 0xFF)
            out.write(byteArrayOf(0x00, 0x02, 0x02, 0x4C, 0x01, 0x00))
        }
        out.write(0x3B)
        return out.toByteArray()
    }

    private class FakePlatformImage(
        override val width: Int = 40,
        override val height: Int = 30,
        override val isAnimated: Boolean = true,
        override val platformObject: Any = ColorDrawable(Color.RED),
    ) : PlatformAnimatedImage {
        var starts: Int = 0
        var stops: Int = 0
        var playing: Boolean = false

        override fun start() {
            starts += 1
            playing = true
        }

        override fun stop() {
            stops += 1
            playing = false
        }

        override fun isPlaying(): Boolean = playing
    }

    private class FakePlatformDecoder(
        var onDecode: (ByteArray) -> PlatformAnimatedImage? = { null },
    ) : PlatformAnimationDecoder {
        var calls: Int = 0

        override fun decode(bytes: ByteArray): PlatformAnimatedImage? {
            calls += 1
            return onDecode(bytes)
        }
    }

    @Test
    fun isAnimatedOnlyForMultiFrameGif() {
        val decoder = AndroidAnimatedPageDecoder(null, AnimatedPageLimits(), StandardTestDispatcher())
        assertTrue(decoder.isAnimated(gifBytes(frames = 3)))
        assertFalse(decoder.isAnimated(gifBytes(frames = 1)))
        assertFalse(decoder.isAnimated(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
        assertFalse(decoder.isAnimated(ByteArray(0)))
        assertFalse(decoder.isAnimated("not a gif at all".toByteArray()))
    }

    @Test
    fun platformBelowApi28DegradesToFirstFrameOnly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val decoder = AndroidAnimatedPageDecoder(null, AnimatedPageLimits(), dispatcher)
        val result = decoder.decodeAnimation(gifBytes(frames = 3), target)
        assertEquals(AppResult.Success(AnimatedDecodeOutcome.FirstFrameOnly), result)
    }

    @Test
    fun decodesHandleThroughPlatformDecoderAndForwardsPlayback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val drawable = ColorDrawable(Color.BLUE)
        val platformImage = FakePlatformImage(width = 40, height = 30, platformObject = drawable)
        val platform = FakePlatformDecoder { platformImage }
        val limits = AnimatedPageLimits()
        val decoder = AndroidAnimatedPageDecoder(platform, limits, dispatcher)

        val result = decoder.decodeAnimation(gifBytes(frames = 3), target)
        val outcome = (result as AppResult.Success).value as AnimatedDecodeOutcome.Animated
        val handle = outcome.handle
        assertEquals(1, platform.calls)
        assertSame(drawable, handle.image)
        assertEquals(40, handle.width)
        assertEquals(30, handle.height)
        assertEquals(3, handle.frameCount)
        assertEquals(limits.memoryBytes(40, 30, 3), handle.byteSize)
        assertTrue(handle.image is Drawable)

        handle.start()
        assertTrue(handle.isPlaying)
        assertEquals(1, platformImage.starts)
        handle.stop()
        assertFalse(handle.isPlaying)
        assertEquals(1, platformImage.stops)
        handle.start()
        handle.release()
        assertFalse(handle.isPlaying)
        assertEquals(2, platformImage.stops)
    }

    @Test
    fun limitsBlockDecodingBeforePlatformIsTouched() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val platform = FakePlatformDecoder { FakePlatformImage() }
        val bytes = gifBytes(width = 40, height = 30, frames = 5)

        val frameLimited = AndroidAnimatedPageDecoder(platform, AnimatedPageLimits(maxFrames = 4), dispatcher)
        assertEquals(
            AppResult.Failure(AppError.Decode(AnimatedPageLimits.REASON_TOO_MANY_FRAMES)),
            frameLimited.decodeAnimation(bytes, target),
        )
        val pixelLimited = AndroidAnimatedPageDecoder(platform, AnimatedPageLimits(maxPixels = 40L * 30L - 1), dispatcher)
        assertEquals(
            AppResult.Failure(AppError.Decode(AnimatedPageLimits.REASON_TOO_MANY_PIXELS)),
            pixelLimited.decodeAnimation(bytes, target),
        )
        val memoryLimited = AndroidAnimatedPageDecoder(platform, AnimatedPageLimits(maxMemoryBytes = 1_000L), dispatcher)
        assertEquals(
            AppResult.Failure(AppError.Decode(AnimatedPageLimits.REASON_TOO_LARGE)),
            memoryLimited.decodeAnimation(bytes, target),
        )
        assertEquals(0, platform.calls)

        // Platform-reported size beyond the limit is rejected after decode.
        val oversized = AndroidAnimatedPageDecoder(
            FakePlatformDecoder { FakePlatformImage(width = 4096, height = 4096) },
            AnimatedPageLimits(maxPixels = 1_000_000, maxMemoryBytes = Long.MAX_VALUE),
            dispatcher,
        )
        assertEquals(
            AppResult.Failure(AppError.Decode(AnimatedPageLimits.REASON_TOO_MANY_PIXELS)),
            oversized.decodeAnimation(gifBytes(width = 4, height = 4), target),
        )
    }

    @Test
    fun invalidNotAnimatedAndPlatformFailuresMapToDecodeErrors() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val decoder = AndroidAnimatedPageDecoder(FakePlatformDecoder { FakePlatformImage() }, AnimatedPageLimits(), dispatcher)

        assertEquals(AppResult.Failure(AppError.Decode("empty")), decoder.decodeAnimation(ByteArray(0), target))
        assertEquals(
            AppResult.Failure(AppError.Decode("unsupported_or_corrupt")),
            decoder.decodeAnimation("plain bytes".toByteArray(), target),
        )
        assertEquals(
            AppResult.Failure(AppError.Decode("not_animated")),
            decoder.decodeAnimation(gifBytes(frames = 1), target),
        )

        val nullPlatform = AndroidAnimatedPageDecoder(FakePlatformDecoder { null }, AnimatedPageLimits(), dispatcher)
        assertEquals(
            AppResult.Failure(AppError.Decode("unsupported_or_corrupt")),
            nullPlatform.decodeAnimation(gifBytes(), target),
        )

        val staticPlatform = AndroidAnimatedPageDecoder(
            FakePlatformDecoder { FakePlatformImage(isAnimated = false) },
            AnimatedPageLimits(),
            dispatcher,
        )
        assertEquals(
            AppResult.Failure(AppError.Decode("unsupported_or_corrupt")),
            staticPlatform.decodeAnimation(gifBytes(), target),
        )

        val oom = AndroidAnimatedPageDecoder(
            FakePlatformDecoder { throw OutOfMemoryError("heap") },
            AnimatedPageLimits(),
            dispatcher,
        )
        assertEquals(
            AppResult.Failure(AppError.Decode("out_of_memory")),
            oom.decodeAnimation(gifBytes(), target),
        )

        val throwing = AndroidAnimatedPageDecoder(
            FakePlatformDecoder { throw IllegalStateException("corrupt frame") },
            AnimatedPageLimits(),
            dispatcher,
        )
        assertEquals(
            AppResult.Failure(AppError.Decode("corrupt frame")),
            throwing.decodeAnimation(gifBytes(), target),
        )
    }

    @Test
    fun decodeRunsOffCallerThreadAndHonorsCancellation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val platform = FakePlatformDecoder { FakePlatformImage() }
        val decoder = AndroidAnimatedPageDecoder(platform, AnimatedPageLimits(), dispatcher)

        val deferred = async { decoder.decodeAnimation(gifBytes(), target) }
        assertFalse("decode must not run inline before the injected dispatcher advances", deferred.isCompleted)
        assertEquals(0, platform.calls)
        advanceUntilIdle()
        assertTrue(deferred.await() is AppResult.Success)
        assertEquals(1, platform.calls)

        val cancelPlatform = FakePlatformDecoder { FakePlatformImage() }
        val cancelDecoder = AndroidAnimatedPageDecoder(cancelPlatform, AnimatedPageLimits(), dispatcher)
        var delivered = false
        val job = launch {
            cancelDecoder.decodeAnimation(gifBytes(), target)
            delivered = true
        }
        job.cancel()
        advanceUntilIdle()
        assertTrue(job.isCancelled)
        assertFalse(delivered)
        assertEquals(0, cancelPlatform.calls)
    }
}
