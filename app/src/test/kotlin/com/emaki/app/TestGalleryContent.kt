package com.emaki.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.emaki.app.ui.AccountContent
import com.emaki.app.ui.CommentsContent
import com.emaki.app.ui.DetailContent
import com.emaki.app.ui.DownloadsContent
import com.emaki.app.ui.GalleryContent
import com.emaki.app.ui.LibraryContent
import com.emaki.app.ui.PopularContent
import com.emaki.app.ui.PreviewContent
import com.emaki.app.ui.ReaderContent
import com.emaki.app.ui.SearchContent
import com.emaki.app.ui.SettingsContent
import com.emaki.app.ui.SubscriptionsContent
import com.emaki.app.ui.TopListContent
import com.emaki.app.ui.WebLoginContent
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeTopListData
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.feature.downloads.DownloadListEntry
import com.emaki.feature.downloads.DownloadListFilter
import com.emaki.feature.downloads.DownloadSort
import com.emaki.feature.downloads.DownloadStatusTab
import com.emaki.feature.downloads.DownloadsActions
import com.emaki.feature.downloads.DownloadsScreen
import com.emaki.feature.downloads.DownloadsUiState
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.HistoryDateGroup
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryGroupKind
import com.emaki.domain.library.SubscriptionTag
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.feature.account.AccountActions
import com.emaki.feature.account.AccountScreen
import com.emaki.feature.account.AccountUiState
import com.emaki.feature.gallery.GalleryDetailActions
import com.emaki.feature.gallery.GalleryDetailScreen
import com.emaki.feature.gallery.GalleryDetailStatus
import com.emaki.feature.gallery.GalleryDetailUiState
import com.emaki.feature.gallery.GalleryListStatus
import com.emaki.feature.gallery.GalleryScreen
import com.emaki.feature.gallery.GalleryScreenState
import com.emaki.feature.gallery.GallerySearchActions
import com.emaki.feature.gallery.SearchPhase
import com.emaki.feature.gallery.SearchScreen
import com.emaki.feature.gallery.SearchScreenState
import com.emaki.feature.gallery.SuggestionsUiState
import com.emaki.feature.library.BookmarksActions
import com.emaki.feature.library.BookmarksUiState
import com.emaki.feature.library.FavoritesActions
import com.emaki.feature.library.FavoritesUiState
import com.emaki.feature.library.HistoryActions
import com.emaki.feature.library.HistoryUiState
import com.emaki.feature.library.LibraryScreen
import com.emaki.feature.library.LibraryTab
import com.emaki.feature.library.LibraryTabCounts
import com.emaki.feature.library.PopularActions
import com.emaki.feature.library.PopularListStatus
import com.emaki.feature.library.PopularScreen
import com.emaki.feature.library.PopularScreenState
import com.emaki.feature.library.SubscriptionsActions
import com.emaki.feature.library.SubscriptionsScreen
import com.emaki.feature.library.SubscriptionsUiState
import com.emaki.feature.library.TopListActions
import com.emaki.feature.library.TopListScreen
import com.emaki.feature.library.TopListUiState
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.network.DnsDiagnostics
import com.emaki.domain.network.HostsDiagnostics
import com.emaki.domain.network.HostsRejectReason
import com.emaki.domain.network.HostsRejectSummary
import com.emaki.domain.network.ImageSourceDiagnostics
import com.emaki.domain.network.ImageSourceHealthSummary
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkFailureSummary
import com.emaki.domain.network.ProxyDiagnostics
import com.emaki.domain.maintenance.StorageUsage
import com.emaki.feature.settings.BackupImportDialogState
import com.emaki.feature.settings.DohEditorState
import com.emaki.feature.settings.HostsEditorState
import com.emaki.feature.settings.ImportDialogState
import com.emaki.feature.settings.ProxyEditorState
import com.emaki.feature.settings.SettingsActions
import com.emaki.feature.settings.SettingsCategory
import com.emaki.feature.settings.SettingsConfirmAction
import com.emaki.feature.settings.SettingsNotice
import com.emaki.feature.settings.SettingsScreen
import com.emaki.feature.settings.SettingsUiState
import com.emaki.feature.settings.StorageMigrationDialogState
import com.emaki.feature.settings.filterSettingsSearch
import java.time.LocalDate

/** Deterministic gallery slot for shell tests and screenshots; real Paging is covered in :feature:gallery. */
internal fun staticGalleryContent(
    items: List<GallerySummary> = FakeGalleryData.items(pageIndex = 0, count = 6),
    searchState: SearchScreenState = SearchScreenState(),
    searchActions: GallerySearchActions = GallerySearchActions(),
): GalleryContent = { compact, expanded, onOpenGallery, onCardMenuAction ->
    GalleryScreen(
        state = GalleryScreenState(
            items = items,
            listStatus = GalleryListStatus.Content,
            totalPages = 52,
        ),
        onRefresh = {},
        onRetry = {},
        onRetryAppend = {},
        onOpenGallery = onOpenGallery,
        onJumpToPage = {},
        onCardMenuAction = onCardMenuAction,
        compact = compact,
        expanded = expanded,
        searchState = searchState,
        searchActions = searchActions,
        cardMarkers = GalleryMarkers(
            favoritedGids = setOf(2L, 4L),
            downloadedGids = setOf(1L, 4L),
        ),
    )
}

/** Deterministic search slot for shell tests; real search flows are covered in :feature:gallery. */
internal fun staticSearchContent(): SearchContent =
    { compact, expanded, onOpenGallery, onExit, onCardMenuAction, initialQuery ->
        SearchScreen(
            state = SearchScreenState(
                queryInput = initialQuery.orEmpty(),
                phase = SearchPhase.INPUT,
                history = listOf(SearchHistoryEntry("history-1", "language:chinese", null, 1L)),
                suggestions = SuggestionsUiState.Idle,
                quickSearches = listOf(QuickSearch(id = 1, name = "中文", keyword = "language:chinese")),
            ),
            onQueryChange = {},
            onSubmitSearch = {},
            onApplyFilters = {},
            onResetFilters = {},
            onRefresh = {},
            onRetry = {},
            onRetryAppend = {},
            onOpenGallery = onOpenGallery,
            onJumpToPage = {},
            onJumpToDate = {},
            onBack = onExit,
            onEditQuery = {},
            onClearHistory = {},
            onApplyQuickSearch = {},
            onImportQuickSearches = {},
            onItemAccess = {},
            onCardMenuAction = onCardMenuAction,
            compact = compact,
            expanded = expanded,
        )
    }

/** Deterministic detail slot for shell/deep-link tests; real detail flows live in :feature:gallery. */
internal fun staticDetailContent(): DetailContent = { params ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FolioTheme.colors.background)
            .statusBarsPadding()
            .padding(16.dp)
            .testTag("static_detail"),
    ) {
        Text(
            text = "详情 gid=${params.gid} token=${params.token} title=${params.fallbackTitle} wide=${params.wide}",
            color = FolioTheme.colors.text,
        )
        Text(
            text = "详情返回",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable(onClick = params.onBack)
                .padding(vertical = 8.dp)
                .testTag("detail_back"),
        )
        Text(
            text = "详情评论",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable { params.onOpenComments(params.gid, params.token, params.fallbackTitle) }
                .padding(vertical = 8.dp)
                .testTag("detail_open_comments"),
        )
        Text(
            text = "详情预览",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable { params.onOpenPreview(params.gid, params.token, params.fallbackTitle) }
                .padding(vertical = 8.dp)
                .testTag("detail_open_preview"),
        )
        Text(
            text = "详情阅读",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable {
                    params.onOpenReader(
                        GalleryDetail(
                            gid = params.gid,
                            token = params.token,
                            title = params.fallbackTitle,
                        ),
                    )
                }
                .padding(vertical = 8.dp)
                .testTag("detail_open_reader"),
        )
        Text(
            text = "详情预览第2页",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable { params.onOpenReaderAtPage(2) }
                .padding(vertical = 8.dp)
                .testTag("detail_open_reader_page_2"),
        )
    }
}

/** Deterministic detail pane for expanded master-detail screenshots. */
internal fun staticDetailScreenContent(): DetailContent = { params ->
    GalleryDetailScreen(
        state = GalleryDetailUiState(
            gid = params.gid,
            token = params.token,
            status = GalleryDetailStatus.Content(
                FakeGalleryData.detail(
                    gid = params.gid,
                    token = params.token,
                    title = params.fallbackTitle.ifBlank { "画廊 01" },
                    isFavorited = true,
                    favoriteName = "Favorites 0",
                ),
            ),
        ),
        fallbackTitle = params.fallbackTitle,
        wide = params.wide,
        compact = params.compact,
        actions = GalleryDetailActions(),
    )
}

/** Deterministic reader slot for shell navigation tests; real reader flows live in :feature:reader. */
internal fun staticReaderContent(): ReaderContent = { params ->
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FolioTheme.colors.background)
            .testTag("static_reader"),
    ) {
        Text(
            text = "阅读器 gid=${params.gid} token=${params.token} title=${params.title} start=${params.startPage}",
            color = FolioTheme.colors.text,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.Center)
                .testTag("static_reader_text"),
        )
    }
}

/** Deterministic comments slot for shell navigation tests; real comments live in :feature:gallery. */
internal fun staticCommentsContent(): CommentsContent = { params ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FolioTheme.colors.background)
            .statusBarsPadding()
            .padding(16.dp)
            .testTag("static_comments"),
    ) {
        Text(
            text = "评论 gid=${params.gid} token=${params.token} title=${params.title} wide=${params.expanded}",
            color = FolioTheme.colors.text,
        )
        Text(
            text = "评论返回",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable(onClick = params.onBack)
                .padding(vertical = 8.dp)
                .testTag("static_comments_back"),
        )
        Text(
            text = "评论去登录",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable(onClick = params.onOpenLogin)
                .padding(vertical = 8.dp)
                .testTag("static_comments_login"),
        )
    }
}

/** Deterministic preview slot for shell navigation tests; real preview lives in :feature:gallery. */
internal fun staticPreviewContent(): PreviewContent = { params ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FolioTheme.colors.background)
            .statusBarsPadding()
            .padding(16.dp)
            .testTag("static_preview"),
    ) {
        Text(
            text = "预览 gid=${params.gid} token=${params.token} title=${params.title} wide=${params.expanded}",
            color = FolioTheme.colors.text,
        )
        Text(
            text = "预览返回",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable(onClick = params.onBack)
                .padding(vertical = 8.dp)
                .testTag("static_preview_back"),
        )
        Text(
            text = "预览第3页",
            color = FolioTheme.colors.primary,
            modifier = Modifier
                .clickable { params.onOpenReader(3) }
                .padding(vertical = 8.dp)
                .testTag("preview_open_reader_page_3"),
        )
    }
}

/** Deterministic account slot for shell/deep-link tests; real account flows live in :feature:account. */
internal fun staticAccountContent(
    state: AccountUiState = AccountUiState(info = AccountInfo(status = AccountStatus.SIGNED_OUT)),
): AccountContent = { params ->
    AccountScreen(
        state = state,
        actions = AccountActions(
            onBack = params.onBack,
            onWebLogin = params.onOpenWebLogin,
        ),
        compact = params.compact,
        expanded = params.expanded,
        showBack = params.showBack,
    )
}

/** Deterministic web-login slot for shell navigation tests. */
internal fun staticWebLoginContent(): WebLoginContent = { params ->
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FolioTheme.colors.background)
            .statusBarsPadding()
            .padding(16.dp)
            .testTag("static_web_login"),
    ) {
        Text(text = "网页登录页 compact=${params.compact}", color = FolioTheme.colors.text)
    }
}

/** Deterministic library slot for shell navigation tests; real library flows live in :feature:library. */
internal fun staticLibraryContent(
    items: List<GallerySummary> = FakeGalleryData.items(pageIndex = 0, count = 6),
    historyState: HistoryUiState = staticHistoryState(),
    bookmarksState: BookmarksUiState = staticBookmarksState(),
): LibraryContent = { params ->
    var selectedTab by rememberSaveable(params.initialTab) { mutableStateOf(params.initialTab) }
    LibraryScreen(
        selectedTab = selectedTab,
        counts = LibraryTabCounts(
            favorites = items.size,
            history = historyState.allCount,
            bookmarks = bookmarksState.items.size,
        ),
        favoritesState = FavoritesUiState(
            accountResolved = true,
            signedIn = true,
            folders = listOf(
                FavoriteFolder(index = 0, name = "Favorites 0", count = items.size, updatedAt = 1_700_000_000_000L),
            ),
            selectedFolder = 0,
            items = items,
        ),
        favoritesActions = FavoritesActions(
            onOpenGallery = params.onOpenGallery,
            onOpenLogin = params.onOpenLogin,
        ),
        historyState = historyState,
        historyActions = HistoryActions(
            onOpenDetail = params.onOpenDetail,
            onContinueReading = { gid, token, title, readPage ->
                params.onOpenReader(gid, token, title, readPage.takeIf { it > 0 })
            },
        ),
        bookmarksState = bookmarksState,
        bookmarksActions = BookmarksActions(
            onOpenReader = params.onOpenReader,
        ),
        onSelectTab = { selectedTab = it },
        compact = params.compact,
        expanded = params.expanded,
    )
}

internal fun staticHistoryState(): HistoryUiState {
    val today = LocalDate.of(2026, 12, 23)
    return HistoryUiState(
        groups = listOf(
            HistoryDateGroup(
                kind = HistoryGroupKind.TODAY,
                date = today,
                entries = listOf(
                    HistoryEntry(
                        gid = 1L,
                        token = "tok1",
                        title = "月下的图书馆",
                        category = GalleryCategory.DOUJINSHI,
                        uploader = "@aoi",
                        readPage = 12,
                        totalPages = 24,
                        lastReadAt = 1_766_000_000_000L,
                    ),
                    HistoryEntry(
                        gid = 2L,
                        token = "tok2",
                        title = "雨后的城市与猫",
                        category = GalleryCategory.MANGA,
                        uploader = "@kaze",
                        readPage = 18,
                        totalPages = 18,
                        lastReadAt = 1_765_999_000_000L,
                    ),
                ),
            ),
            HistoryDateGroup(
                kind = HistoryGroupKind.YESTERDAY,
                date = today.minusDays(1),
                entries = listOf(
                    HistoryEntry(
                        gid = 3L,
                        token = "tok3",
                        title = "夏日的信",
                        category = GalleryCategory.ARTIST_CG,
                        uploader = "@momo",
                        readPage = 3,
                        totalPages = 32,
                        lastReadAt = 1_765_900_000_000L,
                    ),
                ),
            ),
        ),
        allCount = 3,
    )
}

internal fun staticBookmarksState(): BookmarksUiState = BookmarksUiState(
    items = listOf(
        Bookmark(
            gid = 2L,
            token = "tok2",
            title = "雨后的城市与猫",
            category = GalleryCategory.MANGA,
            uploader = "@kaze",
            page = 12,
            color = BookmarkColor.PRIMARY,
            note = "读到 12 页的关键场景",
            createdAt = 1_766_000_000_000L,
            updatedAt = 1_766_000_000_000L,
        ),
        Bookmark(
            gid = 2L,
            token = "tok2",
            title = "雨后的城市与猫",
            category = GalleryCategory.MANGA,
            uploader = "@kaze",
            page = 18,
            color = BookmarkColor.PINE,
            note = null,
            createdAt = 1_765_999_000_000L,
            updatedAt = 1_765_999_000_000L,
        ),
    ),
)

internal fun staticSubscriptionsState(): SubscriptionsUiState = SubscriptionsUiState(
    accountResolved = true,
    signedIn = true,
    tags = listOf(
        SubscriptionTag(
            namespace = "language",
            tag = "chinese",
            siteTagId = 3437L,
            name = "language:chinese",
            weight = 10,
        ),
        SubscriptionTag(
            namespace = "artist",
            tag = "aoi",
            siteTagId = 1001L,
            name = "artist:aoi",
            weight = 8,
        ),
        SubscriptionTag(
            namespace = "artist",
            tag = "kaze",
            siteTagId = 1002L,
            name = "artist:kaze",
            weight = 5,
        ),
        SubscriptionTag(
            namespace = "female",
            tag = "glasses",
            siteTagId = 2001L,
            name = "female:glasses",
            weight = 3,
        ),
    ),
    galleries = FakeGalleryData.items(pageIndex = 0, count = 4, prefix = "订阅"),
    hasWatchedTags = true,
    headerCount = "36",
    totalPages = 3,
    hasMore = true,
)

/** Deterministic subscriptions slot for shell navigation tests; real flows live in :feature:library. */
internal fun staticSubscriptionsContent(
    state: SubscriptionsUiState = staticSubscriptionsState(),
): SubscriptionsContent = { params ->
    SubscriptionsScreen(
        state = state,
        actions = SubscriptionsActions(
            onOpenGallery = params.onOpenGallery,
            onOpenTag = { tag -> params.onOpenTag(tag.name) },
            onOpenLogin = params.onOpenLogin,
        ),
        compact = params.compact,
        expanded = params.expanded,
    )
}

internal fun staticPopularState(): PopularScreenState = PopularScreenState(
    items = FakeGalleryData.items(pageIndex = 0, count = 4, prefix = "热门"),
    listStatus = PopularListStatus.Content,
    headerCount = "520",
    totalPages = 21,
)

/** Deterministic popular slot for shell navigation tests; real paging lives in :feature:library. */
internal fun staticPopularContent(
    state: PopularScreenState = staticPopularState(),
): PopularContent = { params ->
    PopularScreen(
        state = state,
        actions = PopularActions(onOpenGallery = params.onOpenGallery),
        compact = params.compact,
        expanded = params.expanded,
    )
}

internal fun staticTopListState(): TopListUiState {
    val board = FakeTopListData.board(TopListCategory.GALLERIES, TopListPeriod.YESTERDAY)
    return TopListUiState(
        boards = FakeTopListData.overview().boards,
        selectedCategory = TopListCategory.GALLERIES,
        selectedPeriod = TopListPeriod.YESTERDAY,
        title = board.title,
        rankings = FakeTopListData.ranked(
            topListId = board.topListId,
            page = 0,
            count = 4,
            hasMore = true,
            totalPages = 200,
        ).rankings,
        totalPages = 200,
        hasMore = true,
    )
}

/** Deterministic toplist slot for shell navigation tests; real flows live in :feature:library. */
internal fun staticTopListContent(
    state: TopListUiState = staticTopListState(),
): TopListContent = { params ->
    TopListScreen(
        state = state,
        actions = TopListActions(
            onOpenGallery = params.onOpenGallery,
            onOpenDetail = params.onOpenDetail,
        ),
        compact = params.compact,
        expanded = params.expanded,
    )
}

internal fun staticDownloadLabels(): List<DownloadLabel> = listOf(
    DownloadLabel(id = 1L, name = "默认", isDefault = true),
    DownloadLabel(id = 2L, name = "画集", isDefault = false),
    DownloadLabel(id = 3L, name = "fav", isDefault = false),
)

internal fun staticDownloadTasks(): List<DownloadTask> = listOf(
    DownloadTask(
        id = 1L,
        gid = 1L,
        token = "tok1",
        title = "月下的图书馆",
        titleJpn = "月下の図書館",
        category = GalleryCategory.DOUJINSHI,
        uploader = "aoi",
        postedAt = "2026-12-21 22:10",
        pageCount = 24,
        labelId = 1L,
        status = DownloadTaskStatus.DOWNLOADING,
        sortOrder = 0,
        createdAt = 1_766_000_000_000L,
        updatedAt = 1_766_000_100_000L,
    ),
    DownloadTask(
        id = 2L,
        gid = 2L,
        token = "tok2",
        title = "雨后的城市与猫",
        category = GalleryCategory.MANGA,
        uploader = "kaze",
        pageCount = 18,
        labelId = 3L,
        status = DownloadTaskStatus.DOWNLOADING,
        sortOrder = 1,
        createdAt = 1_765_999_000_000L,
        updatedAt = 1_766_000_120_000L,
    ),
    DownloadTask(
        id = 3L,
        gid = 3L,
        token = "tok3",
        title = "夏日的信",
        titleJpn = "夏の手紙",
        category = GalleryCategory.ARTIST_CG,
        uploader = "momo",
        postedAt = "2025-12-16 23:46",
        pageCount = 32,
        labelId = 1L,
        status = DownloadTaskStatus.COMPLETED,
        sortOrder = 2,
        createdAt = 1_765_900_000_000L,
        updatedAt = 1_765_960_000_000L,
        completedAt = 1_765_960_000_000L,
    ),
    DownloadTask(
        id = 4L,
        gid = 4L,
        token = "tok4",
        title = "星屑收集册",
        category = GalleryCategory.NON_H,
        uploader = "sora",
        pageCount = 16,
        labelId = 1L,
        status = DownloadTaskStatus.COMPLETED,
        sortOrder = 3,
        createdAt = 1_765_800_000_000L,
        updatedAt = 1_765_860_000_000L,
        completedAt = 1_765_860_000_000L,
    ),
    DownloadTask(
        id = 5L,
        gid = 5L,
        token = "tok5",
        title = "深海回声",
        category = GalleryCategory.MANGA,
        uploader = "umi",
        pageCount = 28,
        labelId = 2L,
        status = DownloadTaskStatus.FAILED,
        sortOrder = 4,
        createdAt = 1_765_700_000_000L,
        updatedAt = 1_765_790_000_000L,
        errorMessage = "error_network",
    ),
    DownloadTask(
        id = 6L,
        gid = 6L,
        token = "tok6",
        title = "冬日手帐",
        category = GalleryCategory.DOUJINSHI,
        uploader = "fuyu",
        pageCount = 12,
        labelId = 1L,
        status = DownloadTaskStatus.QUEUED,
        sortOrder = 5,
        createdAt = 1_765_600_000_000L,
        updatedAt = 1_765_600_000_000L,
    ),
    DownloadTask(
        id = 7L,
        gid = 7L,
        token = "tok7",
        title = "无声的雨",
        category = GalleryCategory.IMAGE_SET,
        uploader = "ame",
        pageCount = 20,
        labelId = 3L,
        status = DownloadTaskStatus.PAUSED,
        sortOrder = 6,
        createdAt = 1_765_500_000_000L,
        updatedAt = 1_765_550_000_000L,
    ),
    DownloadTask(
        id = 8L,
        gid = 8L,
        token = "tok8",
        title = "秋日短歌",
        category = GalleryCategory.DOUJINSHI,
        uploader = "aki",
        pageCount = 14,
        labelId = 2L,
        status = DownloadTaskStatus.QUEUED,
        sortOrder = 7,
        createdAt = 1_765_400_000_000L,
        updatedAt = 1_765_400_000_000L,
    ),
    DownloadTask(
        id = 9L,
        gid = 9L,
        token = "tok9",
        title = "潮汐笔记",
        category = GalleryCategory.ARTIST_CG,
        uploader = "shio",
        pageCount = 22,
        labelId = 1L,
        status = DownloadTaskStatus.QUEUED,
        sortOrder = 8,
        createdAt = 1_765_300_000_000L,
        updatedAt = 1_765_300_000_000L,
    ),
)

internal fun staticDownloadProgress(): Map<Long, DownloadProgress> = mapOf(
    1L to DownloadProgress(24, 12, 0, 11, 1, 18_400_000L),
    2L to DownloadProgress(18, 14, 0, 3, 1, 31_200_000L),
    3L to DownloadProgress(32, 32, 0, 0, 0, 38_200_000L),
    4L to DownloadProgress(16, 16, 0, 0, 0, 22_600_000L),
    5L to DownloadProgress(28, 5, 3, 20, 0, 6_800_000L),
    6L to DownloadProgress(12, 0, 0, 0, 0, 0L),
    7L to DownloadProgress(20, 7, 0, 13, 0, 9_400_000L),
    8L to DownloadProgress(14, 0, 0, 0, 0, 0L),
    9L to DownloadProgress(22, 0, 0, 0, 0, 0L),
)

internal fun staticDownloadPages(): List<DownloadPage> {
    val statuses = buildList {
        repeat(12) { add(DownloadPageStatus.DONE) }
        add(DownloadPageStatus.DOWNLOADING)
        repeat(8) { add(DownloadPageStatus.PENDING) }
        add(DownloadPageStatus.FAILED)
        repeat(2) { add(DownloadPageStatus.PENDING) }
    }
    return statuses.mapIndexed { index, status ->
        DownloadPage(
            id = 1000L + index,
            taskId = 1L,
            pageIndex = index,
            status = status,
            sizeBytes = if (status == DownloadPageStatus.DONE) 1_533_333L else null,
            errorMessage = if (status == DownloadPageStatus.FAILED) "error_http" else null,
        )
    }
}

internal fun staticCompletedDownloadPages(taskId: Long = 3L, count: Int = 32): List<DownloadPage> =
    (0 until count).map { index ->
        DownloadPage(
            id = taskId * 1000 + index,
            taskId = taskId,
            pageIndex = index,
            status = DownloadPageStatus.DONE,
            sizeBytes = 1_193_750L,
        )
    }

internal fun staticDownloadsState(): DownloadsUiState {
    val labels = staticDownloadLabels()
    val tasks = staticDownloadTasks()
    val progress = staticDownloadProgress()
    val labelById = labels.associateBy { it.id }
    val allEntries = tasks.map { task ->
        DownloadListEntry(
            task = task,
            progress = progress[task.id] ?: DownloadProgress.from(task.pageCount, emptyList()),
            label = labelById[task.labelId],
        )
    }
    val base = DownloadListFilter.filter(allEntries, labelId = null, keyword = "")
    return DownloadsUiState(
        tasks = tasks,
        progress = progress,
        labels = labels,
        entries = DownloadListFilter.visible(base, DownloadStatusTab.ALL, DownloadSort.NEWEST),
        tabCounts = DownloadListFilter.tabCounts(base),
        labelCounts = labels.associate { label -> label.id to tasks.count { it.labelId == label.id } },
        activeCount = tasks.count { DownloadListFilter.isActive(it.status) },
        completedCount = tasks.count { it.status == DownloadTaskStatus.COMPLETED },
        usedBytes = progress.values.sumOf { it.doneBytes },
        focusedTaskId = 1L,
        detailPages = staticDownloadPages(),
        nowMillis = 1_766_000_200_000L,
    )
}

/** Deterministic downloads slot for shell tests and screenshots; real flows live in :feature:downloads. */
internal fun staticDownloadsContent(
    state: DownloadsUiState = staticDownloadsState(),
): DownloadsContent = { params ->
    DownloadsScreen(
        state = state,
        actions = DownloadsActions(
            onOpenGallery = { task -> params.onOpenGallery(task.gid, task.token, task.title) },
            onDetailOpenReader = { task -> params.onOpenReader(task.gid, task.token, task.title, null) },
            onDetailOpenReaderAtPage = { task, page ->
                params.onOpenReader(task.gid, task.token, task.title, page)
            },
        ),
        compact = params.compact,
        expanded = params.expanded,
    )
}

internal fun staticSettingsLabels(): List<DownloadLabel> = listOf(
    DownloadLabel(1L, "默认", isDefault = true),
    DownloadLabel(2L, "画集", isDefault = false),
    DownloadLabel(3L, "待读", isDefault = false),
)

internal fun staticSettingsStorageUsage(): StorageUsage = StorageUsage(
    downloadBytes = 128L * 1024L * 1024L + 300L * 1024L,
    cacheBytes = 22L * 1024L * 1024L + 400L * 1024L,
    databaseBytes = 512L * 1024L,
    apkBytes = 31_000_000L,
    orphanFiles = 3,
    orphanBytes = 1_500L,
)

internal fun staticSettingsState(
    selectedCategory: SettingsCategory = SettingsCategory.GENERAL,
    openCategory: SettingsCategory? = null,
    searchOpen: Boolean = false,
    searchQuery: String = "",
    labelPickerOpen: Boolean = false,
    notice: SettingsNotice? = null,
    appearance: AppearanceSettings = AppearanceSettings(),
    reading: ReadingSettings = ReadingSettings(),
    download: DownloadSettings = DownloadSettings(),
    network: NetworkSettings = NetworkSettings(),
    advanced: AdvancedSettings = AdvancedSettings(),
    diagnostics: NetworkDiagnostics = NetworkDiagnostics(),
    dohEditor: DohEditorState? = null,
    proxyEditor: ProxyEditorState? = null,
    hostsEditor: HostsEditorState? = null,
    confirmAction: SettingsConfirmAction? = null,
    confirmBusy: Boolean = false,
    exportPayload: String? = null,
    importDialog: ImportDialogState? = null,
    diagnosticsExportPayload: String? = null,
    storageUsage: StorageUsage = staticSettingsStorageUsage(),
    storageUsageBusy: Boolean = false,
    backupBusy: Boolean = false,
    backupImportDialog: BackupImportDialogState? = null,
    namingRulePickerOpen: Boolean = false,
    storageMigration: StorageMigrationDialogState? = null,
    blockedUploaders: List<String> = emptyList(),
    blockedUploadersOpen: Boolean = false,
    site: SiteChoice = network.site,
    labels: List<DownloadLabel> = staticSettingsLabels(),
): SettingsUiState = SettingsUiState(
    appearance = appearance,
    reading = reading,
    download = download,
    network = network,
    advanced = advanced,
    diagnostics = diagnostics,
    site = site,
    labels = labels,
    selectedCategory = selectedCategory,
    openCategory = openCategory,
    searchOpen = searchOpen,
    searchQuery = searchQuery,
    searchResults = filterSettingsSearch(searchQuery),
    labelPickerOpen = labelPickerOpen,
    dohEditor = dohEditor,
    proxyEditor = proxyEditor,
    hostsEditor = hostsEditor,
    confirmAction = confirmAction,
    confirmBusy = confirmBusy,
    exportPayload = exportPayload,
    importDialog = importDialog,
    diagnosticsExportPayload = diagnosticsExportPayload,
    notice = notice,
    storageUsage = storageUsage,
    storageUsageBusy = storageUsageBusy,
    backupBusy = backupBusy,
    backupImportDialog = backupImportDialog,
    namingRulePickerOpen = namingRulePickerOpen,
    storageMigration = storageMigration,
    blockedUploaders = blockedUploaders,
    blockedUploadersOpen = blockedUploadersOpen,
)

internal fun staticSettingsDiagnostics(): NetworkDiagnostics = NetworkDiagnostics(
    site = SiteChoice.EXHENTAI,
    siteHost = "exhentai.org",
    imageSource = ImageSourceDiagnostics(
        primary = ImageSourceChoice.HATH,
        active = ImageSourceChoice.EHGT,
        health = listOf(
            ImageSourceHealthSummary(ImageSourceChoice.HATH, consecutiveFailures = 2, coolingDown = true),
            ImageSourceHealthSummary(ImageSourceChoice.EHGT, consecutiveFailures = 0, coolingDown = false),
        ),
    ),
    dns = DnsDiagnostics(
        dohEnabled = true,
        endpoint = "https://dns.example/dns-query",
        endpointValid = true,
        dohHealthy = false,
        fallbackActive = true,
        lastFailureHost = "exhentai.org",
        lastFailureKind = "UnknownHostException",
        consecutiveFailures = 2,
    ),
    hosts = HostsDiagnostics(
        enabled = true,
        configuredCount = 2,
        acceptedCount = 1,
        rejected = listOf(HostsRejectSummary("evil.example", HostsRejectReason.HOST_NOT_ALLOWED)),
    ),
    proxy = ProxyDiagnostics(mode = ProxyMode.MANUAL, host = "127.0.0.1", port = 7890, fallbackToSystem = false),
    rateLimitMaxConcurrent = 4,
    rateLimitCoolingHosts = listOf("exhentai.org"),
    recentFailures = listOf(
        NetworkFailureSummary(
            timestampMillis = 1_000L,
            client = "site",
            method = "GET",
            host = "exhentai.org",
            statusCode = 500,
            errorType = "Http",
            durationMillis = 120L,
            attempt = 1,
            maxAttempts = 2,
        ),
    ),
    verboseLogging = true,
)

/** Deterministic settings slot for shell tests; real flows live in :feature:settings. */
internal fun staticSettingsContent(
    state: SettingsUiState = staticSettingsState(),
    appVersionName: String = "0.1.0",
    appVersionCode: Int = 1,
    isDebugBuild: Boolean = true,
): SettingsContent = { params ->
    SettingsScreen(
        state = state,
        actions = SettingsActions(),
        appVersionName = appVersionName,
        appVersionCode = appVersionCode,
        isDebugBuild = isDebugBuild,
        compact = params.compact,
        expanded = params.expanded,
    )
}
