package com.emaki.app

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeArchiveDownloadController
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeDownloadController
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeSubscriptionsRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeUploaderBlockRepository
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.gallery.ArchiveInfo
import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.ArchiveOptionKind
import com.emaki.domain.gallery.GalleryTorrent
import com.emaki.feature.gallery.DetailActionMessage
import com.emaki.feature.gallery.GalleryDetailActions
import com.emaki.feature.gallery.GalleryDetailCallbacks
import com.emaki.feature.gallery.GalleryDetailRoute
import com.emaki.feature.gallery.GalleryDetailScreen
import com.emaki.feature.gallery.GalleryDetailStatus
import com.emaki.feature.gallery.GalleryDetailUiState
import com.emaki.feature.gallery.GalleryDetailViewModel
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
class GalleryDetailScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(
        theme = FolioThemeMode.Paper,
        fileName = "detail_compact_paper.png",
        compact = true,
        wide = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(
        theme = FolioThemeMode.Ink,
        fileName = "detail_compact_ink.png",
        compact = true,
        wide = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(
        theme = FolioThemeMode.Black,
        fileName = "detail_compact_black.png",
        compact = true,
        wide = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(
        theme = FolioThemeMode.Paper,
        fileName = "detail_expanded_paper.png",
        compact = false,
        wide = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(
        theme = FolioThemeMode.Ink,
        fileName = "detail_expanded_ink.png",
        compact = false,
        wide = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(
        theme = FolioThemeMode.Black,
        fileName = "detail_expanded_black.png",
        compact = false,
        wide = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactLoadingPaper() = capture(
        theme = FolioThemeMode.Paper,
        fileName = "detail_compact_loading_paper.png",
        compact = true,
        wide = false,
        state = GalleryDetailUiState(gid = 1L, token = "tok1", status = GalleryDetailStatus.Loading),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactArchiveOptionsPaper() = captureOverlay(
        fileName = "detail_compact_archive_options_paper.png",
        compact = true,
        wide = false,
        entryTag = "detail_archive",
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactArchiveActivePaper() = captureOverlay(
        fileName = "detail_compact_archive_active_paper.png",
        compact = true,
        wide = false,
        entryTag = "detail_archive",
        archiveTasks = listOf(
            ArchiveDownloadTask(
                id = "task-active",
                gid = 1L,
                token = "tok1",
                title = "月下的图书馆",
                optionKey = "org",
                optionLabel = "Original",
                status = ArchiveDownloadStatus.DOWNLOADING,
                downloadedBytes = 42L,
                totalBytes = 100L,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactArchiveFailedPaper() = captureOverlay(
        fileName = "detail_compact_archive_failed_paper.png",
        compact = true,
        wide = false,
        entryTag = "detail_archive",
        archiveTasks = listOf(
            ArchiveDownloadTask(
                id = "task-failed",
                gid = 1L,
                token = "tok1",
                title = "月下的图书馆",
                optionKey = "res",
                optionLabel = "Resample",
                status = ArchiveDownloadStatus.FAILED,
                errorCode = DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE,
                createdAt = 1L,
                updatedAt = 2L,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactTorrentsPaper() = captureOverlay(
        fileName = "detail_compact_torrents_paper.png",
        compact = true,
        wide = false,
        entryTag = "detail_torrents",
        torrents = listOf(
            GalleryTorrent(
                title = "[Group] Moon Library.zip",
                torrentUrl = "https://ehtracker.org/get/1/0123456789abcdef0123456789abcdef01234567.torrent",
                magnetUrl = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567",
                postedAt = "2026-11-06 12:05",
                size = "252.0 MiB",
                seeds = 13,
                peers = 3,
                downloads = 50,
                uploader = "uploader1",
            ),
            GalleryTorrent(
                title = "[Group] Moon Library (outdated).zip",
                torrentUrl = "https://ehtracker.org/get/2/abcdefabcdefabcdefabcdefabcdefabcdefabcd.torrent",
                postedAt = "2026-10-01 08:00",
                size = "14.21 MiB",
                seeds = 0,
                peers = 0,
                downloads = 2,
                uploader = "uploader2",
                isOutdated = true,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedArchiveOptionsPaper() = captureOverlay(
        fileName = "detail_expanded_archive_options_paper.png",
        compact = false,
        wide = true,
        entryTag = "detail_archive",
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactActionBannerPaper() = capture(
        theme = FolioThemeMode.Paper,
        fileName = "detail_compact_action_banner_paper.png",
        compact = true,
        wide = false,
        state = contentState().copy(actionMessage = DetailActionMessage.AlreadyQueued(42L)),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactUnavailablePaper() = capture(
        theme = FolioThemeMode.Paper,
        fileName = "detail_compact_unavailable_paper.png",
        compact = true,
        wide = false,
        state = GalleryDetailUiState(
            gid = 1L,
            token = "tok1",
            status = GalleryDetailStatus.Error(
                AppError.Parse(pageType = "gallery", missingFields = listOf("gallery_unavailable")),
            ),
        ),
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        compact: Boolean,
        wide: Boolean,
        state: GalleryDetailUiState = contentState(),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                GalleryDetailScreen(
                    state = state,
                    fallbackTitle = "月下的图书馆",
                    wide = wide,
                    compact = compact,
                    actions = GalleryDetailActions(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun captureOverlay(
        fileName: String,
        compact: Boolean,
        wide: Boolean,
        entryTag: String,
        archiveTasks: List<ArchiveDownloadTask> = emptyList(),
        torrents: List<GalleryTorrent> = emptyList(),
    ) {
        val detail = FakeGalleryData.detail(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            isFavorited = true,
            favoriteName = "Favorites 0",
        )
        val galleryRepo = FakeGalleryRepository().apply {
            onDetail = { _, _, _ -> AppResult.Success(detail) }
            onArchive = { _, _ ->
                AppResult.Success(
                    ArchiveInfo(
                        gp = 6_982_528L,
                        credits = 7_902_714L,
                        options = listOf(
                            ArchiveOption(
                                key = "org",
                                label = "Download Original Archive",
                                size = "145.5 MiB",
                                cost = "Free!",
                                kind = ArchiveOptionKind.DIRECT,
                            ),
                            ArchiveOption(
                                key = "res",
                                label = "Download Resample Archive",
                                size = "28.49 MiB",
                                cost = "300 GP",
                                kind = ArchiveOptionKind.DIRECT,
                            ),
                            ArchiveOption(
                                key = "1280",
                                label = "1280x",
                                size = "28.49 MiB",
                                cost = "Free",
                                kind = ArchiveOptionKind.HATH,
                            ),
                        ),
                    ),
                )
            }
            onTorrents = { _, _ -> AppResult.Success(torrents) }
        }
        val archive = FakeArchiveDownloadController().apply {
            tasksFlow.value = archiveTasks
        }
        val downloads = FakeDownloadRepository().apply {
            labelsFlow.value = listOf(
                DownloadLabel(1L, "默认", isDefault = true),
                DownloadLabel(2L, "待读"),
            )
        }
        val viewModel = GalleryDetailViewModel(
            galleryRepository = galleryRepo,
            downloadRepository = downloads,
            downloadController = FakeDownloadController(),
            archiveDownloadController = archive,
            favoritesRepository = FakeFavoritesRepository(),
            accountRepository = FakeAccountRepository(signedIn = true),
            uploaderBlockRepository = FakeUploaderBlockRepository(),
            bookmarksRepository = FakeBookmarksRepository(),
            subscriptionsRepository = FakeSubscriptionsRepository(),
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    callbacks = GalleryDetailCallbacks(),
                    fallbackTitle = "月下的图书馆",
                    compact = compact,
                    wide = wide,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("月下的图书馆").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(entryTag).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun contentState(): GalleryDetailUiState = GalleryDetailUiState(
        gid = 1L,
        token = "tok1",
        status = GalleryDetailStatus.Content(
            FakeGalleryData.detail(
                gid = 1L,
                token = "tok1",
                title = "月下的图书馆",
                isFavorited = true,
                favoriteName = "Favorites 0",
            ),
        ),
    )
}
