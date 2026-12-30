package com.emaki.data.reader

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.annotation.RequiresApi
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.AnimatedDecodeOutcome
import com.emaki.domain.reader.AnimatedPageDecoder
import com.emaki.domain.reader.AnimatedPageHandle
import com.emaki.domain.reader.AnimatedPageLimits
import com.emaki.domain.reader.GifAnimationInspector
import com.emaki.domain.reader.PageTargetSize
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal interface PlatformAnimatedImage {
    val width: Int
    val height: Int
    val isAnimated: Boolean
    val platformObject: Any
    fun start()
    fun stop()
    fun isPlaying(): Boolean
}

internal interface PlatformAnimationDecoder {
    /** Decodes a GIF into a platform animation; null for invalid or unsupported data. */
    fun decode(bytes: ByteArray): PlatformAnimatedImage?
}

/** API 28+ path: ImageDecoder returns an [AnimatedImageDrawable] for multi-frame GIFs. */
@RequiresApi(Build.VERSION_CODES.P)
internal class ImageDecoderAnimationPlatformDecoder : PlatformAnimationDecoder {
    override fun decode(bytes: ByteArray): PlatformAnimatedImage? {
        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        val drawable = ImageDecoder.decodeDrawable(source) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val animated = drawable as? AnimatedImageDrawable ?: return null
        animated.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        return ImageDecoderPlatformAnimatedImage(animated)
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private class ImageDecoderPlatformAnimatedImage(
    private val drawable: AnimatedImageDrawable,
) : PlatformAnimatedImage {
    override val width: Int get() = drawable.intrinsicWidth
    override val height: Int get() = drawable.intrinsicHeight
    override val isAnimated: Boolean get() = true
    override val platformObject: Any get() = drawable
    override fun start() = drawable.start()
    override fun stop() = drawable.stop()
    override fun isPlaying(): Boolean = drawable.isRunning
}

/**
 * Animated counterpart of [AndroidPageDecoder]. Sniffs multi-frame GIFs with the pure
 * [GifAnimationInspector], enforces [limits] before decoding, plays through the platform
 * `AnimatedImageDrawable` on API 28+, and degrades to [AnimatedDecodeOutcome.FirstFrameOnly]
 * on API 26–27 where no native animation support exists.
 */
class AndroidAnimatedPageDecoder internal constructor(
    private val platformDecoder: PlatformAnimationDecoder?,
    private val limits: AnimatedPageLimits,
    private val decodeDispatcher: CoroutineDispatcher,
) : AnimatedPageDecoder<Drawable> {
    constructor() : this(defaultPlatformDecoder(), AnimatedPageLimits(), Dispatchers.Default)

    override fun isAnimated(bytes: ByteArray): Boolean =
        GifAnimationInspector.inspect(bytes, frameLimit = 2)?.isAnimated == true

    override suspend fun decodeAnimation(
        bytes: ByteArray,
        target: PageTargetSize,
    ): AppResult<AnimatedDecodeOutcome<Drawable>> {
        if (bytes.isEmpty()) return AppResult.Failure(AppError.Decode("empty"))
        val info = GifAnimationInspector.inspect(bytes, frameLimit = limits.frameScanLimit)
            ?: return AppResult.Failure(AppError.Decode("unsupported_or_corrupt"))
        if (!info.isAnimated) return AppResult.Failure(AppError.Decode("not_animated"))
        limits.violation(info)?.let { reason -> return AppResult.Failure(AppError.Decode(reason)) }
        val platform = platformDecoder ?: return AppResult.Success(AnimatedDecodeOutcome.FirstFrameOnly)
        return withContext(decodeDispatcher) {
            currentCoroutineContext().ensureActive()
            try {
                val image = platform.decode(bytes)
                    ?: return@withContext AppResult.Failure(AppError.Decode("unsupported_or_corrupt"))
                currentCoroutineContext().ensureActive()
                if (!image.isAnimated || image.width <= 0 || image.height <= 0) {
                    return@withContext AppResult.Failure(AppError.Decode("unsupported_or_corrupt"))
                }
                val pixels = image.width.toLong() * image.height.toLong()
                if (pixels > limits.maxPixels) {
                    return@withContext AppResult.Failure(AppError.Decode(AnimatedPageLimits.REASON_TOO_MANY_PIXELS))
                }
                val memoryBytes = limits.memoryBytes(image.width, image.height, info.frameCount)
                if (memoryBytes > limits.maxMemoryBytes) {
                    return@withContext AppResult.Failure(AppError.Decode(AnimatedPageLimits.REASON_TOO_LARGE))
                }
                val handle = AnimatedPageHandle(
                    image = image.platformObject as Drawable,
                    width = image.width,
                    height = image.height,
                    frameCount = info.frameCount,
                    byteSize = memoryBytes,
                    controller = object : AnimatedPageHandle.Controller {
                        override fun start() = image.start()
                        override fun stop() = image.stop()
                        override fun release() = image.stop()
                        override fun isPlaying(): Boolean = image.isPlaying()
                    },
                )
                AppResult.Success(AnimatedDecodeOutcome.Animated(handle))
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                AppResult.Failure(AppError.Decode("out_of_memory"))
            } catch (e: Exception) {
                AppResult.Failure(AppError.Decode(e.message ?: e::class.java.simpleName))
            }
        }
    }

    private companion object {
        fun defaultPlatformDecoder(): PlatformAnimationDecoder? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoderAnimationPlatformDecoder()
            } else {
                null
            }
    }
}
