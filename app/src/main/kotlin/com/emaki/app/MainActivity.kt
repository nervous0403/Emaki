package com.emaki.app

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emaki.app.lock.BiometricAppLockAuthenticator
import com.emaki.app.navigation.DeepLinkParser
import com.emaki.app.navigation.GalleryDeepLink
import com.emaki.app.startup.AppGate
import com.emaki.app.startup.AppRootViewModel
import com.emaki.app.ui.AppLocale
import com.emaki.app.ui.DailyEventDialog
import com.emaki.app.ui.EmakiApp
import com.emaki.app.ui.EmakiRoot
import com.emaki.app.ui.GalleryCardMenuCallbacks
import com.emaki.app.ui.toFolioThemeMode
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.components.FolioGalleryDisplaySettings
import com.emaki.core.designsystem.components.LocalFolioGalleryDisplaySettings
import com.emaki.domain.event.DailyEventNotifier
import com.emaki.domain.event.DailyEventRepository
import com.emaki.feature.account.AccountRoute
import com.emaki.feature.account.AccountViewModel
import com.emaki.feature.account.WebLoginRoute
import com.emaki.feature.account.WebLoginViewModel
import com.emaki.feature.downloads.DownloadsRoute
import com.emaki.feature.downloads.DownloadsViewModel
import com.emaki.feature.gallery.GalleryCardActionViewModel
import com.emaki.feature.gallery.GalleryCommentsRoute
import com.emaki.feature.gallery.GalleryCommentsViewModel
import com.emaki.feature.gallery.GalleryDetailCallbacks
import com.emaki.feature.gallery.GalleryDetailRoute
import com.emaki.feature.gallery.GalleryDetailViewModel
import com.emaki.feature.gallery.GalleryPreviewRoute
import com.emaki.feature.gallery.GalleryPreviewViewModel
import com.emaki.feature.gallery.GalleryRoute
import com.emaki.feature.gallery.GalleryViewModel
import com.emaki.feature.gallery.SearchRoute
import com.emaki.feature.gallery.SearchViewModel
import com.emaki.feature.library.BookmarksViewModel
import com.emaki.feature.library.HistoryViewModel
import com.emaki.feature.library.LibraryRoute
import com.emaki.feature.library.FavoritesViewModel
import com.emaki.feature.library.PopularRoute
import com.emaki.feature.library.PopularViewModel
import com.emaki.feature.library.SubscriptionsRoute
import com.emaki.feature.library.SubscriptionsViewModel
import com.emaki.feature.library.TopListRoute
import com.emaki.feature.library.TopListViewModel
import com.emaki.feature.onboarding.OnboardingRoute
import com.emaki.feature.onboarding.OnboardingViewModel
import com.emaki.feature.reader.ReaderRoute
import com.emaki.feature.settings.SettingsRoute
import com.emaki.feature.settings.SettingsViewModel
import com.emaki.feature.reader.ReaderViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val appRootViewModel: AppRootViewModel by viewModels()
    private val onboardingViewModel: OnboardingViewModel by viewModels()
    private val galleryViewModel: GalleryViewModel by viewModels()
    private val searchViewModel: SearchViewModel by viewModels()
    private val galleryDetailViewModel: GalleryDetailViewModel by viewModels()
    private val galleryCommentsViewModel: GalleryCommentsViewModel by viewModels()
    private val galleryPreviewViewModel: GalleryPreviewViewModel by viewModels()
    private val galleryCardActionViewModel: GalleryCardActionViewModel by viewModels()
    private val accountViewModel: AccountViewModel by viewModels()
    private val webLoginViewModel: WebLoginViewModel by viewModels()
    private val favoritesViewModel: FavoritesViewModel by viewModels()
    private val historyViewModel: HistoryViewModel by viewModels()
    private val bookmarksViewModel: BookmarksViewModel by viewModels()
    private val subscriptionsViewModel: SubscriptionsViewModel by viewModels()
    private val popularViewModel: PopularViewModel by viewModels()
    private val topListViewModel: TopListViewModel by viewModels()
    private val readerViewModel: ReaderViewModel by viewModels()
    private val downloadsViewModel: DownloadsViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    @Inject
    lateinit var appLockAuthenticator: BiometricAppLockAuthenticator

    @Inject
    lateinit var dailyEventRepository: DailyEventRepository

    @Inject
    lateinit var dailyEventNotifier: DailyEventNotifier

    // E8-04: cold-start deep links are read once in onCreate (initial back stack); hot-start
    // deep links arrive via onNewIntent and bump deepLinkGeneration so EmakiApp pushes the detail
    // route. Invalid links are rejected by DeepLinkParser and leave the current screen untouched.
    private var pendingDeepLink by mutableStateOf<GalleryDeepLink?>(null)
    private var deepLinkGeneration by mutableIntStateOf(0)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appLockAuthenticator.attach(this)
        enableEdgeToEdge()
        pendingDeepLink = DeepLinkParser.parseGallery(intent?.data)
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val rootState by appRootViewModel.uiState.collectAsStateWithLifecycle()
            val cardMenuMessage by galleryCardActionViewModel.message.collectAsState()
            val dailyEvent by dailyEventNotifier.event.collectAsStateWithLifecycle()
            var startupDailyEventChecked by remember { mutableStateOf(false) }
            LaunchedEffect(rootState.gate) {
                if (rootState.gate == AppGate.READY && !startupDailyEventChecked) {
                    startupDailyEventChecked = true
                    dailyEventRepository.fetchNewsEvent()
                }
            }
            val baseContext = LocalContext.current
            val localizedContext = remember(baseContext, rootState.language) {
                AppLocale.configuredContext(baseContext, rootState.language)
            }
            val localizedResources = localizedContext.resources
            SideEffect { AppLocale.applyDefaultLocale(rootState.language) }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalResources provides localizedResources,
                LocalConfiguration provides localizedResources.configuration,
                // Keep activity-compose owners explicit: LocalContext is wrapped for in-app
                // language, and activity-compose otherwise resolves these from LocalContext.
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
                LocalLayoutDirection provides if (
                    localizedResources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
                ) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                },
            ) {
                EmakiTheme(themeMode = rootState.themeMode.toFolioThemeMode()) {
                CompositionLocalProvider(
                    LocalFolioGalleryDisplaySettings provides FolioGalleryDisplaySettings(
                        titleLines = rootState.galleryTitleLines,
                        columns = rootState.galleryColumns,
                    ),
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                EmakiRoot(
                    state = rootState,
                    onUnlock = appRootViewModel::authenticate,
                    onboardingContent = {
                        OnboardingRoute(
                            viewModel = onboardingViewModel,
                            onExitApp = { finish() },
                            compact = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Compact,
                        )
                    },
                ) {
                    EmakiApp(
                        widthSizeClass = windowSizeClass.widthSizeClass,
                        galleryContent = { compact, expanded, onOpenGallery, onCardMenuAction ->
                            GalleryRoute(
                                viewModel = galleryViewModel,
                                searchViewModel = searchViewModel,
                                compact = compact,
                                expanded = expanded,
                                onOpenGallery = onOpenGallery,
                                onCardMenuAction = onCardMenuAction,
                            )
                        },
                        searchContent = { compact, expanded, onOpenGallery, onExit, onCardMenuAction, initialQuery ->
                            SearchRoute(
                                viewModel = searchViewModel,
                                compact = compact,
                                expanded = expanded,
                                onOpenGallery = onOpenGallery,
                                onExit = onExit,
                                onCardMenuAction = onCardMenuAction,
                                initialQuery = initialQuery,
                            )
                        },
                        detailContent = { params ->
                            GalleryDetailRoute(
                                viewModel = galleryDetailViewModel,
                                gid = params.gid,
                                token = params.token,
                                callbacks = GalleryDetailCallbacks(
                                    onBack = params.onBack,
                                    onOpenReader = params.onOpenReader,
                                    onOpenComments = { detail ->
                                        params.onOpenComments(detail.gid, detail.token, detail.title)
                                    },
                                    onOpenPreview = { detail ->
                                        params.onOpenPreview(detail.gid, detail.token, detail.title)
                                    },
                                    onOpenReaderAtPage = params.onOpenReaderAtPage,
                                    onLoginRequired = params.onOpenLogin,
                                    onUploaderBlocked = {
                                        galleryViewModel.refresh()
                                        searchViewModel.refresh()
                                    },
                                    onOpenDownloads = params.onOpenDownloads,
                                    onOpenSearch = params.onOpenSearch,
                                    onOpenGalleryLink = params.onOpenGalleryLink,
                                ),
                                fallbackTitle = params.fallbackTitle,
                                compact = params.compact,
                                wide = params.wide,
                            )
                        },
                        commentsContent = { params ->
                            GalleryCommentsRoute(
                                viewModel = galleryCommentsViewModel,
                                gid = params.gid,
                                token = params.token,
                                title = params.title,
                                onBack = params.onBack,
                                onLoginRequired = params.onOpenLogin,
                                onOpenGallery = params.onOpenGalleryLink,
                                compact = params.compact,
                                expanded = params.expanded,
                            )
                        },
                        previewContent = { params ->
                            GalleryPreviewRoute(
                                viewModel = galleryPreviewViewModel,
                                gid = params.gid,
                                token = params.token,
                                title = params.title,
                                onBack = params.onBack,
                                compact = params.compact,
                                expanded = params.expanded,
                                onOpenReader = params.onOpenReader,
                            )
                        },
                        accountContent = { params ->
                            AccountRoute(
                                viewModel = accountViewModel,
                                onBack = params.onBack,
                                onOpenWebLogin = params.onOpenWebLogin,
                                compact = params.compact,
                                expanded = params.expanded,
                                showBack = params.showBack,
                            )
                        },
                        webLoginContent = { params ->
                            WebLoginRoute(
                                viewModel = webLoginViewModel,
                                onClose = params.onClose,
                                compact = params.compact,
                            )
                        },
                        libraryContent = { params ->
                            LibraryRoute(
                                favoritesViewModel = favoritesViewModel,
                                historyViewModel = historyViewModel,
                                bookmarksViewModel = bookmarksViewModel,
                                onOpenGallery = params.onOpenGallery,
                                onOpenDetail = params.onOpenDetail,
                                onOpenReader = params.onOpenReader,
                                onOpenLogin = params.onOpenLogin,
                                initialTab = params.initialTab,
                                compact = params.compact,
                                expanded = params.expanded,
                            )
                        },
                        subscriptionsContent = { params ->
                            SubscriptionsRoute(
                                viewModel = subscriptionsViewModel,
                                compact = params.compact,
                                expanded = params.expanded,
                                onOpenGallery = params.onOpenGallery,
                                onOpenTag = params.onOpenTag,
                                onOpenLogin = params.onOpenLogin,
                            )
                        },
                        popularContent = { params ->
                            PopularRoute(
                                viewModel = popularViewModel,
                                compact = params.compact,
                                expanded = params.expanded,
                                onOpenGallery = params.onOpenGallery,
                            )
                        },
                        topListContent = { params ->
                            TopListRoute(
                                viewModel = topListViewModel,
                                compact = params.compact,
                                expanded = params.expanded,
                                onOpenGallery = params.onOpenGallery,
                                onOpenDetail = params.onOpenDetail,
                            )
                        },
                        readerContent = { params ->
                            ReaderRoute(
                                viewModel = readerViewModel,
                                gid = params.gid,
                                token = params.token,
                                title = params.title,
                                startPage = params.startPage,
                                onBack = params.onBack,
                                requestId = params.requestId,
                            )
                        },
                        downloadsContent = { params ->
                            DownloadsRoute(
                                viewModel = downloadsViewModel,
                                onOpenGallery = params.onOpenGallery,
                                onOpenReader = params.onOpenReader,
                                compact = params.compact,
                                expanded = params.expanded,
                            )
                        },
                        settingsContent = { params ->
                            SettingsRoute(
                                viewModel = settingsViewModel,
                                appVersionName = BuildConfig.VERSION_NAME,
                                appVersionCode = BuildConfig.VERSION_CODE,
                                isDebugBuild = BuildConfig.DEBUG,
                                compact = params.compact,
                                expanded = params.expanded,
                            )
                        },
                        cardMenuCallbacks = GalleryCardMenuCallbacks(
                            onDownload = galleryCardActionViewModel::download,
                            onFavorite = galleryCardActionViewModel::favorite,
                            message = cardMenuMessage,
                            onDismissMessage = galleryCardActionViewModel::dismissMessage,
                        ),
                        deepLink = pendingDeepLink,
                        deepLinkGeneration = deepLinkGeneration,
                    )
                }
                if (rootState.gate == AppGate.READY) {
                    dailyEvent?.let { event ->
                        DailyEventDialog(
                            event = event,
                            onDismiss = dailyEventNotifier::dismiss,
                        )
                    }
                }
                }
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val parsed = DeepLinkParser.parseGallery(intent.data)
        if (parsed != null) {
            pendingDeepLink = parsed
            deepLinkGeneration += 1
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (readerViewModel.shouldConsumeVolumeKey(keyCode)) {
                if (event?.repeatCount == 0) readerViewModel.handleVolumeKey(keyCode)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (readerViewModel.shouldConsumeVolumeKey(keyCode)) return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onPause() {
        super.onPause()
        // Mask the recents preview while backgrounded when the security lock is enabled.
        if (appRootViewModel.uiState.value.securityLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onResume() {
        super.onResume()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            appRootViewModel.onAppBackgrounded()
        }
    }
}
