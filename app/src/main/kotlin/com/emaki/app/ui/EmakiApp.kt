package com.emaki.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.emaki.app.navigation.EmakiNavKey
import com.emaki.app.navigation.EmakiNavigationSuite
import com.emaki.app.navigation.GalleryDeepLink
import com.emaki.app.navigation.RailNavItems
import com.emaki.app.navigation.TopLevelNavKeys
import com.emaki.app.navigation.icon
import com.emaki.app.navigation.routeId
import com.emaki.app.navigation.titleRes
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GallerySummary
import com.emaki.feature.gallery.GalleryCardMenuAction
import com.emaki.feature.gallery.GalleryCardMenuMessage
import com.emaki.feature.gallery.galleryCardActionToastMessage
import com.emaki.feature.library.LibraryTab

/**
 * Gallery destination slot injected by the host so `:app` owns navigation while
 * `:feature:gallery` owns its ViewModel and UI.
 */
typealias GalleryContent = @Composable (
    compact: Boolean,
    expanded: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit,
) -> Unit

/** Search destination slot injected by the host; owns the search ViewModel and UI. */
typealias SearchContent = @Composable (
    compact: Boolean,
    expanded: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    onExit: () -> Unit,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit,
    initialQuery: String?,
) -> Unit

/** Gallery detail destination parameters for the pushed detail page. */
data class DetailSlotParams(
    val gid: Long,
    val token: String,
    val fallbackTitle: String,
    val compact: Boolean,
    val wide: Boolean,
    val onBack: () -> Unit,
    val onOpenReader: (GalleryDetail) -> Unit,
    val onOpenComments: (Long, String, String) -> Unit,
    val onOpenPreview: (Long, String, String) -> Unit,
    val onOpenReaderAtPage: (Int) -> Unit = {},
    val onOpenLogin: () -> Unit,
    val onOpenDownloads: () -> Unit,
    val onOpenSearch: (String) -> Unit = {},
)

/** Gallery detail destination slot injected by the host. */
typealias DetailContent = @Composable (DetailSlotParams) -> Unit

/** Comments destination parameters shared by the Compact push route and wider layouts. */
data class CommentsSlotParams(
    val gid: Long,
    val token: String,
    val title: String,
    val compact: Boolean,
    val expanded: Boolean,
    val onBack: () -> Unit,
    val onOpenLogin: () -> Unit,
)

/** Comments destination slot injected by the host. */
typealias CommentsContent = @Composable (CommentsSlotParams) -> Unit

/** Preview destination parameters shared by the Compact push route and wider layouts. */
data class PreviewSlotParams(
    val gid: Long,
    val token: String,
    val title: String,
    val compact: Boolean,
    val expanded: Boolean,
    val onBack: () -> Unit,
    val onOpenReader: (Int) -> Unit = {},
)

/** Preview destination slot injected by the host. */
typealias PreviewContent = @Composable (PreviewSlotParams) -> Unit

/** Account destination parameters shared by top-level Profile and pushed login flows. */
data class AccountSlotParams(
    val compact: Boolean,
    val expanded: Boolean,
    val showBack: Boolean,
    val onBack: () -> Unit,
    val onOpenWebLogin: () -> Unit,
)

/** Account destination slot injected by the host. */
typealias AccountContent = @Composable (AccountSlotParams) -> Unit

/** Web login destination parameters. */
data class WebLoginSlotParams(
    val compact: Boolean,
    val onClose: () -> Unit,
)

/** Web login destination slot injected by the host. */
typealias WebLoginContent = @Composable (WebLoginSlotParams) -> Unit

/** Library (favorites/history/bookmarks) destination parameters. */
data class LibrarySlotParams(
    val initialTab: LibraryTab,
    val compact: Boolean,
    val expanded: Boolean,
    val onOpenGallery: (GallerySummary) -> Unit,
    val onOpenDetail: (Long, String, String) -> Unit,
    val onOpenReader: (Long, String, String, Int?) -> Unit,
    val onOpenLogin: () -> Unit,
)

/** Library destination slot injected by the host; owns the library ViewModels and UI. */
typealias LibraryContent = @Composable (LibrarySlotParams) -> Unit

/** Reader destination parameters; rendered full-screen inside the Night reader theme. */
data class ReaderSlotParams(
    val gid: Long,
    val token: String,
    val title: String,
    val startPage: Int?,
    val onBack: () -> Unit,
    val requestId: Long? = null,
)

/** Reader destination slot injected by the host; owns the reader ViewModel and UI. */
typealias ReaderContent = @Composable (ReaderSlotParams) -> Unit

/** Subscriptions destination parameters (watched tags and watched feed). */
data class SubscriptionsSlotParams(
    val compact: Boolean,
    val expanded: Boolean,
    val onOpenGallery: (GallerySummary) -> Unit,
    val onOpenTag: (String) -> Unit,
    val onOpenLogin: () -> Unit,
)

/** Subscriptions destination slot injected by the host. */
typealias SubscriptionsContent = @Composable (SubscriptionsSlotParams) -> Unit

/** Popular destination parameters. */
data class PopularSlotParams(
    val compact: Boolean,
    val expanded: Boolean,
    val onOpenGallery: (GallerySummary) -> Unit,
)

/** Popular destination slot injected by the host. */
typealias PopularContent = @Composable (PopularSlotParams) -> Unit

/** TopList destination parameters. */
data class TopListSlotParams(
    val compact: Boolean,
    val expanded: Boolean,
    val onOpenGallery: (GallerySummary) -> Unit,
    val onOpenDetail: (Long, String, String) -> Unit,
)

/** TopList destination slot injected by the host. */
typealias TopListContent = @Composable (TopListSlotParams) -> Unit

/** Downloads destination parameters (download queue list, selection and labels). */
data class DownloadsSlotParams(
    val compact: Boolean,
    val expanded: Boolean,
    val onOpenGallery: (Long, String, String) -> Unit,
    val onOpenReader: (Long, String, String, Int?) -> Unit = { _, _, _, _ -> },
)

/** Downloads destination slot injected by the host; owns the downloads ViewModel and UI. */
typealias DownloadsContent = @Composable (DownloadsSlotParams) -> Unit

/** Settings destination parameters (canonical two-pane on Expanded, pushed subpages on Compact). */
data class SettingsSlotParams(
    val compact: Boolean,
    val expanded: Boolean,
)

/** Settings destination slot injected by the host; owns the settings ViewModel and UI. */
typealias SettingsContent = @Composable (SettingsSlotParams) -> Unit

/** Download/favorite side effects for gallery card long-press menus; favorite returns false when signed out. */
data class GalleryCardMenuCallbacks(
    val onDownload: (GallerySummary) -> Unit = {},
    val onFavorite: (GallerySummary) -> Boolean = { false },
    val message: GalleryCardMenuMessage? = null,
    val onDismissMessage: () -> Unit = {},
)

private data class EmakiSlots(
    val gallery: GalleryContent,
    val search: SearchContent,
    val detail: DetailContent,
    val comments: CommentsContent,
    val preview: PreviewContent,
    val account: AccountContent,
    val webLogin: WebLoginContent,
    val library: LibraryContent,
    val subscriptions: SubscriptionsContent,
    val popular: PopularContent,
    val topList: TopListContent,
    val reader: ReaderContent,
    val downloads: DownloadsContent,
    val settings: SettingsContent,
)

private data class EmakiNavActions(
    val onOpenGallery: (GallerySummary) -> Unit,
    val onOpenGalleryDetail: (GallerySummary) -> Unit,
    val onOpenGalleryRef: (Long, String, String) -> Unit,
    val onOpenReader: (GalleryDetail) -> Unit,
    val onOpenReaderRef: (Long, String, String, Int?) -> Unit,
    val onOpenComments: (Long, String, String) -> Unit,
    val onOpenPreview: (Long, String, String) -> Unit,
    val onOpenLogin: () -> Unit,
    val onOpenDownloads: () -> Unit,
    val onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit,
    val onBack: () -> Unit,
    val onOpenWebLogin: () -> Unit,
    val onOpenSearchTag: (String) -> Unit,
)

// The ten-item navigation rail needs roughly 620dp of vertical space; below this threshold the
// shell switches to the compact left drawer.
private val WIDE_SHORT_RAIL_MIN_HEIGHT = 640.dp

@Composable
fun EmakiApp(
    widthSizeClass: WindowWidthSizeClass,
    galleryContent: GalleryContent,
    searchContent: SearchContent,
    detailContent: DetailContent,
    commentsContent: CommentsContent,
    previewContent: PreviewContent,
    accountContent: AccountContent,
    webLoginContent: WebLoginContent,
    libraryContent: LibraryContent,
    modifier: Modifier = Modifier,
    subscriptionsContent: SubscriptionsContent = {},
    popularContent: PopularContent = {},
    topListContent: TopListContent = {},
    readerContent: ReaderContent = {},
    downloadsContent: DownloadsContent = {},
    settingsContent: SettingsContent = {},
    cardMenuCallbacks: GalleryCardMenuCallbacks = GalleryCardMenuCallbacks(),
    deepLink: GalleryDeepLink? = null,
    deepLinkGeneration: Int = 0,
) {
    val compact = widthSizeClass == WindowWidthSizeClass.Compact
    val expanded = widthSizeClass == WindowWidthSizeClass.Expanded
    // A wide-but-short window (landscape ultra-wide phone / resized desktop window) cannot fit the
    // nine-item navigation rail; keep the width-based content layouts but fall back to the compact
    // bottom navigation (five items + More) when the window is shorter than the rail needs.
    val windowHeight = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp()
    }
    val navigationCompact = compact || windowHeight < WIDE_SHORT_RAIL_MIN_HEIGHT
    val initialDeepLink = remember { deepLink }
    val initialKeys: Array<NavKey> = remember {
        buildList<NavKey> {
            add(EmakiNavKey.Gallery)
            initialDeepLink?.let { add(EmakiNavKey.GalleryDetail(it.gid, it.token, "")) }
        }.toTypedArray()
    }
    val backStack: NavBackStack<NavKey> = rememberNavBackStack(*initialKeys)
    val currentKey: EmakiNavKey = (backStack.lastOrNull() as? EmakiNavKey) ?: EmakiNavKey.Gallery
    val topLevelKey: EmakiNavKey = when (currentKey) {
        is EmakiNavKey.GalleryDetail,
        is EmakiNavKey.Search,
        is EmakiNavKey.Reader,
        is EmakiNavKey.GalleryComments,
        is EmakiNavKey.GalleryPreview,
        -> {
            // Keep the navigation suite highlighting the top-level entry that opened the pushed flow
            // (e.g. GalleryDetail opened from Favorites keeps 收藏 selected).
            val origin = backStack.asReversed().drop(1).firstOrNull { key ->
                key is EmakiNavKey &&
                    key !is EmakiNavKey.GalleryDetail &&
                    key !is EmakiNavKey.Search &&
                    key !is EmakiNavKey.Reader &&
                    key !is EmakiNavKey.GalleryComments &&
                    key !is EmakiNavKey.GalleryPreview &&
                    key != EmakiNavKey.WebLogin
            } as? EmakiNavKey
            origin ?: EmakiNavKey.Gallery
        }
        EmakiNavKey.WebLogin -> EmakiNavKey.Profile
        else -> currentKey
    }
    // Drawer navigation is only reachable from the nine top-level destinations (root entry);
    // pushed flows keep their own back/close leading icon instead of the drawer menu button.
    val onTopLevelDestination = backStack.size == 1 && currentKey in TopLevelNavKeys
    // Hot-start deep links (E8-04): only generation bumps after the initial composition push the
    // detail route, so rotating the activity or recomposing with the launch intent never re-opens it.
    LaunchedEffect(deepLinkGeneration) {
        val link = deepLink
        if (deepLinkGeneration > 0 && link != null) {
            while (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
            if (backStack.isEmpty()) {
                backStack.add(EmakiNavKey.Gallery)
            } else {
                backStack[0] = EmakiNavKey.Gallery
            }
            backStack.add(EmakiNavKey.GalleryDetail(link.gid, link.token, ""))
        }
    }
    val selectTopLevel: (EmakiNavKey) -> Unit = { key ->
        if (backStack.lastOrNull() != key) {
            while (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
            if (backStack.isEmpty()) {
                backStack.add(key)
            } else {
                backStack[backStack.lastIndex] = key
            }
        }
    }
    val openSecondary: (EmakiNavKey) -> Unit = { key ->
        if (backStack.lastOrNull() != key) {
            backStack.add(key)
        }
    }
    val onBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }
    val openGallery: (GallerySummary) -> Unit = { summary ->
        openSecondary(
            EmakiNavKey.GalleryDetail(
                gid = summary.gid,
                token = summary.token,
                title = summary.title,
            ),
        )
    }
    val openGalleryRef: (Long, String, String) -> Unit = { gid, token, title ->
        openSecondary(EmakiNavKey.GalleryDetail(gid = gid, token = token, title = title))
    }
    val readerRequestCounter = remember { longArrayOf(0L) }
    val nextReaderRequestId: () -> Long = { ++readerRequestCounter[0] }
    val openReaderRef: (Long, String, String, Int?) -> Unit = { gid, token, title, startPage ->
        openSecondary(
            EmakiNavKey.Reader(
                gid = gid,
                token = token,
                title = title,
                startPage = startPage,
                requestId = nextReaderRequestId(),
            ),
        )
    }
    val openSearchTag: (String) -> Unit = { tag ->
        openSecondary(EmakiNavKey.Search(initialQuery = tag))
    }
    val openReader: (GalleryDetail) -> Unit = { detail ->
        openReaderRef(detail.gid, detail.token, detail.title, null)
    }
    val openComments: (Long, String, String) -> Unit = { gid, token, title ->
        openSecondary(EmakiNavKey.GalleryComments(gid, token, title))
    }
    val openPreview: (Long, String, String) -> Unit = { gid, token, title ->
        openSecondary(EmakiNavKey.GalleryPreview(gid, token, title))
    }
    val openLogin: () -> Unit = { openSecondary(EmakiNavKey.Profile) }
    val openWebLogin: () -> Unit = { openSecondary(EmakiNavKey.WebLogin) }
    val openDownloads: () -> Unit = { selectTopLevel(EmakiNavKey.Downloads) }
    val onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit = { summary, action ->
        when (action) {
            GalleryCardMenuAction.READ ->
                openReaderRef(summary.gid, summary.token, summary.title, null)
            GalleryCardMenuAction.DOWNLOAD -> cardMenuCallbacks.onDownload(summary)
            GalleryCardMenuAction.FAVORITE -> if (!cardMenuCallbacks.onFavorite(summary)) openLogin()
        }
    }
    val slots = EmakiSlots(
        gallery = galleryContent,
        search = searchContent,
        detail = detailContent,
        comments = commentsContent,
        preview = previewContent,
        account = accountContent,
        webLogin = webLoginContent,
        library = libraryContent,
        subscriptions = subscriptionsContent,
        popular = popularContent,
        topList = topListContent,
        reader = readerContent,
        downloads = downloadsContent,
        settings = settingsContent,
    )
    val navActions = EmakiNavActions(
        onOpenGallery = openGallery,
        onOpenGalleryDetail = openGallery,
        onOpenGalleryRef = openGalleryRef,
        onOpenReader = openReader,
        onOpenReaderRef = openReaderRef,
        onOpenComments = openComments,
        onOpenPreview = openPreview,
        onOpenLogin = openLogin,
        onOpenDownloads = openDownloads,
        onCardMenuAction = onCardMenuAction,
        onBack = onBack,
        onOpenWebLogin = openWebLogin,
        onOpenSearchTag = openSearchTag,
    )

    val readerActive = currentKey is EmakiNavKey.Reader
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FolioTheme.colors.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (readerActive) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            EmakiNavigationSuite(
                items = RailNavItems,
                selectedKey = topLevelKey,
                onSelect = selectTopLevel,
                compact = navigationCompact,
                modifier = Modifier.fillMaxSize(),
                topLevelDestination = onTopLevelDestination,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FolioTheme.colors.background),
                ) {
                    NavDisplay(
                        backStack = backStack,
                        modifier = Modifier.fillMaxSize(),
                        onBack = onBack,
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                        ),
                        entryProvider = { key ->
                            val emakiKey = key as? EmakiNavKey ?: EmakiNavKey.Gallery
                            val showBack = backStack.size > 1
                            NavEntry(key = key, contentKey = emakiKey.routeId) {
                                EmakiDestinationContent(
                                    key = emakiKey,
                                    compact = compact,
                                    expanded = expanded,
                                    showBack = showBack,
                                    slots = slots,
                                    actions = navActions,
                                )
                            }
                        },
                    )
                    val cardMessage = cardMenuCallbacks.message
                    val cardToast = cardMessage?.let { galleryCardActionToastMessage(it) }
                    FolioToastHost(
                        message = cardToast,
                        placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
                        onDismiss = cardMenuCallbacks.onDismissMessage,
                    )
                }
            }
        }
        if (currentKey is EmakiNavKey.Reader) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FolioTheme.colors.background)
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .testTag("reader_overlay"),
            ) {
                slots.reader(
                    ReaderSlotParams(
                        gid = currentKey.gid,
                        token = currentKey.token,
                        title = currentKey.title,
                        startPage = currentKey.startPage,
                        onBack = onBack,
                        requestId = currentKey.requestId,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EmakiDestinationContent(
    key: EmakiNavKey,
    compact: Boolean,
    expanded: Boolean,
    showBack: Boolean,
    slots: EmakiSlots,
    actions: EmakiNavActions,
) {
    when (key) {
        EmakiNavKey.Gallery -> slots.gallery(
            compact,
            expanded,
            actions.onOpenGallery,
            actions.onCardMenuAction,
        )
        is EmakiNavKey.GalleryDetail -> slots.detail(
            DetailSlotParams(
                gid = key.gid,
                token = key.token,
                fallbackTitle = key.title,
                compact = compact,
                wide = expanded,
                onBack = actions.onBack,
                onOpenReader = actions.onOpenReader,
                onOpenComments = actions.onOpenComments,
                onOpenPreview = actions.onOpenPreview,
                onOpenReaderAtPage = { page ->
                    actions.onOpenReaderRef(key.gid, key.token, key.title, page)
                },
                onOpenLogin = actions.onOpenLogin,
                onOpenDownloads = actions.onOpenDownloads,
                onOpenSearch = actions.onOpenSearchTag,
            ),
        )
        is EmakiNavKey.Search -> slots.search(
            compact,
            expanded,
            actions.onOpenGalleryDetail,
            actions.onBack,
            actions.onCardMenuAction,
            key.initialQuery,
        )
        is EmakiNavKey.GalleryComments -> slots.comments(
            CommentsSlotParams(
                gid = key.gid,
                token = key.token,
                title = key.title,
                compact = compact,
                expanded = expanded,
                onBack = actions.onBack,
                onOpenLogin = actions.onOpenLogin,
            ),
        )
        is EmakiNavKey.GalleryPreview -> slots.preview(
            PreviewSlotParams(
                gid = key.gid,
                token = key.token,
                title = key.title,
                compact = compact,
                expanded = expanded,
                onBack = actions.onBack,
                onOpenReader = { page ->
                    actions.onOpenReaderRef(key.gid, key.token, key.title, page)
                },
            ),
        )
        is EmakiNavKey.Reader -> Box(modifier = Modifier.fillMaxSize())
        EmakiNavKey.Profile -> slots.account(
            AccountSlotParams(
                compact = compact,
                expanded = expanded,
                showBack = showBack,
                onBack = actions.onBack,
                onOpenWebLogin = actions.onOpenWebLogin,
            ),
        )
        EmakiNavKey.WebLogin -> slots.webLogin(
            WebLoginSlotParams(
                compact = compact,
                onClose = actions.onBack,
            ),
        )
        EmakiNavKey.Favorites -> slots.library(
            LibrarySlotParams(
                initialTab = LibraryTab.FAVORITES,
                compact = compact,
                expanded = expanded,
                onOpenGallery = actions.onOpenGalleryDetail,
                onOpenDetail = actions.onOpenGalleryRef,
                onOpenReader = actions.onOpenReaderRef,
                onOpenLogin = actions.onOpenLogin,
            ),
        )
        EmakiNavKey.History -> slots.library(
            LibrarySlotParams(
                initialTab = LibraryTab.HISTORY,
                compact = compact,
                expanded = expanded,
                onOpenGallery = actions.onOpenGalleryDetail,
                onOpenDetail = actions.onOpenGalleryRef,
                onOpenReader = actions.onOpenReaderRef,
                onOpenLogin = actions.onOpenLogin,
            ),
        )
        EmakiNavKey.Bookmarks -> slots.library(
            LibrarySlotParams(
                initialTab = LibraryTab.BOOKMARKS,
                compact = compact,
                expanded = expanded,
                onOpenGallery = actions.onOpenGalleryDetail,
                onOpenDetail = actions.onOpenGalleryRef,
                onOpenReader = actions.onOpenReaderRef,
                onOpenLogin = actions.onOpenLogin,
            ),
        )
        EmakiNavKey.Subscriptions -> slots.subscriptions(
            SubscriptionsSlotParams(
                compact = compact,
                expanded = expanded,
                onOpenGallery = actions.onOpenGalleryDetail,
                onOpenTag = actions.onOpenSearchTag,
                onOpenLogin = actions.onOpenLogin,
            ),
        )
        EmakiNavKey.Popular -> slots.popular(
            PopularSlotParams(
                compact = compact,
                expanded = expanded,
                onOpenGallery = actions.onOpenGalleryDetail,
            ),
        )
        EmakiNavKey.TopList -> slots.topList(
            TopListSlotParams(
                compact = compact,
                expanded = expanded,
                onOpenGallery = actions.onOpenGalleryDetail,
                onOpenDetail = actions.onOpenGalleryRef,
            ),
        )
        EmakiNavKey.Downloads -> slots.downloads(
            DownloadsSlotParams(
                compact = compact,
                expanded = expanded,
                onOpenGallery = actions.onOpenGalleryRef,
                onOpenReader = actions.onOpenReaderRef,
            ),
        )
        EmakiNavKey.Settings -> slots.settings(
            SettingsSlotParams(
                compact = compact,
                expanded = expanded,
            ),
        )
    }
}

