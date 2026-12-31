package com.emaki.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.reader.AnimatedPageHandle
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.settings.ReadingSettings
import com.emaki.feature.reader.ReaderActions
import com.emaki.feature.reader.ReaderNotice
import com.emaki.feature.reader.ReaderOverlay
import com.emaki.feature.reader.ReaderPageUiState
import com.emaki.feature.reader.ReaderPagesState
import com.emaki.feature.reader.ReaderScreen
import com.emaki.feature.reader.ReaderSpreadPlanner
import com.emaki.feature.reader.ReaderUiState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class ReaderScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun pageArt(pageNumber: Int, width: Int = 720, height: Int = 1080): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(236, 230, 216))
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(42, 37, 32) }
        val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(214, 205, 188) }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(217, 72, 31) }
        val moon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(250, 246, 238) }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(120, 110, 96) }

        val frame = Paint(ink).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        val margin = width * 0.065f
        canvas.drawRect(RectF(margin, margin, width - margin, height - margin), frame)

        canvas.drawRect(margin + 38f, 88f, margin + 300f, 104f, ink)
        canvas.drawRect(margin + 38f, 124f, width - margin - 180f, 132f, soft)
        canvas.drawRoundRect(RectF(width - margin - 86f, 88f, width - margin, 150f), 8f, 8f, accent)

        val panel = RectF(margin + 38f, 190f, width - margin - 38f, height * 0.70f)
        canvas.drawRect(panel, soft)
        canvas.drawCircle(width * 0.68f, height * 0.31f, width * 0.15f, moon)
        val hills = Path().apply {
            moveTo(panel.left, panel.bottom)
            lineTo(panel.left, panel.bottom - height * 0.16f)
            quadTo(width * 0.36f, panel.bottom - height * 0.30f, width * 0.56f, panel.bottom - height * 0.14f)
            quadTo(width * 0.73f, panel.bottom - height * 0.05f, panel.right, panel.bottom - height * 0.22f)
            lineTo(panel.right, panel.bottom)
            close()
        }
        canvas.drawPath(hills, ink)

        val lineTop = height * 0.75f
        for (index in 0 until 5) {
            val y = lineTop + index * 34f
            val right = width - margin - 38f - (if (index % 2 == 1) 150f else 0f)
            canvas.drawRoundRect(RectF(margin + 38f, y, right, y + 12f), 6f, 6f, body)
        }
        val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 37, 32)
            textSize = 46f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText(pageNumber.toString().padStart(2, '0'), width - margin - 38f, height - 62f, number)
        return bitmap
    }

    private fun readerState(
        currentIndex: Int = 11,
        pageCount: Int = 24,
        reading: ReadingSettings = ReadingSettings(),
        pagesState: ReaderPagesState? = null,
        pageState: ReaderPageUiState? = null,
        hudVisible: Boolean = true,
        overlay: ReaderOverlay? = null,
        guideVisible: Boolean = false,
        notice: ReaderNotice? = null,
        bookmarked: Boolean = false,
        spreadEnabled: Boolean = false,
        spreadFallback: Boolean = false,
        secondaryPageIndex: Int? = null,
        secondaryPageState: ReaderPageUiState? = null,
        offlineInfo: ReaderOfflineInfo? = null,
        thumbnails: Map<Int, Bitmap> = emptyMap(),
        autoTurnPaused: Boolean = false,
    ): ReaderUiState {
        val pages = pagesState ?: ReaderPagesState.Ready(
            pages = (0 until pageCount).map { index -> ReaderPage(index = index) },
        )
        val bitmap = pageArt(currentIndex + 1)
        return ReaderUiState(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            pagesState = pages,
            currentIndex = currentIndex,
            pageState = pageState ?: ReaderPageUiState.Ready(
                bitmap = bitmap,
                width = bitmap.width,
                height = bitmap.height,
                origin = PageLoadOrigin.DISK,
            ),
            reading = reading,
            bookmarks = if (bookmarked) {
                listOf(
                    Bookmark(
                        gid = 1L,
                        token = "tok1",
                        title = "月下的图书馆",
                        page = currentIndex + 1,
                        color = BookmarkColor.PRIMARY,
                        createdAt = 1L,
                        updatedAt = 1L,
                    ),
                )
            } else {
                emptyList()
            },
            hudVisible = hudVisible,
            overlay = overlay,
            guideVisible = guideVisible,
            notice = notice,
            spreadEnabled = spreadEnabled,
            spreadFallback = spreadFallback,
            secondaryPageIndex = secondaryPageIndex,
            secondaryPageState = secondaryPageState,
            offlineInfo = offlineInfo,
            thumbnails = thumbnails,
            autoTurnPaused = autoTurnPaused,
        )
    }

    private fun spreadPageReady(pageNumber: Int): ReaderPageUiState {
        val bitmap = pageArt(pageNumber)
        return ReaderPageUiState.Ready(
            bitmap = bitmap,
            width = bitmap.width,
            height = bitmap.height,
            origin = PageLoadOrigin.DISK,
        )
    }

    private fun spreadState(
        currentIndex: Int = 11,
        pageCount: Int = 24,
        pageState: ReaderPageUiState? = null,
        secondaryPageState: ReaderPageUiState? = spreadPageReady(currentIndex + 2),
        hudVisible: Boolean = true,
        overlay: ReaderOverlay? = null,
        guideVisible: Boolean = false,
        notice: ReaderNotice? = null,
        reading: ReadingSettings = ReadingSettings(),
        thumbnails: Map<Int, Bitmap> = emptyMap(),
        autoTurnPaused: Boolean = false,
    ): ReaderUiState {
        val secondaryIndex = ReaderSpreadPlanner.spreadForPage(currentIndex, pageCount)?.pages?.getOrNull(1)
        return readerState(
            currentIndex = currentIndex,
            pageCount = pageCount,
            reading = reading,
            pageState = pageState,
            hudVisible = hudVisible,
            overlay = overlay,
            guideVisible = guideVisible,
            notice = notice,
            spreadEnabled = true,
            secondaryPageIndex = secondaryIndex,
            secondaryPageState = if (secondaryIndex != null) secondaryPageState else null,
            thumbnails = thumbnails,
            autoTurnPaused = autoTurnPaused,
        )
    }


    private fun animatedHandle(color: Int = Color.rgb(217, 72, 31)): AnimatedPageHandle<Drawable> =
        AnimatedPageHandle(
            image = object : Drawable() {
                private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
                private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = Color.rgb(250, 246, 238)
                    style = Paint.Style.STROKE
                    strokeWidth = 8f
                }

                override fun draw(canvas: Canvas) {
                    val bounds = bounds
                    canvas.drawRect(bounds, fill)
                    canvas.drawRect(
                        bounds.left + 18f,
                        bounds.top + 18f,
                        bounds.right - 18f,
                        bounds.bottom - 18f,
                        frame,
                    )
                    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.rgb(250, 246, 238) }
                    canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), bounds.width() * 0.16f, dot)
                }

                override fun setAlpha(alpha: Int) = Unit

                override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit

                @Deprecated("Deprecated in Java")
                override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
            },
            width = 720,
            height = 1080,
            frameCount = 8,
            byteSize = 512_000L,
        )

    private fun animatedPageReady(
        pageNumber: Int,
        color: Int = Color.rgb(217, 72, 31),
    ): ReaderPageUiState.Ready {
        val bitmap = pageArt(pageNumber)
        return ReaderPageUiState.Ready(
            bitmap = bitmap,
            width = bitmap.width,
            height = bitmap.height,
            origin = PageLoadOrigin.DISK,
            animation = animatedHandle(color),
        )
    }

    private fun firstFrameOnlyPageReady(pageNumber: Int): ReaderPageUiState.Ready {
        val bitmap = pageArt(pageNumber)
        return ReaderPageUiState.Ready(
            bitmap = bitmap,
            width = bitmap.width,
            height = bitmap.height,
            origin = PageLoadOrigin.DISK,
            animation = null,
            firstFrameOnly = true,
        )
    }

    private fun capture(fileName: String, state: ReaderUiState) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                ReaderScreen(state = state, actions = ReaderActions())
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactHud() = capture("reader_compact_hud.png", readerState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactHudHidden() = capture(
        "reader_compact_hud_hidden.png",
        readerState(hudVisible = false),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactOfflinePartial() = capture(
        "reader_compact_offline_partial.png",
        readerState(
            currentIndex = 0,
            offlineInfo = ReaderOfflineInfo(availablePages = 8, totalPages = 24),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactSettingsSheet() = capture(
        "reader_compact_settings_sheet.png",
        readerState(overlay = ReaderOverlay.SETTINGS),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactToc() = capture(
        "reader_compact_toc.png",
        readerState(overlay = ReaderOverlay.JUMP),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBrightness() = capture(
        "reader_compact_brightness.png",
        readerState(overlay = ReaderOverlay.BRIGHTNESS),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPageMenu() = capture(
        "reader_compact_page_menu.png",
        readerState(overlay = ReaderOverlay.PAGE_MENU),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactGuide() = capture(
        "reader_compact_guide.png",
        readerState(guideVisible = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactLoading() = capture(
        "reader_compact_loading.png",
        readerState(pagesState = ReaderPagesState.Loading),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactListError() = capture(
        "reader_compact_list_error.png",
        readerState(pagesState = ReaderPagesState.Error(AppError.Offline)),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactEmpty() = capture(
        "reader_compact_empty.png",
        readerState(pagesState = ReaderPagesState.Empty),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPageError() = capture(
        "reader_compact_page_error.png",
        readerState(pageState = ReaderPageUiState.Error(AppError.Decode("bad"))),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactLastPage() = capture(
        "reader_compact_last_page.png",
        readerState(currentIndex = 23, pageCount = 24),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBookmarkedNotice() = capture(
        "reader_compact_bookmarked_notice.png",
        readerState(notice = ReaderNotice.Bookmarked, bookmarked = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadHud() = capture(
        "reader_expanded_spread_hud.png",
        spreadState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadHudHidden() = capture(
        "reader_expanded_spread_hud_hidden.png",
        spreadState(hudVisible = false),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadCover() = capture(
        "reader_expanded_spread_cover.png",
        spreadState(currentIndex = 0),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadLastSingle() = capture(
        "reader_expanded_spread_last_single.png",
        spreadState(currentIndex = 23, pageCount = 24),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadLoading() = capture(
        "reader_expanded_spread_loading.png",
        spreadState(
            pageState = ReaderPageUiState.Loading,
            secondaryPageState = ReaderPageUiState.Loading,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadPageError() = capture(
        "reader_expanded_spread_page_error.png",
        spreadState(
            pageState = ReaderPageUiState.Error(AppError.Decode("bad")),
            secondaryPageState = spreadPageReady(13),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadSettingsSheet() = capture(
        "reader_expanded_spread_settings_sheet.png",
        spreadState(overlay = ReaderOverlay.SETTINGS),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadGuide() = capture(
        "reader_expanded_spread_guide.png",
        spreadState(guideVisible = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAnimatedPage() = capture(
        "reader_compact_animated_toggle.png",
        readerState(
            currentIndex = 0,
            pageState = animatedPageReady(1),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAnimationFirstFrameOnly() = capture(
        "reader_compact_animation_first_frame_only.png",
        readerState(
            currentIndex = 0,
            pageState = firstFrameOnlyPageReady(1),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadAnimation() = capture(
        "reader_expanded_spread_animation.png",
        spreadState(
            currentIndex = 11,
            pageState = animatedPageReady(12, Color.rgb(217, 72, 31)),
            secondaryPageState = animatedPageReady(13, Color.rgb(42, 37, 32)),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-mdpi")
    fun expandedSpreadThumbnailsAndAutoTurn() = capture(
        "reader_expanded_spread_thumbnails.png",
        spreadState(
            currentIndex = 11,
            reading = ReadingSettings(autoTurnEnabled = true),
            // Strip around spread 6: spreads 4..8 draw the thumbnails of their start pages.
            thumbnails = listOf(7, 9, 11, 13, 15).associateWith { index ->
                pageArt(index + 1, width = 96, height = 136)
            },
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAutoTurnPaused() = capture(
        "reader_compact_auto_turn_paused.png",
        readerState(
            reading = ReadingSettings(autoTurnEnabled = true),
            autoTurnPaused = true,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w844dp-h390dp-xhdpi")
    fun landscapePhoneSpread() = capture(
        "reader_landscape_phone_spread.png",
        spreadState(currentIndex = 11).copy(spreadThumbsVisible = false),
    )
}
