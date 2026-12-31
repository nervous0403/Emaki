package com.emaki.feature.reader

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emaki.core.common.result.AppResult
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_HUD_AUTO_HIDE_MILLIS = 4_500L
private const val DEFAULT_NOTICE_AUTO_DISMISS_MILLIS = 2_800L

@Composable
fun ReaderRoute(
    viewModel: ReaderViewModel,
    gid: Long,
    token: String,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    startPage: Int? = null,
    requestId: Long? = null,
    hudAutoHideMillis: Long = DEFAULT_HUD_AUTO_HIDE_MILLIS,
    noticeAutoDismissMillis: Long = DEFAULT_NOTICE_AUTO_DISMISS_MILLIS,
    imageExporter: ReaderImageExporter? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val window = view.context.findActivity()?.window
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val exporter = imageExporter ?: remember(context) {
        AndroidReaderImageExporter(context.applicationContext)
    }
    var pickerRequest by remember { mutableStateOf<ReaderExportRequest?>(null) }
    val createDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/*"),
    ) { uri ->
        val request = pickerRequest
        pickerRequest = null
        if (request != null) {
            if (uri == null) {
                viewModel.onExportResult(ReaderExportOutcome.Cancelled)
            } else {
                scope.launch {
                    val result = exporter.saveToDocument(uri, request.bytes, request.mimeType)
                    viewModel.onExportResult(
                        when (result) {
                            is AppResult.Success -> ReaderExportOutcome.Saved(viaPicker = true)
                            is AppResult.Failure -> ReaderExportOutcome.Failed(result.error)
                        },
                    )
                }
            }
        }
    }

    LaunchedEffect(gid, token, title, startPage, requestId) {
        viewModel.enter(gid, token, title, startPage, requestId)
    }
    DisposableEffect(gid, token) {
        onDispose { viewModel.exit() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppBackgrounded()
                    viewModel.flushProgress()
                }
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val exportRequest = state.exportRequest
    LaunchedEffect(exportRequest) {
        val request = exportRequest ?: return@LaunchedEffect
        // Consume before the exporter suspends; the work runs on the composition scope so clearing
        // the request (which changes this effect's key) does not cancel the in-flight save/share.
        viewModel.clearExportRequest()
        when (request.action) {
            ReaderExportAction.SAVE_ORIGINAL -> if (exporter.requiresDestinationPicker()) {
                pickerRequest = request
                createDocumentLauncher.launch(request.fileName)
            } else {
                scope.launch {
                    val outcome = when (
                        val result = exporter.saveToGallery(
                            request.bytes,
                            request.fileName,
                            request.mimeType,
                        )
                    ) {
                        is AppResult.Success -> ReaderExportOutcome.Saved(viaPicker = false)
                        is AppResult.Failure -> ReaderExportOutcome.Failed(result.error)
                    }
                    viewModel.onExportResult(outcome)
                }
            }
            ReaderExportAction.SHARE_ORIGINAL -> scope.launch {
                val outcome = when (
                    val result = exporter.share(
                        request.bytes,
                        request.fileName,
                        request.mimeType,
                    )
                ) {
                    is AppResult.Success -> ReaderExportOutcome.Shared
                    is AppResult.Failure -> ReaderExportOutcome.Failed(result.error)
                }
                viewModel.onExportResult(outcome)
            }
        }
    }
    DisposableEffect(view, state.reading.keepScreenOn) {
        val previous = view.keepScreenOn
        view.keepScreenOn = state.reading.keepScreenOn
        onDispose { view.keepScreenOn = previous }
    }
    val statusBarVisible = state.hudVisible && state.reading.showStatusBar
    DisposableEffect(window, statusBarVisible) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightStatusBars = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        if (statusBarVisible) {
            controller?.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            if (!statusBarVisible) controller?.show(WindowInsetsCompat.Type.statusBars())
            if (previousLightStatusBars != null) {
                controller?.isAppearanceLightStatusBars = previousLightStatusBars
            }
        }
    }
    LaunchedEffect(
        state.hudVisible,
        state.overlay,
        state.guideVisible,
        state.currentIndex,
        state.pagesState,
    ) {
        val ready = state.pagesState is ReaderPagesState.Ready
        if (ready && state.hudVisible && state.overlay == null && !state.guideVisible && hudAutoHideMillis > 0) {
            delay(hudAutoHideMillis)
            viewModel.hideHud()
        }
    }
    val notice = state.notice
    LaunchedEffect(notice) {
        if (notice != null && noticeAutoDismissMillis > 0) {
            delay(noticeAutoDismissMillis)
            viewModel.dismissNotice()
        }
    }
    BackHandler(enabled = state.guideVisible || state.overlay != null) {
        if (state.guideVisible) viewModel.dismissGuide() else viewModel.dismissOverlay()
    }

    val actions = ReaderActions(
        onBack = onBack,
        onRetryList = viewModel::retryList,
        onRetryPage = viewModel::retryPage,
        onTapZone = viewModel::onTapZone,
        onNextPage = viewModel::nextPage,
        onPreviousPage = viewModel::previousPage,
        onSeekPage = viewModel::goToPage,
        onToggleHud = viewModel::toggleHud,
        onToggleBookmark = viewModel::toggleBookmark,
        onEditBookmark = viewModel::openBookmarkEditor,
        onBookmarkColorSelect = viewModel::updateBookmarkDraftColor,
        onBookmarkNoteChange = viewModel::updateBookmarkDraftNote,
        onSaveBookmark = viewModel::saveBookmarkDraft,
        onOpenSettings = viewModel::openSettings,
        onOpenJump = viewModel::openJump,
        onOpenBrightness = viewModel::openBrightness,
        onOpenPageMenu = viewModel::openPageMenu,
        onDismissOverlay = viewModel::dismissOverlay,
        onConfirmJump = viewModel::confirmJump,
        onDismissGuide = viewModel::dismissGuide,
        onDismissNotice = viewModel::dismissNotice,
        onSetPageTurningMode = viewModel::setPageTurningMode,
        onSetPageTurnAnimation = viewModel::setPageTurnAnimation,
        onSetScaleMode = viewModel::setScaleMode,
        onSetDirection = viewModel::setDirection,
        onSetBrightness = viewModel::setBrightness,
        onSetKeepScreenOn = viewModel::setKeepScreenOn,
        onSetShowStatusBar = viewModel::setShowStatusBar,
        onSetVolumeKeysTurnPage = viewModel::setVolumeKeysTurnPage,
        onSetPreloadNextPage = viewModel::setPreloadNextPage,
        onSetSpreadFallback = viewModel::setSpreadFallback,
        onSetCacheLimitMb = viewModel::setCacheLimitMb,
        onSetAutoTurnEnabled = viewModel::setAutoTurnEnabled,
        onSetAutoTurnIntervalSeconds = viewModel::setAutoTurnIntervalSeconds,
        onToggleAutoTurn = viewModel::toggleAutoTurn,
        onSaveOriginal = viewModel::saveOriginal,
        onShareOriginal = viewModel::shareOriginal,
        onShowGuide = viewModel::showGuide,
        onToggleAnimation = viewModel::toggleAnimation,
        onRequestNeighborPage = viewModel::requestNeighborPage,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                viewModel.onViewportSizeChanged(
                    width = size.width,
                    height = size.height,
                    widthDp = with(density) { size.width.toDp().value.roundToInt() },
                    heightDp = with(density) { size.height.toDp().value.roundToInt() },
                )
            },
    ) {
        ReaderScreen(
            state = state,
            actions = actions,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
