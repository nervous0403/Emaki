package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GalleryComment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun contentShowsAllReadOnlySectionsAndInvokesCallbacks() {
        val counters = mutableMapOf<String, Int>()
        fun count(name: String): () -> Unit = { counters[name] = (counters[name] ?: 0) + 1 }
        val detail = FakeGalleryData.detail(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            isFavorited = true,
            favoriteName = "Favorites 0",
        )
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(detail),
            ),
            actions = GalleryDetailActions(
                onBack = count("back"),
                onRefresh = count("refresh"),
                onRetry = count("retry"),
                onRead = count("read"),
                onDownload = count("download"),
                onFavorite = count("favorite"),
                onRate = count("rate"),
                onMore = count("more"),
                onOpenPreview = count("preview"),
                onOpenComments = count("comments"),
                onOpenTorrents = count("torrents"),
                onOpenArchive = count("archive"),
                onBookmark = count("bookmark"),
                onBlockUploader = count("block"),
            ),
        )

        assertEquals(1, composeRule.onAllNodesWithText("月下的图书馆").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("GALLERY · DETAIL").assertExists()
        composeRule.onNodeWithText("DOUJINSHI").assertExists()
        assertEquals(2, composeRule.onAllNodesWithText("@uploader1").fetchSemanticsNodes().size)
        assertTrue(composeRule.onAllNodesWithText("2026-12-21 22:10").fetchSemanticsNodes().size >= 2)
        composeRule.onNodeWithText("4.60").assertExists()
        composeRule.onNodeWithText("(128)").assertExists()
        composeRule.onNodeWithTag("detail_favorite").assertTextContains("已收藏")
        composeRule.onNodeWithText("标签 Tags · 4").assertExists()
        composeRule.onNodeWithTag("detail_tag_glasses").assertExists()
        composeRule.onNodeWithTag("detail_tag_halo").assertExists()
        composeRule.onNodeWithTag("detail_tag_chinese").assertExists()
        composeRule.onNodeWithTag("detail_tag_full color").assertExists()
        composeRule.onNodeWithTag("detail_preview_1").assertExists()
        composeRule.onNodeWithTag("detail_preview_4").assertExists()
        composeRule.onNodeWithText("全部 8 页").assertExists()
        composeRule.onNodeWithTag("detail_share").assertDoesNotExist()
        composeRule.onNodeWithText("评论 · 2").assertExists()
        composeRule.onNodeWithText("评论内容 1").assertExists()
        composeRule.onNodeWithText("全部评论").assertExists()
        val tagsHeader = composeRule.onNodeWithTag("detail_tags_header").fetchSemanticsNode().boundsInRoot
        val commentsHeader = composeRule.onNodeWithTag("detail_comments_header").fetchSemanticsNode().boundsInRoot
        val previewGrid = composeRule.onNodeWithTag("detail_preview_grid").fetchSemanticsNode().boundsInRoot
        assertTrue("comments should sit right below tags", commentsHeader.top >= tagsHeader.bottom - 1f)
        assertTrue("previews should sit below comments", previewGrid.top >= commentsHeader.bottom - 1f)
        composeRule.onNodeWithTag("detail_info_card").assertExists()
        composeRule.onNodeWithText("24 页").assertExists()
        composeRule.onNodeWithText("38.2 MB").assertExists()
        composeRule.onNodeWithText("同人志").assertExists()
        composeRule.onNodeWithText("1,204").assertExists()
        composeRule.onNodeWithTag("detail_uploader_card").assertExists()
        composeRule.onNodeWithTag("detail_more_actions").assertExists()
        composeRule.onNodeWithText("Torrent 种子").assertExists()
        composeRule.onNodeWithText("归档下载").assertExists()
        composeRule.onNodeWithText("加入书签").assertExists()
        composeRule.onNodeWithText("屏蔽上传者").assertExists()

        clickAndAssert("detail_back", "back", counters, scroll = false)
        clickAndAssert("detail_more", "more", counters, scroll = false)
        clickAndAssert("detail_read", "read", counters)
        clickAndAssert("detail_download", "download", counters)
        clickAndAssert("detail_favorite", "favorite", counters)
        clickAndAssert("detail_rate", "rate", counters)
        clickAndAssert("detail_all_preview", "preview", counters)
        clickAndAssert("detail_all_comments", "comments", counters)
        clickAndAssert("detail_torrents", "torrents", counters)
        clickAndAssert("detail_archive", "archive", counters)
        clickAndAssert("detail_bookmark", "bookmark", counters)
        clickAndAssert("detail_block_uploader", "block", counters)
    }

    @Test
    fun wideLayoutShowsMainAndSideCardsTogether() {
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(FakeGalleryData.detail()),
            ),
            wide = true,
            compact = false,
        )

        composeRule.onNodeWithTag("detail_tag_cloud").assertExists()
        composeRule.onNodeWithTag("detail_preview_grid").assertExists()
        composeRule.onNodeWithTag("detail_info_card").assertExists()
        composeRule.onNodeWithTag("detail_uploader_card").assertExists()
        composeRule.onNodeWithTag("detail_more_actions").assertExists()
    }

    @Test
    fun titleLivesInTopBarRightOfBackButton() {
        val detail = FakeGalleryData.detail(title = "月下的图书馆")
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(detail),
            ),
        )

        assertEquals(1, composeRule.onAllNodesWithText("月下的图书馆").fetchSemanticsNodes().size)
        val title = composeRule.onNodeWithText("月下的图书馆").fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithTag("detail_back").fetchSemanticsNode().boundsInRoot
        assertTrue("title should sit right of the back button", title.left >= back.right - 1f)
        assertTrue("title should stay on the navigation row", title.top < back.bottom)
    }

    @Test
    fun coverFollowsSourceRatioAtLargerSize() {
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(FakeGalleryData.detail()),
            ),
        )

        val cover = composeRule.onNodeWithTag("detail_cover").fetchSemanticsNode().boundsInRoot
        val minWidth = with(composeRule.density) { 150.dp.toPx() }
        assertTrue("cover should be larger than the legacy 118dp box", cover.width >= minWidth)
        assertEquals(4f / 3f, cover.height / cover.width, 0.05f)
    }

    @Test
    fun heroPlacesMetaTagsInlineRightOfUploader() {
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(FakeGalleryData.detail(isFavorited = true)),
            ),
        )

        val stamp = composeRule.onNodeWithTag("detail_category_stamp").fetchSemanticsNode().boundsInRoot
        val uploader = composeRule.onNodeWithTag("detail_uploader_name").fetchSemanticsNode().boundsInRoot
        val posted = composeRule.onNodeWithTag("detail_posted_at").fetchSemanticsNode().boundsInRoot
        val metaDots = composeRule.onNodeWithTag("detail_meta_dots").fetchSemanticsNode().boundsInRoot
        val read = composeRule.onNodeWithTag("detail_read").fetchSemanticsNode().boundsInRoot
        assertTrue("category stamp should sit before uploader", stamp.right <= uploader.left + 1f)
        val stampCenterY = (stamp.top + stamp.bottom) / 2f
        val uploaderCenterY = (uploader.top + uploader.bottom) / 2f
        assertEquals("category stamp and uploader should share one line", stampCenterY, uploaderCenterY, 2f)
        with(composeRule.density) {
            assertTrue("meta tags should sit right of uploader with a visible gap", metaDots.left >= uploader.right + 8.dp.toPx())
            assertTrue("meta tag line should keep a stable height", metaDots.height >= 18.dp.toPx())
        }
        val metaCenterY = (metaDots.top + metaDots.bottom) / 2f
        assertEquals("meta tags should share the uploader line", uploaderCenterY, metaCenterY, 2f)
        assertTrue("posted time should sit below the uploader/meta line", posted.top >= uploader.bottom + 2f)
        assertTrue("posted time should sit below the meta tags", posted.top >= metaDots.bottom - 1f)
        assertTrue("posted time should stay above the action bar", posted.bottom <= read.top + 1f)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w260dp-h844dp-xhdpi")
    fun heroDropsAllMetaTagsToOwnLineWhenTheyCannotFitBesideUploader() {
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(
                    FakeGalleryData.detail(
                        isFavorited = true,
                        language = "language".repeat(40),
                    ),
                ),
            ),
        )

        val uploader = composeRule.onNodeWithTag("detail_uploader_name").fetchSemanticsNode().boundsInRoot
        val metaDots = composeRule.onNodeWithTag("detail_meta_dots").fetchSemanticsNode().boundsInRoot
        val metaLine = composeRule.onNodeWithTag("detail_uploader_meta_line").fetchSemanticsNode().boundsInRoot
        with(composeRule.density) {
            assertTrue(
                "meta tags should drop below uploader: uploader=$uploader metaDots=$metaDots metaLine=$metaLine",
                metaDots.top >= uploader.bottom + 4.dp.toPx(),
            )
        }
        assertEquals("meta tags should start a fresh line at the content start", metaLine.left, metaDots.left, 2f)
    }

    @Test
    fun draggingOnCoverTiltsWithoutScrollingPage() {
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(FakeGalleryData.detail()),
            ),
        )

        val before = composeRule.onNodeWithTag("detail_cover").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("detail_cover").performTouchInput {
            down(center)
            moveBy(Offset(0f, -160f))
            up()
        }
        composeRule.waitForIdle()
        val after = composeRule.onNodeWithTag("detail_cover").fetchSemanticsNode().boundsInRoot
        assertEquals("dragging the cover should not scroll the detail page", before.top, after.top, 1f)
    }

    @Test
    fun uploaderAndTagClicksTriggerSearchCallbacks() {
        var uploaderClicks = 0
        val tagSearches = mutableListOf<String>()
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(FakeGalleryData.detail()),
            ),
            actions = GalleryDetailActions(
                onOpenUploaderSearch = { uploaderClicks += 1 },
                onOpenTagSearch = { tagSearches += it },
            ),
        )

        composeRule.onNodeWithTag("detail_uploader_name").performClick()
        composeRule.onNodeWithTag("detail_uploader_card_link").performScrollTo().performClick()
        assertEquals(2, uploaderClicks)

        composeRule.onNodeWithTag("detail_tag_glasses").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail_tag_full color").performScrollTo().performClick()
        assertEquals(listOf("female:glasses", "\"full color\""), tagSearches)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h1750dp-xhdpi")
    fun previewGridShowsTwentyTilesInFiveColumnsAndFourRows() {
        val detail = FakeGalleryData.detail(
            previewPages = 30,
            preview = FakeGalleryData.preview(gid = 1L, pages = 30, itemsIncluded = 27),
        )
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(detail),
            ),
        )

        for (page in 1..20) {
            composeRule.onNodeWithTag("detail_preview_$page").assertExists()
        }
        composeRule.onNodeWithTag("detail_preview_21").assertDoesNotExist()
        val first = composeRule.onNodeWithTag("detail_preview_1").fetchSemanticsNode().boundsInRoot
        val fifthColumn = composeRule.onNodeWithTag("detail_preview_5").fetchSemanticsNode().boundsInRoot
        val secondRowFirst = composeRule.onNodeWithTag("detail_preview_6").fetchSemanticsNode().boundsInRoot
        val thirdRowFirst = composeRule.onNodeWithTag("detail_preview_11").fetchSemanticsNode().boundsInRoot
        val fourthRowFirst = composeRule.onNodeWithTag("detail_preview_16").fetchSemanticsNode().boundsInRoot
        val last = composeRule.onNodeWithTag("detail_preview_20").fetchSemanticsNode().boundsInRoot
        val expectedWidth = with(composeRule.density) { ((350.dp - 24.dp) / 5).toPx() }
        assertEquals(expectedWidth, first.width, with(composeRule.density) { 2.dp.toPx() })
        assertEquals(1800f / 1280f, first.height / first.width, 0.05f)
        assertEquals("row 2 should start in the first column", first.left, secondRowFirst.left, 2f)
        assertEquals("row 3 should start in the first column", first.left, thirdRowFirst.left, 2f)
        assertEquals("row 4 should start in the first column", first.left, fourthRowFirst.left, 2f)
        assertTrue("row 2 should sit below row 1", secondRowFirst.top >= first.bottom - 1f)
        assertTrue("row 3 should sit below row 2", thirdRowFirst.top >= secondRowFirst.bottom - 1f)
        assertTrue("row 4 should sit below row 3", fourthRowFirst.top >= thirdRowFirst.bottom - 1f)
        assertTrue("fifth tile should sit in a later column", fifthColumn.left > first.left)
        assertEquals("fourth row should end in the fifth column", fifthColumn.left, last.left, 2f)
        assertEquals("last tile should share the fourth row", fourthRowFirst.top, last.top, 2f)
    }

    @Test
    fun widePreviewGridShowsTwentyTilesInFiveColumns() {
        val detail = FakeGalleryData.detail(
            previewPages = 24,
            preview = FakeGalleryData.preview(gid = 1L, pages = 24, itemsIncluded = 22),
        )
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(detail),
            ),
            wide = true,
            compact = false,
        )

        for (page in 1..20) {
            composeRule.onNodeWithTag("detail_preview_$page").assertExists()
        }
        composeRule.onNodeWithTag("detail_preview_21").assertDoesNotExist()
        val first = composeRule.onNodeWithTag("detail_preview_1").fetchSemanticsNode().boundsInRoot
        val fifth = composeRule.onNodeWithTag("detail_preview_5").fetchSemanticsNode().boundsInRoot
        val secondRowFirst = composeRule.onNodeWithTag("detail_preview_6").fetchSemanticsNode().boundsInRoot
        assertEquals("row 2 should start in the first column", first.left, secondRowFirst.left, 2f)
        assertTrue("fifth tile should sit in a later column", fifth.left > first.left)
        assertTrue("row 2 should sit below row 1", secondRowFirst.top >= first.bottom - 1f)
    }

    @Test
    fun loadingShowsSkeletonOnly() {
        setScreen(
            state = GalleryDetailUiState(gid = 1L, token = "tok1", status = GalleryDetailStatus.Loading),
        )

        composeRule.onNodeWithTag("detail_skeleton").assertExists()
        composeRule.onNodeWithTag("detail_cover").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_error").assertDoesNotExist()
    }

    @Test
    fun unavailableErrorShowsDedicatedTitleMessageAndRetry() {
        var retries = 0
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Error(
                    AppError.Parse(pageType = "gallery", missingFields = listOf("gallery_unavailable")),
                ),
            ),
            actions = GalleryDetailActions(onRetry = { retries += 1 }),
        )

        composeRule.onNodeWithText("画廊不可用").assertExists()
        composeRule.onNodeWithText("画廊已被删除或暂时不可用，请稍后重试。").assertExists()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun cachedHintAndRefreshErrorBannerAreShownWithRetry() {
        var refreshes = 0
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(FakeGalleryData.detail(), isCached = true),
                refreshError = AppError.Timeout,
            ),
            actions = GalleryDetailActions(onRefresh = { refreshes += 1 }),
        )

        composeRule.onNodeWithTag("detail_cached_hint").assertExists()
        composeRule.onNodeWithTag("gallery_refresh_error").assertExists()
        composeRule.onNodeWithText("刷新失败：请求超时，请稍后重试。").assertExists()
        composeRule.onNodeWithTag("gallery_refresh_retry").performClick()
        assertEquals(1, refreshes)
    }

    @Test
    fun favoriteButtonReflectsUnfavoritedState() {
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(FakeGalleryData.detail(isFavorited = false)),
            ),
        )

        composeRule.onNodeWithTag("detail_favorite").assertTextContains("收藏")
        composeRule.onAllNodesWithText("已收藏").fetchSemanticsNodes().let { nodes ->
            assertEquals(0, nodes.size)
        }
    }

    @Test
    fun commentPreviewRendersHtmlLinksAndImages() {
        val rich = GalleryComment(
            id = 7L,
            user = "chen201918",
            postedAt = "2026-12-21 22:10",
            contentHtml = """评论 <a href="https://example.com/g/1">链接</a><br/><img src="https://img.example/x.png">""",
            contentText = "评论 链接",
        )
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(
                    FakeGalleryData.detail(comments = listOf(rich)),
                ),
            ),
        )

        composeRule.onNodeWithText("评论 链接").assertExists()
        composeRule.onNodeWithTag("comment_image_1", useUnmergedTree = true).assertExists()
    }

    @Test
    fun commentPreviewGalleryLinkOpensInApp() {
        var opened: Pair<Long, String>? = null
        val rich = GalleryComment(
            id = 8L,
            user = "reader",
            postedAt = "2026-12-21 22:10",
            contentHtml = """<a href="https://exhentai.org/g/4431347/3a4209cd7e/">详情页</a>""",
            contentText = "详情页",
        )
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(
                    FakeGalleryData.detail(comments = listOf(rich)),
                ),
            ),
            actions = GalleryDetailActions(
                onOpenGalleryLink = { gid, token -> opened = gid to token },
            ),
        )

        composeRule.onNodeWithText("详情页").performClick()
        composeRule.waitForIdle()
        assertEquals(4431347L to "3a4209cd7e", opened)
    }

    @Test
    fun sectionsWithMissingDataAreOmitted() {
        val sparse = FakeGalleryData.detail(
            title = "稀疏画廊",
            titleJpn = null,
            uploader = null,
            postedAt = null,
            language = null,
            fileSize = null,
            pageCount = null,
            favoriteCount = null,
            rating = null,
            ratingCount = null,
            tags = emptyList(),
            previewPages = null,
            preview = null,
            comments = emptyList(),
        )
        setScreen(
            state = GalleryDetailUiState(
                gid = 1L,
                token = "tok1",
                status = GalleryDetailStatus.Content(sparse),
            ),
        )

        assertEquals(1, composeRule.onAllNodesWithText("稀疏画廊").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("detail_tags_header").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_preview_grid").assertDoesNotExist()
        composeRule.onNodeWithText("暂无评论").assertExists()
        composeRule.onNodeWithTag("detail_uploader_card").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_block_uploader").assertDoesNotExist()
        composeRule.onNodeWithText("收藏数").assertDoesNotExist()
    }

    private fun clickAndAssert(
        tag: String,
        key: String,
        counters: Map<String, Int>,
        scroll: Boolean = true,
    ) {
        val node = composeRule.onNodeWithTag(tag)
        if (scroll) {
            node.performScrollTo().performClick()
        } else {
            node.performClick()
        }
        composeRule.waitForIdle()
        assertEquals(1, counters[key])
    }

    private fun setScreen(
        state: GalleryDetailUiState,
        actions: GalleryDetailActions = GalleryDetailActions(),
        wide: Boolean = false,
        compact: Boolean = true,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailScreen(
                    state = state,
                    fallbackTitle = "",
                    wide = wide,
                    compact = compact,
                    actions = actions,
                )
            }
        }
    }
}
