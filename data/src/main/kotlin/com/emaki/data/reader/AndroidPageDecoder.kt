package com.emaki.data.reader

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.annotation.RequiresApi
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageSampling
import com.emaki.domain.reader.PageTargetSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

internal interface PlatformImageDecoder {
    /** Decodes and samples [bytes] to fit [target]; returns null for invalid or unsupported data. */
    fun decode(bytes: ByteArray, target: PageTargetSize): Bitmap?
}

/** API 28+ path: natively scales to the exact fitted dimensions in one pass. */
@RequiresApi(Build.VERSION_CODES.P)
internal class ImageDecoderPlatformDecoder : PlatformImageDecoder {
    override fun decode(bytes: ByteArray, target: PageTargetSize): Bitmap? {
        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val fit = PageSampling.fitInside(info.size.width, info.size.height, target)
            if (fit.width != info.size.width || fit.height != info.size.height) {
                decoder.setTargetSize(fit.width, fit.height)
            }
        }
    }
}

/** API 26–27 fallback: power-of-two `inSampleSize` bounds the allocation, then exact scale. */
internal class BitmapFactoryPlatformDecoder : PlatformImageDecoder {
    @SuppressLint("UseKtx")
    override fun decode(bytes: ByteArray, target: PageTargetSize): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = PageSampling.sampleSizeFor(bounds.outWidth, bounds.outHeight, target)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        if (decoded.width <= 0 || decoded.height <= 0) {
            decoded.recycle()
            return null
        }
        val fit = PageSampling.fitInside(decoded.width, decoded.height, target)
        if (fit.width == decoded.width && fit.height == decoded.height) return decoded
        val scaled = Bitmap.createScaledBitmap(decoded, fit.width, fit.height, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }
}

/**
 * Android bitmap decoder for reader pages. Decoding always runs on [decodeDispatcher] so the
 * main thread is never blocked; cancellations propagate, while decode failures surface as
 * [AppError.Decode] so the UI can render a placeholder with retry.
 */
class AndroidPageDecoder internal constructor(
    private val platformDecoder: PlatformImageDecoder,
    private val decodeDispatcher: CoroutineDispatcher,
) : PageDecoder<Bitmap> {
    constructor() : this(defaultPlatformDecoder(), Dispatchers.Default)

    override suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<Bitmap>> {
        if (bytes.isEmpty()) return AppResult.Failure(AppError.Decode("empty"))
        return withContext(decodeDispatcher) {
            currentCoroutineContext().ensureActive()
            try {
                val bitmap = platformDecoder.decode(bytes, target)
                    ?: return@withContext AppResult.Failure(AppError.Decode("unsupported_or_corrupt"))
                currentCoroutineContext().ensureActive()
                if (bitmap.width <= 0 || bitmap.height <= 0 || bitmap.isRecycled) {
                    bitmap.recycle()
                    return@withContext AppResult.Failure(AppError.Decode("empty_dimensions"))
                }
                val byteSize = bitmap.allocationByteCount.toLong().takeIf { it > 0 }
                    ?: (bitmap.width.toLong() * bitmap.height.toLong() * BYTES_PER_PIXEL)
                AppResult.Success(
                    DecodedPage(
                        image = bitmap,
                        width = bitmap.width,
                        height = bitmap.height,
                        byteSize = byteSize,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                AppResult.Failure(AppError.Decode("out_of_memory"))
            } catch (e: Exception) {
                AppResult.Failure(AppError.Decode(e.message ?: e::class.java.simpleName))
            }
        }
    }

    override fun release(page: DecodedPage<Bitmap>) {
        if (!page.image.isRecycled) page.image.recycle()
    }

    private companion object {
        const val BYTES_PER_PIXEL = 4L

        fun defaultPlatformDecoder(): PlatformImageDecoder =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoderPlatformDecoder()
            } else {
                BitmapFactoryPlatformDecoder()
            }
    }
}
