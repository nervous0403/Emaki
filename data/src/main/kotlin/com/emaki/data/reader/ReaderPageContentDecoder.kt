package com.emaki.data.reader

import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.AnimatedDecodeOutcome
import com.emaki.domain.reader.AnimatedPageDecoder
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.GifAnimationInspector
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderPageContent

/**
 * Decodes encoded page bytes into static or animated [ReaderPageContent]. Static pages use the
 * existing [PageDecoder] hot path and pay only a GIF magic check; animated GIFs additionally get
 * a playback handle from [animatedDecoder] while keeping the sampled first frame as poster.
 */
class ReaderPageContentDecoder<S : Any, A : Any>(
    private val staticDecoder: PageDecoder<S>,
    private val animatedDecoder: AnimatedPageDecoder<A>? = null,
) : PageDecoder<ReaderPageContent<S, A>> {
    override suspend fun decode(
        bytes: ByteArray,
        target: PageTargetSize,
    ): AppResult<DecodedPage<ReaderPageContent<S, A>>> {
        val poster = when (val result = staticDecoder.decode(bytes, target)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val decoder = animatedDecoder
        if (decoder == null || !decoder.isAnimated(bytes)) {
            return AppResult.Success(
                DecodedPage(
                    image = ReaderPageContent.Static(poster),
                    width = poster.width,
                    height = poster.height,
                    byteSize = poster.byteSize,
                ),
            )
        }
        return when (val outcome = decoder.decodeAnimation(bytes, target)) {
            is AppResult.Failure -> {
                staticDecoder.release(poster)
                outcome
            }
            is AppResult.Success -> {
                val content = when (val value = outcome.value) {
                    is AnimatedDecodeOutcome.Animated -> ReaderPageContent.Animated(
                        poster = poster,
                        animation = value.handle,
                        frameCount = value.handle.frameCount,
                        firstFrameOnly = false,
                    )
                    AnimatedDecodeOutcome.FirstFrameOnly -> ReaderPageContent.Animated(
                        poster = poster,
                        animation = null,
                        frameCount = GifAnimationInspector.inspect(bytes)?.frameCount ?: 1,
                        firstFrameOnly = true,
                    )
                }
                AppResult.Success(
                    DecodedPage(
                        image = content,
                        width = content.width,
                        height = content.height,
                        byteSize = content.byteSize,
                    ),
                )
            }
        }
    }

    override fun release(page: DecodedPage<ReaderPageContent<S, A>>) {
        when (val content = page.image) {
            is ReaderPageContent.Static -> staticDecoder.release(content.page)
            is ReaderPageContent.Animated -> {
                staticDecoder.release(content.poster)
                content.animation?.release()
            }
        }
    }
}
