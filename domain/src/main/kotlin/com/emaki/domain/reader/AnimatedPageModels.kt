package com.emaki.domain.reader

import com.emaki.core.common.result.AppResult

/** Basic metadata of a GIF stream parsed by [GifAnimationInspector]. */
data class GifInfo(
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val totalDurationMs: Long,
) {
    val isAnimated: Boolean get() = frameCount > 1
}

/**
 * Pure GIF block parser used to decide whether a page is an animated GIF and to bound its
 * frames/pixels before handing the bytes to the platform decoder. Never allocates pixels and
 * never reads past [frameLimit] image descriptors.
 */
object GifAnimationInspector {
    private const val EXTENSION_INTRODUCER = 0x21
    private const val GRAPHIC_CONTROL_LABEL = 0xF9
    private const val IMAGE_DESCRIPTOR = 0x2C
    private const val TRAILER = 0x3B
    private const val MIN_HEADER_BYTES = 13

    const val DEFAULT_FRAME_SCAN_LIMIT = 2048

    fun isGif(bytes: ByteArray): Boolean {
        if (bytes.size < MIN_HEADER_BYTES) return false
        if (bytes[0] != 'G'.code.toByte() || bytes[1] != 'I'.code.toByte() || bytes[2] != 'F'.code.toByte()) return false
        if (bytes[3] != '8'.code.toByte()) return false
        return (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) && bytes[5] == 'a'.code.toByte()
    }

    /**
     * Inspects the GIF logical screen and block stream. Returns null when the bytes are not a
     * GIF or the logical screen/image descriptors are unreadable; truncated streams report the
     * frames found so far.
     */
    fun inspect(bytes: ByteArray, frameLimit: Int = DEFAULT_FRAME_SCAN_LIMIT): GifInfo? {
        if (!isGif(bytes)) return null
        val width = readU16(bytes, 6)
        val height = readU16(bytes, 8)
        if (width <= 0 || height <= 0) return null
        val limit = frameLimit.coerceAtLeast(1)
        var offset = MIN_HEADER_BYTES
        val packed = bytes[10].toInt() and 0xFF
        if (packed and 0x80 != 0) {
            offset += 3 * (1 shl ((packed and 0x07) + 1))
        }
        var frames = 0
        var totalDurationMs = 0L
        var pendingDelayCs = 0
        while (offset < bytes.size && frames < limit) {
            when (bytes[offset].toInt() and 0xFF) {
                TRAILER -> break
                EXTENSION_INTRODUCER -> {
                    if (offset + 2 > bytes.size) break
                    val label = bytes[offset + 1].toInt() and 0xFF
                    if (label == GRAPHIC_CONTROL_LABEL) {
                        if (offset + 8 > bytes.size) break
                        if ((bytes[offset + 2].toInt() and 0xFF) != 4) break
                        pendingDelayCs = readU16(bytes, offset + 4)
                        offset += 8
                    } else {
                        offset = skipSubBlocks(bytes, offset + 2)
                    }
                }
                IMAGE_DESCRIPTOR -> {
                    if (offset + 10 > bytes.size) break
                    val descriptorPacked = bytes[offset + 9].toInt() and 0xFF
                    offset += 10
                    if (descriptorPacked and 0x80 != 0) {
                        offset += 3 * (1 shl ((descriptorPacked and 0x07) + 1))
                    }
                    // LZW minimum code size byte followed by pixel data sub-blocks.
                    offset = skipSubBlocks(bytes, offset + 1)
                    frames += 1
                    totalDurationMs += pendingDelayCs * 10L
                    pendingDelayCs = 0
                }
                else -> break
            }
        }
        if (frames == 0) return null
        return GifInfo(
            width = width,
            height = height,
            frameCount = frames,
            totalDurationMs = totalDurationMs,
        )
    }

    private fun skipSubBlocks(bytes: ByteArray, start: Int): Int {
        var offset = start
        while (offset < bytes.size) {
            val size = bytes[offset].toInt() and 0xFF
            offset += 1
            if (size == 0) return offset
            offset += size
        }
        return bytes.size
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int {
        if (offset + 1 >= bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }
}

/** Bounds applied to animated pages before decoding and when charging the memory cache. */
data class AnimatedPageLimits(
    val maxFrames: Int = 600,
    val maxPixels: Long = 4096L * 4096L,
    val maxMemoryBytes: Long = 32L * 1024 * 1024,
    /** Frames charged to the page cache at most; long animations stop growing the estimate. */
    val frameChargeCap: Int = 8,
) {
    init {
        require(maxFrames > 0) { "maxFrames must be > 0" }
        require(maxPixels > 0) { "maxPixels must be > 0" }
        require(maxMemoryBytes > 0) { "maxMemoryBytes must be > 0" }
        require(frameChargeCap > 0) { "frameChargeCap must be > 0" }
    }

    /** Frame count to inspect with, so an over-limit stream is counted as `maxFrames + 1`. */
    val frameScanLimit: Int get() = maxFrames + 1

    /** Estimated decoded memory for an animation at intrinsic size. */
    fun memoryBytes(width: Int, height: Int, frameCount: Int): Long {
        val frames = frameCount.coerceAtLeast(1).coerceAtMost(frameChargeCap)
        return width.toLong() * height.toLong() * BYTES_PER_PIXEL * frames
    }

    /** Returns a stable decode-error reason when [info] exceeds the limits, or null when allowed. */
    fun violation(info: GifInfo): String? {
        if (info.frameCount > maxFrames) return REASON_TOO_MANY_FRAMES
        if (info.width.toLong() * info.height.toLong() > maxPixels) return REASON_TOO_MANY_PIXELS
        if (memoryBytes(info.width, info.height, info.frameCount) > maxMemoryBytes) return REASON_TOO_LARGE
        return null
    }

    companion object {
        const val REASON_TOO_MANY_FRAMES = "animation_too_many_frames"
        const val REASON_TOO_MANY_PIXELS = "animation_too_many_pixels"
        const val REASON_TOO_LARGE = "animation_too_large"
        private const val BYTES_PER_PIXEL = 4L
    }
}

/**
 * Playback handle for a decoded animated page. [image] is the platform animation object
 * (Android: `android.graphics.drawable.AnimatedImageDrawable`) that the UI draws; the domain
 * exposes playback control through [Controller] so it stays free of platform types.
 */
class AnimatedPageHandle<A : Any>(
    val image: A,
    val width: Int,
    val height: Int,
    val frameCount: Int,
    /** Estimated decoded memory charged to the page cache for this animation. */
    val byteSize: Long,
    private val controller: Controller = Controller.NO_OP,
) {
    init {
        require(width > 0) { "width must be > 0" }
        require(height > 0) { "height must be > 0" }
        require(frameCount > 0) { "frameCount must be > 0" }
        require(byteSize >= 0) { "byteSize must be >= 0" }
    }

    interface Controller {
        fun start()
        fun stop()
        fun release()
        fun isPlaying(): Boolean

        companion object {
            val NO_OP: Controller = object : Controller {
                override fun start() = Unit
                override fun stop() = Unit
                override fun release() = Unit
                override fun isPlaying(): Boolean = false
            }
        }
    }

    val isPlaying: Boolean get() = controller.isPlaying()

    fun start() = controller.start()

    fun stop() = controller.stop()

    /** Permanently releases playback resources (e.g. when the page leaves the memory cache). */
    fun release() = controller.release()
}

/** Outcome of decoding an animated page for the current platform. */
sealed interface AnimatedDecodeOutcome<out A : Any> {
    data class Animated<A : Any>(val handle: AnimatedPageHandle<A>) : AnimatedDecodeOutcome<A>

    /** The platform cannot play animations (API 26–27): keep the first frame and hint the user. */
    data object FirstFrameOnly : AnimatedDecodeOutcome<Nothing>
}

/** Decodes animated images (multi-frame GIF) into playable handles. */
interface AnimatedPageDecoder<A : Any> {
    /** Cheap sniff: true only when [bytes] look like a multi-frame animated image. */
    fun isAnimated(bytes: ByteArray): Boolean

    suspend fun decodeAnimation(bytes: ByteArray, target: PageTargetSize): AppResult<AnimatedDecodeOutcome<A>>
}

/** Decoded reader page content: a static page or an animated page with a first-frame poster. */
sealed interface ReaderPageContent<out S : Any, out A : Any> {
    val width: Int
    val height: Int
    val byteSize: Long

    data class Static<S : Any>(val page: DecodedPage<S>) : ReaderPageContent<S, Nothing> {
        override val width: Int get() = page.width
        override val height: Int get() = page.height
        override val byteSize: Long get() = page.byteSize
    }

    data class Animated<S : Any, A : Any>(
        val poster: DecodedPage<S>,
        /** Null only when [firstFrameOnly] is true (animation unsupported on this platform). */
        val animation: AnimatedPageHandle<A>?,
        val frameCount: Int,
        val firstFrameOnly: Boolean = false,
    ) : ReaderPageContent<S, A> {
        init {
            require(frameCount > 0) { "frameCount must be > 0" }
            require(firstFrameOnly == (animation == null)) {
                "firstFrameOnly must be true exactly when the animation handle is missing"
            }
        }

        override val width: Int get() = poster.width
        override val height: Int get() = poster.height
        override val byteSize: Long get() = poster.byteSize + (animation?.byteSize ?: 0L)
    }
}
