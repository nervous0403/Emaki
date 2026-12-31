package com.emaki.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    appVersionName: String,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
    appVersionCode: Int = 0,
    isDebugBuild: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupTo { payload ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                            output.write(payload.toByteArray(Charsets.UTF_8))
                            true
                        } ?: false
                    }.getOrDefault(false)
                }
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = queryDisplayName(context, uri)
            val text = readBackupText(context, uri)
            viewModel.openBackupImport(text, fileName)
        }
    }
    val storageTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.prepareStorageMigration(uri.toString())
        }
    }

    BackHandler(enabled = state.searchOpen) {
        viewModel.closeSearch()
    }
    BackHandler(enabled = !expanded && !state.searchOpen && state.openCategory != null) {
        viewModel.backToHome()
    }

    val actions = SettingsActions(
        onSelectCategory = viewModel::selectCategory,
        onOpenCategory = { category -> viewModel.openCategory(category) },
        onBackToHome = viewModel::backToHome,
        onSelectTheme = viewModel::selectTheme,
        onSelectLanguage = viewModel::selectLanguage,
        onSetGalleryTitleLines = viewModel::setGalleryTitleLines,
        onSetGalleryColumns = viewModel::setGalleryColumns,
        onSelectTagDisplayMode = viewModel::selectTagDisplayMode,
        onSetPageTurningMode = viewModel::setPageTurningMode,
        onSetPageTurnAnimation = viewModel::setPageTurnAnimation,
        onSetScaleMode = viewModel::setScaleMode,
        onSetDirection = viewModel::setDirection,
        onScrubBrightness = viewModel::setBrightness,
        onSetBrightness = viewModel::setBrightness,
        onSetKeepScreenOn = viewModel::setKeepScreenOn,
        onSetShowStatusBar = viewModel::setShowStatusBar,
        onSetVolumeKeysTurnPage = viewModel::setVolumeKeysTurnPage,
        onSetPreloadNextPage = viewModel::setPreloadNextPage,
        onSetCacheLimitMb = viewModel::setCacheLimitMb,
        onSetAutoTurnEnabled = viewModel::setAutoTurnEnabled,
        onSetAutoTurnIntervalSeconds = viewModel::setAutoTurnIntervalSeconds,
        onDecrementConcurrency = viewModel::decrementConcurrency,
        onIncrementConcurrency = viewModel::incrementConcurrency,
        onOpenLabelPicker = viewModel::openLabelPicker,
        onDismissLabelPicker = viewModel::dismissLabelPicker,
        onSelectDefaultLabel = viewModel::selectDefaultLabel,
        onResetCategory = viewModel::resetCategory,
        onOpenSearch = viewModel::openSearch,
        onCloseSearch = viewModel::closeSearch,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onSelectSearchResult = viewModel::selectSearchResult,
        onScrollTargetConsumed = viewModel::consumeScrollTarget,
        onDismissNotice = viewModel::dismissNotice,
        onSelectSite = viewModel::selectSite,
        onSelectImageSource = viewModel::selectImageSource,
        onSetDohEnabled = viewModel::setDohEnabled,
        onOpenDohEditor = viewModel::openDohEditor,
        onDohDraftChange = viewModel::onDohDraftChange,
        onDismissDohEditor = viewModel::dismissDohEditor,
        onSubmitDohEditor = viewModel::submitDohEditor,
        onSetProxyEnabled = viewModel::setProxyEnabled,
        onOpenProxyEditor = viewModel::openProxyEditor,
        onProxyHostChange = viewModel::onProxyHostChange,
        onProxyPortChange = viewModel::onProxyPortChange,
        onDismissProxyEditor = viewModel::dismissProxyEditor,
        onSubmitProxyEditor = viewModel::submitProxyEditor,
        onSetBuiltInHostsEnabled = viewModel::setBuiltInHostsEnabled,
        onSetHostsOverrideEnabled = viewModel::setHostsOverrideEnabled,
        onOpenHostsEditor = viewModel::openHostsEditor,
        onHostsDraftChange = viewModel::onHostsDraftChange,
        onDismissHostsEditor = viewModel::dismissHostsEditor,
        onSubmitHostsEditor = viewModel::submitHostsEditor,
        onRefreshDiagnostics = viewModel::refreshDiagnostics,
        onOpenExport = viewModel::openExport,
        onDismissExport = viewModel::dismissExport,
        onCopyExport = {
            state.exportPayload?.let { payload -> clipboard.setText(AnnotatedString(payload)) }
            viewModel.onExportCopied()
        },
        onOpenDiagnosticsExport = viewModel::openDiagnosticsExport,
        onDismissDiagnosticsExport = viewModel::dismissDiagnosticsExport,
        onCopyDiagnosticsExport = {
            state.diagnosticsExportPayload?.let { payload -> clipboard.setText(AnnotatedString(payload)) }
            viewModel.onDiagnosticsExportCopied()
        },
        onOpenImport = viewModel::openImport,
        onImportDraftChange = viewModel::onImportDraftChange,
        onDismissImport = viewModel::dismissImport,
        onSubmitImport = viewModel::submitImport,
        onRequestClearCache = viewModel::requestClearCache,
        onRequestClearHistory = viewModel::requestClearHistory,
        onSetVerboseLogging = viewModel::setVerboseLogging,
        onRequestBackupExport = {
            if (!state.backupBusy) {
                exportBackupLauncher.launch(viewModel.suggestedBackupFileName())
            }
        },
        onOpenBackupImport = {
            if (!state.backupBusy) importBackupLauncher.launch(arrayOf("*/*"))
        },
        onDismissBackupImport = viewModel::dismissBackupImport,
        onSubmitBackupImport = viewModel::submitBackupImport,
        onRefreshStorageUsage = viewModel::refreshStorageUsage,
        onRequestCleanOrphans = viewModel::requestCleanOrphans,
        onOpenNamingRulePicker = viewModel::openNamingRulePicker,
        onDismissNamingRulePicker = viewModel::dismissNamingRulePicker,
        onSelectNamingRule = viewModel::selectNamingRule,
        onRequestStorageMigration = { storageTreeLauncher.launch(null) },
        onDismissStorageMigration = viewModel::dismissStorageMigration,
        onConfirmStorageMigration = viewModel::confirmStorageMigration,
        onOpenBlockedUploaders = viewModel::openBlockedUploaders,
        onDismissBlockedUploaders = viewModel::dismissBlockedUploaders,
        onUnblockUploader = viewModel::unblockUploader,
        onRequestUnblockAllUploaders = viewModel::requestUnblockAllUploaders,
        onCheckUpdate = { viewModel.checkUpdate(appVersionName) },
        onDismissUpdateAvailable = viewModel::dismissUpdateAvailable,
        onOpenUrl = { url -> openExternalUrl(context, url) },
        onDismissConfirm = viewModel::dismissConfirm,
        onConfirmAction = viewModel::confirmAction,
    )

    SettingsScreen(
        state = state,
        actions = actions,
        appVersionName = appVersionName,
        appVersionCode = appVersionCode,
        isDebugBuild = isDebugBuild,
        compact = compact,
        expanded = expanded,
        modifier = modifier,
    )
}

private const val MAX_BACKUP_TEXT_BYTES = 32 * 1024 * 1024

private fun openExternalUrl(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun readBackupText(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > MAX_BACKUP_TEXT_BYTES) return@use null
            buffer.write(chunk, 0, read)
        }
        buffer.toString(Charsets.UTF_8.name())
    }
}.getOrNull()

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) cursor.getString(index)?.takeIf { it.isNotBlank() } else null
        } else {
            null
        }
    }
}.getOrNull()
