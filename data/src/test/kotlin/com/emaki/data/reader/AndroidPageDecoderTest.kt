package com.emaki.data.reader

import android.app.Application
import android.graphics.Bitmap
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.PageTargetSize
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class AndroidPageDecoderTest {
    private val target = PageTargetSize(width = 100, height = 200)

    private class FakePlatformDecoder(
        private val result: () -> Bitmap?,
    ) : PlatformImageDecoder {
        var calls: Int = 0
        var lastTarget: PageTargetSize? = null

        override fun decode(bytes: ByteArray, target: PageTargetSize): Bitmap? {
            calls += 1
            lastTarget = target
            return result()
        }
    }

    @Test
    fun decodeRunsOffCallerThreadAndReportsBitmapSize() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val bitmap = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888)
        val platform = FakePlatformDecoder { bitmap }
        val decoder = AndroidPageDecoder(platform, dispatcher)

        val deferred = async { decoder.decode(ByteArray(4) { 9 }, target) }
        assertFalse("decode must not run inline before the injected dispatcher advances", deferred.isCompleted)
        assertEquals(0, platform.calls)
        advanceUntilIdle()

        val page = (deferred.await() as AppResult.Success).value
        assertEquals(1, platform.calls)
        assertEquals(target, platform.lastTarget)
        assertEquals(100, page.width)
        assertEquals(200, page.height)
        assertEquals(bitmap, page.image)
        val expectedBytes = bitmap.allocationByteCount.toLong().takeIf { it > 0 } ?: 80_000L
        assertEquals(expectedBytes, page.byteSize)
    }

    @Test
    fun emptyAndInvalidBytesMapToDecodeErrors() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val platform = FakePlatformDecoder { null }
        val decoder = AndroidPageDecoder(platform, dispatcher)

        assertEquals(
            AppResult.Failure(AppError.Decode("empty")),
            decoder.decode(ByteArray(0), target),
        )
        assertEquals(0, platform.calls)

        val invalid = decoder.decode(ByteArray(4), target)
        assertEquals(AppResult.Failure(AppError.Decode("unsupported_or_corrupt")), invalid)
        assertEquals(1, platform.calls)
    }

    @Test
    fun decoderExceptionsAndOutOfMemoryMapToDecodeErrors() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val throwing = AndroidPageDecoder(FakePlatformDecoder { throw IllegalStateException("boom") }, dispatcher)
        assertEquals(
            AppResult.Failure(AppError.Decode("boom")),
            throwing.decode(ByteArray(3), target),
        )

        val oom = AndroidPageDecoder(FakePlatformDecoder { throw OutOfMemoryError("heap") }, dispatcher)
        assertEquals(
            AppResult.Failure(AppError.Decode("out_of_memory")),
            oom.decode(ByteArray(3), target),
        )

        val nonRetryable = AppError.Decode("boom")
        assertFalse(nonRetryable.retryable)
        assertEquals("error_decode", nonRetryable.messageKey)
    }

    @Test
    fun releaseRecyclesBitmapAndRejectsRecycledOutput() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        val decoder = AndroidPageDecoder(FakePlatformDecoder { bitmap }, dispatcher)

        val page = (decoder.decode(ByteArray(3), target) as AppResult.Success).value
        decoder.release(page)
        assertTrue(bitmap.isRecycled)

        val recycled = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        recycled.recycle()
        val fromRecycled = AndroidPageDecoder(FakePlatformDecoder { recycled }, dispatcher)
        assertEquals(
            AppResult.Failure(AppError.Decode("empty_dimensions")),
            fromRecycled.decode(ByteArray(3), target),
        )
    }

    @Test
    fun cancellationPropagatesWithoutReturningAResult() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val platform = FakePlatformDecoder { Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888) }
        val decoder = AndroidPageDecoder(platform, dispatcher)

        var delivered = false
        val job = launch {
            decoder.decode(ByteArray(4), target)
            delivered = true
        }
        job.cancel()
        advanceUntilIdle()

        assertTrue(job.isCancelled)
        assertFalse(delivered)
        assertEquals(0, platform.calls)
    }

    @Test
    fun realDecoderPathsSampleSyntheticImageOrFailAsDecodeError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val bitmap = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
        val png = java.io.ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        assertTrue(png.isNotEmpty())

        val decoders = listOf(
            AndroidPageDecoder(BitmapFactoryPlatformDecoder(), dispatcher),
            AndroidPageDecoder(ImageDecoderPlatformDecoder(), dispatcher),
        )
        for (decoder in decoders) {
            val result = decoder.decode(png, PageTargetSize(100, 150))
            when (result) {
                is AppResult.Success -> {
                    val page = result.value
                    assertTrue(page.width <= 100 && page.height <= 150)
                    assertTrue(page.width > 0 && page.height > 0)
                    assertTrue(page.byteSize > 0)
                }
                is AppResult.Failure -> assertTrue(result.error is AppError.Decode)
            }
        }
    }
}
