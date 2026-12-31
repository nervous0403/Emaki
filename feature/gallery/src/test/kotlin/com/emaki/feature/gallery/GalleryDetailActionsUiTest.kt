package com.emaki.feature.gallery

import android.app.Application
import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeArchiveDownloadController
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeUploaderBlockRepository
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.download.DownloadEnqueueResult
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.gallery.ArchiveInfo
import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.ArchiveOptionKind
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryRating
import com.emaki.domain.gallery.GalleryTorrent
import com.emaki.domain.library.FavoriteFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryDetailActionsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bookmarkTogglesLabelAndMessageWithLocalRepository() {
        val bookmarks = FakeBookmarksRepository()
        setRoute(repo = detailRepo(), bookmarksRepo = bookmarks)
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_bookmark").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitForText("已加入书签")
        composeRule.onNodeWithTag("detail_bookmark").assertTextContains("移除书签")
        assertEquals(1, bookmarks.saved.size)

        composeRule.onNodeWithTag("detail_bookmark").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitForText("已移除书签")
        composeRule.onNodeWithTag("detail_bookmark").assertTextContains("加入书签")
        assertTrue(bookmarks.saved.isEmpty())
    }

    @Test
    fun favoriteRequiresLoginThenAddsToDefaultFolder() {
        val favorites = FakeFavoritesRepository()
        val account = FakeAccountRepository(signedIn = false)
        var loginRequests = 0
        setRoute(
            repo = detailRepo(),
            favoritesRepo = favorites,
            accountRepo = account,
            callbacks = GalleryDetailCallbacks(onLoginRequired = { loginRequests += 1 }),
        )
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_favorite").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("需要登录").assertExists()
        composeRule.onNodeWithTag("login_go").performClick()
        composeRule.waitForIdle()
        assertEquals(1, loginRequests)
        composeRule.onNodeWithText("需要登录").assertDoesNotExist()
        composeRule.onNodeWithText("画廊 01").assertExists()

        account.signedIn = true
        composeRule.onNodeWithTag("detail_favorite").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择收藏夹").assertExists()
        composeRule.onNodeWithTag("favorite_quick_default").performClick()
        composeRule.waitUntil(TIMEOUT) { favorites.addRequests.size == 1 }
        assertEquals(0, favorites.addRequests.single().folderIndex)
        waitForText("已收藏到「收藏夹 0」")
        composeRule.onNodeWithTag("detail_favorite").assertTextContains("已收藏")
    }

    @Test
    fun longPressFavoriteConfirmsAndRemovesFavorite() {
        val favorites = FakeFavoritesRepository()
        setRoute(
            repo = detailRepo(
                FakeGalleryData.detail(
                    isFavorited = true,
                    favoriteName = "收藏夹 0",
                    favoriteCount = 1_204,
                ),
            ),
            favoritesRepo = favorites,
        )
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_favorite").performScrollTo().assertTextContains("已收藏")
        composeRule.onNodeWithTag("detail_favorite").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消收藏？").assertExists()
        composeRule.onNodeWithTag("unfavorite_dialog").assertExists()

        composeRule.onNodeWithTag("unfavorite_confirm").performClick()
        composeRule.waitUntil(TIMEOUT) { favorites.removeRequests.size == 1 }
        assertEquals(1L, favorites.removeRequests.single().gid)
        assertEquals("tok1", favorites.removeRequests.single().token)
        waitForText("已取消收藏")
        composeRule.onNodeWithTag("detail_favorite").assertTextContains("收藏")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h480dp-xhdpi")
    fun favoriteDialogShowsLocalFoldersFirstAndKeepsCancelButtonIntact() {
        val favorites = FakeFavoritesRepository().apply {
            folders.value = listOf(
                FavoriteFolder(index = -1, name = "本地收藏夹", count = 2, isLocal = true),
                FavoriteFolder(index = 0, name = "网络收藏夹", count = 1),
            )
        }
        setRoute(repo = detailRepo(), favoritesRepo = favorites)
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_favorite").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择收藏夹").assertExists()

        val localBounds = composeRule.onNodeWithTag("favorite_folder_-1").fetchSemanticsNode().boundsInRoot
        val onlineBounds = composeRule.onNodeWithTag("favorite_folder_0").fetchSemanticsNode().boundsInRoot
        assertTrue("local folder should render before online folders", localBounds.top < onlineBounds.top)

        val cancelBounds = composeRule.onNodeWithTag("overlay_cancel").fetchSemanticsNode().boundsInRoot
        val density = composeRule.onNodeWithTag("overlay_cancel").fetchSemanticsNode().layoutInfo.density.density
        assertTrue(
            "cancel button height should stay usable, was ${cancelBounds.height}",
            cancelBounds.height >= 40f * density,
        )
        composeRule.onNodeWithTag("overlay_cancel").assertIsDisplayed()

        composeRule.onNodeWithTag("favorite_folder_-1").performClick()
        composeRule.waitUntil(TIMEOUT) { favorites.addLocalRequests.size == 1 }
        assertEquals(-1, favorites.addLocalRequests.single().folderIndex)
        assertTrue(favorites.addRequests.isEmpty())
        waitForText("已收藏到「本地收藏夹」")
        composeRule.onNodeWithTag("detail_favorite").assertTextContains("已收藏")
    }

    @Test
    fun duplicateDownloadShowsBannerAndJumpAction() {
        val downloads = FakeDownloadRepository().apply {
            onEnqueue = { AppResult.Success(DownloadEnqueueResult(taskId = 77L, alreadyQueued = true)) }
        }
        var openDownloads = 0
        setRoute(
            repo = detailRepo(),
            downloadRepo = downloads,
            callbacks = GalleryDetailCallbacks(onOpenDownloads = { openDownloads += 1 }),
        )
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_download").performScrollTo().performClick()
        waitForText("该画廊已在下载队列中")
        composeRule.onNodeWithTag("detail_message_action").performClick()
        assertEquals(1, openDownloads)

        composeRule.onNodeWithTag("detail_message_dismiss").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("该画廊已在下载队列中").assertDoesNotExist()
    }

    @Test
    fun ratingDialogSubmitsStarsAndRefreshesDetailNumbers() {
        val repo = detailRepo().apply {
            onRate = { _, _, _ -> AppResult.Success(GalleryRating(rating = 4.95, ratingCount = 300)) }
        }
        setRoute(repo = repo)
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_rate").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("评分").assertExists()
        composeRule.onNodeWithTag("rating_star_3").performClick()
        composeRule.onNodeWithText("已选择 3 星").assertExists()
        composeRule.onNodeWithTag("rating_submit").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.rateRequests.size == 1 }

        assertEquals(Triple(1L, "tok1", 6), repo.rateRequests.single())
        waitForText("评分已提交")
        waitForText("4.95")
        composeRule.onNodeWithText("(300)").assertExists()
    }

    @Test
    fun shareIsMergedIntoMoreAndCopiesLink() {
        setRoute(repo = detailRepo())
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_share").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_share_system").assertExists()
        composeRule.onNodeWithTag("more_share_copy").performClick()
        waitForText("链接已复制")
        val clipboard = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(ClipboardManager::class.java)
        assertEquals(
            "https://e-hentai.org/g/1/tok1/",
            clipboard.primaryClip?.getItemAt(0)?.text.toString(),
        )

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_browser").assertExists()
        composeRule.onNodeWithText("全屏封面").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cover_viewer").assertExists()
        composeRule.onNodeWithTag("cover_viewer_image").assertExists()
        composeRule.onNodeWithTag("cover_viewer_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cover_viewer").assertDoesNotExist()
        composeRule.onNodeWithText("画廊 01").assertExists()

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_browser").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_browser").assertDoesNotExist()
    }

    @Test
    fun moreCopiesEnglishAndJapaneseTitles() {
        val detail = FakeGalleryData.detail(
            title = "Moon Library",
            titleJpn = "月下の図書館",
        )
        setRoute(repo = detailRepo(detail))
        waitForText("Moon Library")
        val clipboard = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(ClipboardManager::class.java)

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_copy_english_title").performClick()
        waitForText("英文标题已复制")
        assertEquals("Moon Library", clipboard.primaryClip?.getItemAt(0)?.text.toString())

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_copy_japanese_title").performClick()
        waitForText("日文标题已复制")
        assertEquals("月下の図書館", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test
    fun moreHidesJapaneseTitleCopyWhenMissing() {
        setRoute(repo = detailRepo(FakeGalleryData.detail(titleJpn = null)))
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_copy_english_title").assertExists()
        composeRule.onNodeWithTag("more_copy_japanese_title").assertDoesNotExist()
    }

    @Test
    fun blockUploaderRequiresConfirmationAndNotifiesListRefresh() {
        val blockRepo = FakeUploaderBlockRepository()
        var blockedCallbacks = 0
        setRoute(
            repo = detailRepo(),
            blockRepo = blockRepo,
            callbacks = GalleryDetailCallbacks(onUploaderBlocked = { blockedCallbacks += 1 }),
        )
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_block_uploader").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("block_confirm").assertExists()
        composeRule.onNodeWithText("屏蔽 @uploader1 后，本地画廊列表将不再显示该上传者的作品。").assertExists()
        composeRule.onNodeWithTag("block_confirm").performClick()
        composeRule.waitUntil(TIMEOUT) { blockRepo.blockRequests.size == 1 }

        assertEquals("@uploader1", blockRepo.blockRequests.single())
        waitForText("已屏蔽上传者 @uploader1")
        composeRule.waitUntil(TIMEOUT) { blockedCallbacks == 1 }
    }

    @Test
    fun detailWithoutUploaderHidesBlockUploaderEntry() {
        setRoute(repo = detailRepo(FakeGalleryData.detail(uploader = null)))
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_block_uploader").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("屏蔽上传者").assertDoesNotExist()
    }

    @Test
    fun torrentAndArchiveOverlaysLoadShowAndStartArchive() {
        val torrent = GalleryTorrent(
            title = "gallery.zip",
            torrentUrl = "https://ehtracker.org/get/1.torrent",
            magnetUrl = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567",
            size = "252.0 MiB",
            seeds = 13,
            downloads = 50,
            postedAt = "2026-11-06 12:05",
            peers = 3,
            uploader = "uploader1",
        )
        val info = ArchiveInfo(
            gp = 6_982_528,
            credits = 7_902_714,
            options = listOf(
                ArchiveOption(key = "org", label = "Original", size = "145.5 MiB", cost = "Free!"),
                ArchiveOption(key = "res", label = "Resample", size = "28.49 MiB", cost = "Free!"),
                ArchiveOption(
                    key = "org",
                    label = "H@H Original",
                    size = "145.5 MiB",
                    cost = "Free",
                    kind = ArchiveOptionKind.HATH,
                ),
            ),
        )
        val repo = detailRepo().apply {
            onTorrents = { _, _ -> AppResult.Success(listOf(torrent)) }
            onArchive = { _, _ -> AppResult.Success(info) }
        }
        val downloads = FakeDownloadRepository().apply {
            labelsFlow.value = listOf(
                DownloadLabel(1L, "默认", true),
                DownloadLabel(2L, "待读", false),
            )
        }
        val archive = FakeArchiveDownloadController()
        setRoute(repo = repo, downloadRepo = downloads, archiveController = archive)
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_torrents").performScrollTo().performClick()
        waitForText("gallery.zip")
        composeRule.onNodeWithText("252.0 MiB · 做种 13 · 下载 50").assertExists()
        composeRule.onNodeWithText("发布 2026-11-06 12:05 · 节点 3 · 上传者 uploader1").assertExists()
        composeRule.onNodeWithTag("torrent_copy_0").performClick()
        waitForText("链接已复制")
        val clipboard = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(ClipboardManager::class.java)
        assertEquals(
            "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567",
            clipboard.primaryClip?.getItemAt(0)?.text.toString(),
        )
        composeRule.onNodeWithTag("torrent_copy_url_0").performClick()
        waitForText("链接已复制")
        assertEquals(
            "https://ehtracker.org/get/1.torrent",
            clipboard.primaryClip?.getItemAt(0)?.text.toString(),
        )
        composeRule.onNodeWithTag("overlay_cancel").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_archive").performScrollTo().performClick()
        waitForText("GP：6,982,528 · Credits：7,902,714")
        composeRule.onNodeWithTag("archive_option_hath_org").assertExists()
        composeRule.onNodeWithTag("archive_option_res").performClick()
        composeRule.onNodeWithTag("archive_label_2").performClick()
        composeRule.onNodeWithTag("archive_confirm").performClick()
        waitForText("已开始归档下载：Resample · 标签：待读")
        val request = archive.startRequests.single()
        assertEquals("res", request.optionKey)
        assertEquals(ArchiveOptionKind.DIRECT, request.optionKind)
        assertEquals(2L, request.labelId)
    }

    @Test
    fun archivePaidOptionRequiresCostConfirmationBeforeStarting() {
        val info = ArchiveInfo(
            gp = 500,
            credits = 0,
            options = listOf(
                ArchiveOption(key = "org", label = "Original", size = "145.5 MiB", cost = "300 GP"),
            ),
        )
        val repo = detailRepo().apply {
            onArchive = { _, _ -> AppResult.Success(info) }
        }
        val archive = FakeArchiveDownloadController()
        setRoute(repo = repo, archiveController = archive)
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_archive").performScrollTo().performClick()
        waitForText("145.5 MiB · 300 GP")
        composeRule.onNodeWithTag("archive_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("archive_cost_warning").assertExists()
        assertTrue(archive.startRequests.isEmpty())
        composeRule.onNodeWithTag("archive_cost_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("archive_cost_warning").assertDoesNotExist()

        composeRule.onNodeWithTag("archive_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("archive_confirm").performClick()
        composeRule.waitUntil(TIMEOUT) { archive.startRequests.size == 1 }
        assertEquals("org", archive.startRequests.single().optionKey)
    }

    @Test
    fun torrentOpenRejectsUnknownSchemeAndShowsArchiveTaskState() {
        val torrent = GalleryTorrent(
            title = "gallery.zip",
            torrentUrl = "https://ehtracker.org/get/1.torrent",
            magnetUrl = "javascript:alert(1)",
        )
        val repo = detailRepo().apply {
            onTorrents = { _, _ -> AppResult.Success(listOf(torrent)) }
        }
        val archive = FakeArchiveDownloadController().apply {
            tasksFlow.value = listOf(
                ArchiveDownloadTask(
                    id = "task-active",
                    gid = 1L,
                    token = "tok1",
                    title = "画廊 01",
                    optionKey = "org",
                    optionLabel = "Original",
                    status = ArchiveDownloadStatus.DOWNLOADING,
                    downloadedBytes = 40L,
                    totalBytes = 100L,
                    createdAt = 1L,
                    updatedAt = 2L,
                ),
            )
        }
        setRoute(repo = repo, archiveController = archive)
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_torrents").performScrollTo().performClick()
        waitForText("gallery.zip")
        composeRule.onNodeWithTag("torrent_open_0").performClick()
        waitForText("不支持的 Torrent 链接 scheme，已拒绝打开")
        composeRule.onNodeWithTag("overlay_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_archive").performScrollTo().performClick()
        composeRule.onNodeWithTag("archive_task_card").assertExists()
        composeRule.onNodeWithTag("archive_task_status").assertExists()
        composeRule.onNodeWithText("正在下载归档 · 40%").assertExists()
        composeRule.onNodeWithTag("archive_task_cancel").performClick()
        composeRule.waitUntil(TIMEOUT) { archive.cancelCalls == listOf("task-active") }
    }

    @Test
    fun expandedDetailUsesDialogOverlaysAndKeepsActionsWorking() {
        setRoute(repo = detailRepo(), compact = false, wide = true)
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_share").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_share_copy").performClick()
        waitForText("链接已复制")

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_browser").assertExists()
        composeRule.onNodeWithText("全屏封面").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cover_viewer").assertExists()
        composeRule.onNodeWithTag("cover_viewer_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cover_viewer").assertDoesNotExist()
    }

    private fun detailRepo(detail: GalleryDetail = FakeGalleryData.detail()): FakeGalleryRepository =
        FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
        }


    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h480dp-xhdpi")
    fun moreOverlayListScrollsToBottomOnShortScreens() {
        setRoute(
            repo = detailRepo(
                FakeGalleryData.detail(parentUrl = "https://e-hentai.org/g/1/tok1/?nw=1"),
            ),
        )
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_content_list").assertExists()
        composeRule.onNodeWithTag("more_new_version").performScrollTo()
        composeRule.onNodeWithTag("more_new_version").assertIsDisplayed()
    }


    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h480dp-xhdpi")
    fun expandedMoreDialogListScrollsOnShortScreens() {
        setRoute(
            repo = detailRepo(
                FakeGalleryData.detail(parentUrl = "https://e-hentai.org/g/1/tok1/?nw=1"),
            ),
            compact = false,
            wide = true,
        )
        waitForText("画廊 01")

        composeRule.onNodeWithTag("detail_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_content_list").assertExists()
        composeRule.onNodeWithTag("more_new_version").performScrollTo()
        composeRule.onNodeWithTag("more_new_version").assertIsDisplayed()
    }

    private fun setRoute(
        repo: FakeGalleryRepository,
        downloadRepo: FakeDownloadRepository = FakeDownloadRepository(),
        archiveController: FakeArchiveDownloadController = FakeArchiveDownloadController(),
        favoritesRepo: FakeFavoritesRepository = FakeFavoritesRepository(),
        accountRepo: FakeAccountRepository = FakeAccountRepository(signedIn = true),
        blockRepo: FakeUploaderBlockRepository = FakeUploaderBlockRepository(),
        bookmarksRepo: FakeBookmarksRepository = FakeBookmarksRepository(),
        callbacks: GalleryDetailCallbacks = GalleryDetailCallbacks(),
        compact: Boolean = true,
        wide: Boolean = false,
    ) {
        val viewModel = createDetailViewModel(
            galleryRepository = repo,
            downloadRepository = downloadRepo,
            archiveDownloadController = archiveController,
            favoritesRepository = favoritesRepo,
            accountRepository = accountRepo,
            uploaderBlockRepository = blockRepo,
            bookmarksRepository = bookmarksRepo,
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    callbacks = callbacks,
                    fallbackTitle = "回退标题",
                    compact = compact,
                    wide = wide,
                )
            }
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
