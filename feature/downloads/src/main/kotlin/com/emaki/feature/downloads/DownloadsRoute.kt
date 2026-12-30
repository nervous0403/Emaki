package com.emaki.feature.downloads

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import java.io.IOException

@Composable
fun DownloadsRoute(
    viewModel: DownloadsViewModel,
    onOpenGallery: (Long, String, String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
    onOpenReader: (Long, String, String, Int?) -> Unit = { _, _, _, _ -> },
    fileActions: DownloadFileActions? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = !expanded && state.openedDetailEntry() != null) {
        viewModel.closeDetail()
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    val platformActions = fileActions ?: remember(context) { AndroidDownloadFileActions(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) viewModel.onNotificationPermissionDenied()
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val displayName = queryDisplayName(context, uri)
            viewModel.importArchive(displayName) {
                context.contentResolver.openInputStream(uri)
                    ?: throw IOException("import_stream_unavailable")
            }
        }
    }
    val requestNotificationsIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val taskActionClick: (DownloadTask) -> Unit = { task ->
        if (task.status == DownloadTaskStatus.QUEUED ||
            task.status == DownloadTaskStatus.PAUSED ||
            task.status == DownloadTaskStatus.FAILED
        ) {
            requestNotificationsIfNeeded()
        }
        viewModel.onTaskActionClick(task)
    }
    val startSelected: () -> Unit = {
        requestNotificationsIfNeeded()
        viewModel.startSelected()
    }
    val actions = DownloadsActions(
        onOpenSort = viewModel::openSortMenu,
        onDismissSort = viewModel::dismissSortMenu,
        onSelectSort = viewModel::selectSort,
        onOpenMore = viewModel::openMore,
        onDismissMore = viewModel::dismissMore,
        onSelectTab = viewModel::selectTab,
        onSelectLabel = viewModel::selectLabel,
        onKeywordChange = viewModel::onKeywordChange,
        onSearchSubmit = viewModel::submitSearch,
        onSearchClear = viewModel::clearSearch,
        onTaskClick = viewModel::onTaskClick,
        onTaskActionClick = taskActionClick,
        onTaskLongPress = viewModel::onTaskLongPress,
        onEnterSelection = viewModel::enterSelectionMode,
        onExitSelection = viewModel::exitSelection,
        onSelectAll = viewModel::selectAll,
        onClearSelection = viewModel::clearSelection,
        onStartSelected = startSelected,
        onPauseSelected = viewModel::pauseSelected,
        onRequestDeleteSelected = viewModel::requestDeleteSelected,
        onDismissDeleteConfirm = viewModel::dismissDeleteConfirm,
        onConfirmDeleteSelected = viewModel::confirmDeleteSelected,
        onRequestMoveSelected = viewModel::requestMoveSelected,
        onDismissMove = viewModel::dismissMoveDialog,
        onSelectMoveTarget = viewModel::selectMoveTarget,
        onConfirmMoveSelected = viewModel::confirmMoveSelected,
        onShuffleQueued = viewModel::shuffleQueued,
        onOpenReorder = viewModel::openReorder,
        onCancelReorder = viewModel::cancelReorder,
        onMoveReorder = viewModel::moveReorder,
        onConfirmReorder = viewModel::confirmReorder,
        onOpenLabelManager = viewModel::openLabelManager,
        onDismissLabelManager = viewModel::dismissLabelManager,
        onStartCreateLabel = viewModel::startCreateLabel,
        onStartRenameLabel = viewModel::startRenameLabel,
        onLabelDraftChange = viewModel::onLabelDraftChange,
        onCancelLabelEditor = viewModel::cancelLabelEditor,
        onSubmitLabelEditor = viewModel::submitLabelEditor,
        onRequestDeleteLabel = viewModel::requestDeleteLabel,
        onDismissDeleteLabel = viewModel::dismissDeleteLabel,
        onConfirmDeleteLabel = viewModel::confirmDeleteLabel,
        onMoveLabelUp = viewModel::moveLabelUp,
        onMoveLabelDown = viewModel::moveLabelDown,
        onOpenRenameTask = viewModel::openRenameTask,
        onTaskRenameDraftChange = viewModel::onTaskRenameDraftChange,
        onDismissTaskRename = viewModel::dismissTaskRename,
        onSubmitTaskRename = viewModel::submitTaskRename,
        onOpenGallery = { task -> onOpenGallery(task.gid, task.token, task.title) },
        onDetailBack = viewModel::closeDetail,
        onDetailOpenReader = { task -> onOpenReader(task.gid, task.token, task.title, null) },
        onDetailOpenReaderAtPage = { task, page -> onOpenReader(task.gid, task.token, task.title, page) },
        onDetailStop = { viewModel.stopActiveTask() },
        onDetailOpenDirectory = { task ->
            val files = DownloadDetailPresenter.shareableFiles(state.detailPages)
            if (platformActions.openDirectory(task, files) != DownloadFileActionResult.OPENED) {
                val fallback = DownloadDetailPresenter.saveLocation(task, state.detailPages)
                    ?: resources.getString(
                        R.string.downloads_detail_storage_private,
                        DownloadStorageNaming.folderName(task.id),
                    )
                viewModel.onDirectoryUnavailable(fallback)
            }
        },
        onDetailShare = { task ->
            val files = DownloadDetailPresenter.shareableFiles(state.detailPages)
            if (platformActions.shareFiles(task, files) == DownloadFileActionResult.SHARED) {
                viewModel.onFilesShared(files.size)
            } else {
                viewModel.onShareUnavailable()
            }
        },
        onDetailDelete = { task -> viewModel.requestSingleDelete(task.id) },
        onDetailRetryPage = viewModel::retryDetailPage,
        onDismissSingleDelete = viewModel::dismissSingleDelete,
        onConfirmSingleDelete = viewModel::confirmSingleDelete,
        onOpenImport = {
            viewModel.dismissMore()
            importLauncher.launch(arrayOf("*/*"))
        },
        onDismissNotice = viewModel::dismissNotice,
    )
    DownloadsScreen(
        state = state,
        actions = actions,
        modifier = modifier,
        compact = compact,
        expanded = expanded,
    )
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        cursor.getString(index)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "import.zip"
}
