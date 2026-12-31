package com.emaki.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.diagnostics.DiagnosticsPackageRepository
import com.emaki.domain.library.UploaderBlockRepository
import com.emaki.domain.maintenance.BackupImportOutcome
import com.emaki.domain.maintenance.BackupRepository
import com.emaki.domain.maintenance.DownloadMigrationRepository
import com.emaki.domain.maintenance.MaintenanceRepository
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkDiagnosticsRepository
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DohEndpointCheck
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkInputRules
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsGroup
import com.emaki.domain.settings.SettingsImportOutcome
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.SettingsTransferRepository
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.ThemeMode
import com.emaki.domain.update.AppUpdateRepository
import com.emaki.domain.update.AppVersionRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject

private data class SettingsSnapshot(
    val settings: AppSettings,
    val labels: List<DownloadLabel>,
    val diagnostics: NetworkDiagnostics,
    val blockedUploaders: List<String>,
)

/**
 * Drives the settings container: reads/writes every group through [SettingsRepository] so the
 * appearance theme, reader and download engine observe changes immediately from the same source.
 * Site/network edits are applied by the data-layer coordinator; diagnostics come from
 * [NetworkDiagnosticsRepository]; maintenance/transfer actions go through their domain contracts.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    downloadRepository: DownloadRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val diagnosticsRepository: NetworkDiagnosticsRepository,
    private val transferRepository: SettingsTransferRepository,
    private val backupRepository: BackupRepository,
    private val migrationRepository: DownloadMigrationRepository,
    private val uploaderBlockRepository: UploaderBlockRepository,
    private val diagnosticsPackageRepository: DiagnosticsPackageRepository,
    private val updateRepository: AppUpdateRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.settings,
                downloadRepository.observeLabels(),
                diagnosticsRepository.diagnostics,
                uploaderBlockRepository.observeBlocked(),
            ) { settings, labels, diagnostics, blockedUploaders ->
                SettingsSnapshot(settings, labels, diagnostics, blockedUploaders)
            }.collect { snapshot ->
                _uiState.update { state ->
                    state.copy(
                        appearance = snapshot.settings.appearance,
                        reading = snapshot.settings.reading,
                        download = snapshot.settings.download,
                        network = snapshot.settings.network,
                        advanced = snapshot.settings.advanced,
                        site = snapshot.settings.network.site,
                        labels = snapshot.labels,
                        diagnostics = snapshot.diagnostics,
                        blockedUploaders = snapshot.blockedUploaders,
                    )
                }
            }
        }
        refreshDiagnostics()
        refreshStorageUsage()
    }

    fun selectCategory(category: SettingsCategory) {
        _uiState.update { state ->
            state.copy(selectedCategory = category, pendingScrollTarget = null)
        }
        if (category == SettingsCategory.SITE_NETWORK) refreshDiagnostics()
        if (category == SettingsCategory.ADVANCED || category == SettingsCategory.DOWNLOAD) {
            refreshStorageUsage()
        }
    }

    fun openCategory(category: SettingsCategory, targetId: String? = null) {
        _uiState.update { state ->
            state.copy(
                selectedCategory = category,
                openCategory = category,
                pendingScrollTarget = targetId,
            )
        }
        if (category == SettingsCategory.SITE_NETWORK) refreshDiagnostics()
        if (category == SettingsCategory.ADVANCED || category == SettingsCategory.DOWNLOAD) {
            refreshStorageUsage()
        }
    }

    fun backToHome() {
        _uiState.update { it.copy(openCategory = null, pendingScrollTarget = null) }
    }

    fun selectTheme(theme: ThemeMode) = persist {
        settingsRepository.updateAppearance { it.copy(themeMode = theme) }
    }

    fun selectLanguage(language: AppLanguage) = persist {
        settingsRepository.updateAppearance { it.copy(language = language) }
    }

    fun setGalleryTitleLines(lines: Int) = persist {
        val clamped = lines.coerceIn(AppearanceSettings.GALLERY_TITLE_LINES_RANGE)
        settingsRepository.updateAppearance { it.copy(galleryTitleLines = clamped) }
    }

    fun setGalleryColumns(columns: Int) = persist {
        val clamped = columns.coerceIn(AppearanceSettings.GALLERY_COLUMNS_RANGE)
        settingsRepository.updateAppearance { it.copy(galleryColumns = clamped) }
    }

    fun selectTagDisplayMode(mode: TagDisplayMode) = persist {
        settingsRepository.updateAppearance { it.copy(tagDisplayMode = mode) }
    }

    fun setPageTurningMode(mode: PageTurningMode) = persist {
        settingsRepository.updateReading { it.copy(pageTurningMode = mode) }
    }

    fun setPageTurnAnimation(animation: PageTurnAnimation) = persist {
        settingsRepository.updateReading { it.copy(pageTurnAnimation = animation) }
    }

    fun setScaleMode(mode: PageScaleMode) = persist {
        settingsRepository.updateReading { it.copy(scaleMode = mode) }
    }

    fun setDirection(direction: ReadingDirection) = persist {
        settingsRepository.updateReading { it.copy(direction = direction) }
    }

    fun setBrightness(percent: Int) = persist {
        val clamped = percent.coerceIn(ReadingSettings.BRIGHTNESS_RANGE)
        settingsRepository.updateReading { it.copy(brightnessPercent = clamped) }
    }

    fun setKeepScreenOn(enabled: Boolean) = persist {
        settingsRepository.updateReading { it.copy(keepScreenOn = enabled) }
    }

    fun setShowStatusBar(enabled: Boolean) = persist {
        settingsRepository.updateReading { it.copy(showStatusBar = enabled) }
    }

    fun setVolumeKeysTurnPage(enabled: Boolean) = persist {
        settingsRepository.updateReading { it.copy(volumeKeysTurnPage = enabled) }
    }

    fun setPreloadNextPage(enabled: Boolean) = persist {
        settingsRepository.updateReading { it.copy(preloadNextPage = enabled) }
    }

    fun setCacheLimitMb(limitMb: Int) = persist {
        settingsRepository.updateReading {
            it.copy(
                cacheLimitMb = limitMb.coerceIn(
                    ReadingSettings.CACHE_LIMIT_RANGE.first,
                    ReadingSettings.CACHE_LIMIT_RANGE.last,
                ),
            )
        }
    }

    fun setAutoTurnEnabled(enabled: Boolean) = persist {
        settingsRepository.updateReading { it.copy(autoTurnEnabled = enabled) }
    }

    fun setAutoTurnIntervalSeconds(seconds: Int) = persist {
        settingsRepository.updateReading {
            it.copy(autoTurnIntervalSeconds = seconds.coerceIn(ReadingSettings.AUTO_TURN_INTERVAL_RANGE))
        }
    }

    fun decrementConcurrency() {
        if (_uiState.value.download.concurrentTasks <= DownloadSettings.CONCURRENT_TASK_RANGE.first) return
        persist {
            settingsRepository.updateDownload {
                it.copy(
                    concurrentTasks = (it.concurrentTasks - 1)
                        .coerceAtLeast(DownloadSettings.CONCURRENT_TASK_RANGE.first),
                )
            }
        }
    }

    fun incrementConcurrency() {
        if (_uiState.value.download.concurrentTasks >= DownloadSettings.CONCURRENT_TASK_RANGE.last) return
        persist {
            settingsRepository.updateDownload {
                it.copy(
                    concurrentTasks = (it.concurrentTasks + 1)
                        .coerceAtMost(DownloadSettings.CONCURRENT_TASK_RANGE.last),
                )
            }
        }
    }

    fun openLabelPicker() {
        _uiState.update { it.copy(labelPickerOpen = true) }
    }

    fun dismissLabelPicker() {
        _uiState.update { it.copy(labelPickerOpen = false) }
    }

    fun selectDefaultLabel(labelId: Long) {
        _uiState.update { it.copy(labelPickerOpen = false) }
        persist {
            settingsRepository.updateDownload { it.copy(defaultLabelId = labelId) }
        }
    }

    fun resetCategory(category: SettingsCategory) {
        val group = category.resetGroup ?: return
        persist(SettingsNotice.Reset(category)) {
            settingsRepository.reset(group)
            if (group == SettingsGroup.NETWORK) {
                diagnosticsRepository.refresh()
            }
        }
    }

    // ---- Site & network ----

    fun selectSite(site: SiteChoice) {
        if (_uiState.value.network.site == site) return
        writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(site = site) }
    }

    fun selectImageSource(source: ImageSourceChoice) {
        if (_uiState.value.network.imageSource == source) return
        writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(imageSource = source) }
    }

    fun setDohEnabled(enabled: Boolean) {
        if (_uiState.value.network.dohEnabled == enabled) return
        writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(dohEnabled = enabled) }
    }

    fun openDohEditor() {
        _uiState.update { state ->
            state.copy(dohEditor = DohEditorState(endpoint = state.network.dohEndpoint))
        }
    }

    fun onDohDraftChange(value: String) {
        _uiState.update { state ->
            state.copy(dohEditor = state.dohEditor?.copy(endpoint = value, problem = null))
        }
    }

    fun dismissDohEditor() {
        _uiState.update { it.copy(dohEditor = null) }
    }

    fun submitDohEditor() {
        val editor = _uiState.value.dohEditor ?: return
        when (val check = NetworkInputRules.validateDohEndpoint(editor.endpoint)) {
            is DohEndpointCheck.Invalid -> _uiState.update {
                it.copy(dohEditor = editor.copy(problem = check.problem))
            }
            is DohEndpointCheck.Valid -> {
                _uiState.update { it.copy(dohEditor = null) }
                writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(dohEndpoint = check.endpoint) }
            }
        }
    }

    fun setProxyEnabled(enabled: Boolean) {
        val network = _uiState.value.network
        if (enabled) {
            if (network.manualProxyConfigured) {
                if (network.proxyMode != ProxyMode.MANUAL) {
                    writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(proxyMode = ProxyMode.MANUAL) }
                }
            } else {
                openProxyEditor()
            }
        } else if (network.proxyMode != ProxyMode.NONE) {
            writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(proxyMode = ProxyMode.NONE) }
        }
    }

    fun openProxyEditor() {
        _uiState.update { state ->
            val network = state.network
            state.copy(
                proxyEditor = ProxyEditorState(
                    host = network.proxyHost.orEmpty(),
                    port = network.proxyPort?.toString().orEmpty(),
                ),
            )
        }
    }

    fun onProxyHostChange(value: String) {
        _uiState.update { state ->
            state.copy(proxyEditor = state.proxyEditor?.copy(host = value, hostBlank = false))
        }
    }

    fun onProxyPortChange(value: String) {
        _uiState.update { state ->
            state.copy(
                proxyEditor = state.proxyEditor?.copy(port = value, portBlank = false, portInvalid = false),
            )
        }
    }

    fun dismissProxyEditor() {
        _uiState.update { it.copy(proxyEditor = null) }
    }

    fun submitProxyEditor() {
        val editor = _uiState.value.proxyEditor ?: return
        val validation = NetworkInputRules.validateManualProxy(editor.host, editor.port)
        if (!validation.valid) {
            _uiState.update {
                it.copy(
                    proxyEditor = editor.copy(
                        hostBlank = validation.errors.hostBlank,
                        portBlank = validation.errors.portBlank,
                        portInvalid = validation.errors.portInvalid,
                    ),
                )
            }
            return
        }
        _uiState.update { it.copy(proxyEditor = null) }
        writeNetwork(SettingsNotice.NetworkUpdated) {
            it.copy(
                proxyMode = ProxyMode.MANUAL,
                proxyHost = validation.host,
                proxyPort = validation.port,
            )
        }
    }

    fun setBuiltInHostsEnabled(enabled: Boolean) {
        if (_uiState.value.network.builtInHostsEnabled == enabled) return
        writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(builtInHostsEnabled = enabled) }
    }

    fun setHostsOverrideEnabled(enabled: Boolean) {
        if (_uiState.value.network.hostsOverrideEnabled == enabled) return
        writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(hostsOverrideEnabled = enabled) }
    }

    fun openHostsEditor() {
        _uiState.update { state ->
            state.copy(
                hostsEditor = HostsEditorState(
                    text = NetworkInputRules.formatHostsOverrides(state.network.hostsOverrides),
                ),
            )
        }
    }

    fun onHostsDraftChange(value: String) {
        _uiState.update { state ->
            state.copy(hostsEditor = state.hostsEditor?.copy(text = value, invalidLines = emptyList()))
        }
    }

    fun dismissHostsEditor() {
        _uiState.update { it.copy(hostsEditor = null) }
    }

    fun submitHostsEditor() {
        val editor = _uiState.value.hostsEditor ?: return
        val parsed = NetworkInputRules.parseHostsOverrides(editor.text)
        if (parsed.invalidLines.isNotEmpty()) {
            _uiState.update { it.copy(hostsEditor = editor.copy(invalidLines = parsed.invalidLines)) }
            return
        }
        _uiState.update { it.copy(hostsEditor = null) }
        writeNetwork(SettingsNotice.NetworkUpdated) { it.copy(hostsOverrides = parsed.entries) }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch { diagnosticsRepository.refresh() }
    }

    // ---- Advanced ----

    fun requestClearCache() {
        requestConfirm(SettingsConfirmAction.CLEAR_CACHE)
    }

    fun requestClearHistory() {
        requestConfirm(SettingsConfirmAction.CLEAR_HISTORY)
    }

    fun setVerboseLogging(enabled: Boolean) {
        if (_uiState.value.advanced.verboseNetworkLogging == enabled) return
        persist(SettingsNotice.NetworkUpdated) {
            settingsRepository.updateAdvanced { it.copy(verboseNetworkLogging = enabled) }
            diagnosticsRepository.refresh()
        }
    }

    fun openExport() {
        viewModelScope.launch {
            when (val result = transferRepository.exportSettings()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(exportPayload = result.value, notice = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(notice = SettingsNotice.SettingsExportFailed)
                }
            }
        }
    }

    fun dismissExport() {
        _uiState.update { it.copy(exportPayload = null) }
    }

    fun onExportCopied() {
        _uiState.update { it.copy(exportPayload = null, notice = SettingsNotice.SettingsCopied) }
    }

    fun openDiagnosticsExport() {
        viewModelScope.launch {
            diagnosticsRepository.refresh()
            when (val result = diagnosticsPackageRepository.export()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(diagnosticsExportPayload = result.value, notice = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(notice = SettingsNotice.DiagnosticsExportFailed)
                }
            }
        }
    }

    fun dismissDiagnosticsExport() {
        _uiState.update { it.copy(diagnosticsExportPayload = null) }
    }

    fun onDiagnosticsExportCopied() {
        _uiState.update {
            it.copy(diagnosticsExportPayload = null, notice = SettingsNotice.DiagnosticsCopied)
        }
    }

    fun openImport() {
        _uiState.update { it.copy(importDialog = ImportDialogState(), notice = null) }
    }

    fun onImportDraftChange(value: String) {
        _uiState.update { state ->
            state.copy(importDialog = state.importDialog?.copy(text = value, error = null))
        }
    }

    fun dismissImport() {
        if (_uiState.value.importDialog?.importing == true) return
        _uiState.update { it.copy(importDialog = null) }
    }

    fun submitImport() {
        val dialog = _uiState.value.importDialog ?: return
        if (dialog.importing) return
        if (dialog.text.isBlank()) {
            _uiState.update { it.copy(importDialog = dialog.copy(error = SettingsImportError.EMPTY)) }
            return
        }
        _uiState.update { it.copy(importDialog = dialog.copy(importing = true, error = null)) }
        viewModelScope.launch {
            try {
                when (val result = transferRepository.importSettings(dialog.text)) {
                    is AppResult.Success -> when (val outcome = result.value) {
                        SettingsImportOutcome.Imported -> {
                            diagnosticsRepository.refresh()
                            _uiState.update {
                                it.copy(importDialog = null, notice = SettingsNotice.SettingsImported)
                            }
                        }
                        is SettingsImportOutcome.Rejected -> _uiState.update { state ->
                            state.copy(
                                importDialog = state.importDialog?.copy(
                                    importing = false,
                                    error = outcome.error.toImportError(),
                                ),
                            )
                        }
                    }
                    is AppResult.Failure -> _uiState.update { state ->
                        state.copy(
                            importDialog = state.importDialog?.copy(
                                importing = false,
                                error = SettingsImportError.FAILED,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    // ---- Full backup / restore (SAF) ----

    fun suggestedBackupFileName(): String {
        val stamp = Instant.ofEpochMilli(clock.nowEpochMillis())
            .atZone(ZoneOffset.UTC)
            .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        return "emaki-backup-$stamp.json"
    }

    fun exportBackupTo(write: suspend (String) -> Boolean) {
        if (_uiState.value.backupBusy) return
        _uiState.update { it.copy(backupBusy = true, notice = null) }
        viewModelScope.launch {
            val notice = try {
                when (val result = backupRepository.exportBackup()) {
                    is AppResult.Success -> {
                        val written = runCatching { write(result.value) }.getOrDefault(false)
                        if (written) SettingsNotice.BackupExported else SettingsNotice.BackupExportFailed
                    }
                    is AppResult.Failure -> SettingsNotice.BackupExportFailed
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(backupBusy = false) }
                throw e
            } catch (_: Exception) {
                SettingsNotice.BackupExportFailed
            }
            _uiState.update { it.copy(backupBusy = false, notice = notice) }
        }
    }

    fun openBackupImport(payload: String?, fileName: String?) {
        val text = payload.orEmpty()
        _uiState.update {
            it.copy(
                notice = null,
                backupImportDialog = BackupImportDialogState(
                    payload = text,
                    fileName = fileName,
                    error = if (text.isBlank()) BackupImportError.EMPTY else null,
                ),
            )
        }
    }

    fun dismissBackupImport() {
        if (_uiState.value.backupImportDialog?.busy == true) return
        _uiState.update { it.copy(backupImportDialog = null) }
    }

    fun submitBackupImport() {
        val dialog = _uiState.value.backupImportDialog ?: return
        if (dialog.busy) return
        if (dialog.payload.isBlank()) {
            _uiState.update { it.copy(backupImportDialog = dialog.copy(error = BackupImportError.EMPTY)) }
            return
        }
        _uiState.update { it.copy(backupImportDialog = dialog.copy(busy = true, error = null)) }
        viewModelScope.launch {
            try {
                when (val result = backupRepository.importBackup(dialog.payload)) {
                    is AppResult.Success -> when (val outcome = result.value) {
                        is BackupImportOutcome.Imported -> {
                            diagnosticsRepository.refresh()
                            refreshStorageUsage()
                            _uiState.update {
                                it.copy(
                                    backupImportDialog = null,
                                    notice = SettingsNotice.BackupImported(outcome.summary),
                                )
                            }
                        }
                        is BackupImportOutcome.Rejected -> _uiState.update { state ->
                            state.copy(
                                backupImportDialog = state.backupImportDialog?.copy(
                                    busy = false,
                                    error = outcome.error.toImportError(),
                                ),
                            )
                        }
                    }
                    is AppResult.Failure -> _uiState.update { state ->
                        state.copy(
                            backupImportDialog = state.backupImportDialog?.copy(
                                busy = false,
                                error = BackupImportError.FAILED,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(backupImportDialog = it.backupImportDialog?.copy(busy = false)) }
                throw e
            }
        }
    }

    // ---- Storage management & migration ----

    fun refreshStorageUsage() {
        viewModelScope.launch {
            _uiState.update { it.copy(storageUsageBusy = true) }
            when (val result = maintenanceRepository.storageUsage()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(storageUsage = result.value, storageUsageBusy = false)
                }
                is AppResult.Failure -> _uiState.update { it.copy(storageUsageBusy = false) }
            }
        }
    }

    fun requestCleanOrphans() {
        requestConfirm(SettingsConfirmAction.CLEAN_ORPHANS)
    }

    fun openNamingRulePicker() {
        _uiState.update { it.copy(namingRulePickerOpen = true) }
    }

    fun dismissNamingRulePicker() {
        _uiState.update { it.copy(namingRulePickerOpen = false) }
    }

    fun selectNamingRule(rule: DownloadNamingRule) {
        _uiState.update { it.copy(namingRulePickerOpen = false) }
        persist {
            settingsRepository.updateDownload { it.copy(namingRule = rule) }
        }
    }

    fun prepareStorageMigration(treeUri: String) {
        val trimmed = treeUri.trim()
        if (trimmed.isEmpty()) return
        _uiState.update {
            it.copy(notice = null, storageMigration = StorageMigrationDialogState(treeUri = trimmed))
        }
    }

    fun dismissStorageMigration() {
        if (_uiState.value.storageMigration?.busy == true) return
        _uiState.update { it.copy(storageMigration = null) }
    }

    fun confirmStorageMigration() {
        val dialog = _uiState.value.storageMigration ?: return
        if (dialog.busy) return
        _uiState.update { it.copy(storageMigration = dialog.copy(busy = true, error = null)) }
        viewModelScope.launch {
            try {
                when (val result = migrationRepository.migrateCompletedDownloads(dialog.treeUri)) {
                    is AppResult.Success -> {
                        refreshStorageUsage()
                        _uiState.update {
                            it.copy(
                                storageMigration = null,
                                notice = SettingsNotice.StorageMigrated(
                                    exportedTasks = result.value.exportedTasks,
                                    exportedFiles = result.value.exportedFiles,
                                    exportedBytes = result.value.exportedBytes,
                                ),
                            )
                        }
                    }
                    is AppResult.Failure -> _uiState.update { state ->
                        state.copy(
                            storageMigration = state.storageMigration?.copy(
                                busy = false,
                                error = storageMigrationErrorOf((result.error as? AppError.Storage)?.detail),
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(storageMigration = it.storageMigration?.copy(busy = false)) }
                throw e
            }
        }
    }

    // ---- Blocked uploaders ----

    fun openBlockedUploaders() {
        _uiState.update { it.copy(blockedUploadersOpen = true) }
    }

    fun dismissBlockedUploaders() {
        _uiState.update { it.copy(blockedUploadersOpen = false) }
    }

    fun unblockUploader(uploader: String) {
        viewModelScope.launch {
            val notice = try {
                when (uploaderBlockRepository.unblock(uploader)) {
                    is AppResult.Success -> SettingsNotice.UploaderUnblocked(uploader)
                    is AppResult.Failure -> SettingsNotice.UnblockFailed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SettingsNotice.UnblockFailed
            }
            _uiState.update { it.copy(notice = notice) }
        }
    }

    fun requestUnblockAllUploaders() {
        if (_uiState.value.blockedUploaders.isEmpty()) return
        requestConfirm(SettingsConfirmAction.UNBLOCK_ALL_UPLOADERS)
    }

    // ---- About / update check ----

    fun checkUpdate(currentVersion: String) {
        if (_uiState.value.updateChecking) return
        _uiState.update { it.copy(updateChecking = true, notice = null) }
        viewModelScope.launch {
            val notice = try {
                when (val result = updateRepository.checkLatestRelease()) {
                    is AppResult.Success -> {
                        val release = result.value
                        if (AppVersionRules.isNewer(currentVersion, release.version)) {
                            _uiState.update { it.copy(updateChecking = false, updateAvailable = release) }
                            return@launch
                        }
                        SettingsNotice.UpdateUpToDate
                    }
                    is AppResult.Failure -> SettingsNotice.UpdateCheckFailed
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(updateChecking = false) }
                throw e
            } catch (_: Exception) {
                SettingsNotice.UpdateCheckFailed
            }
            _uiState.update { it.copy(updateChecking = false, notice = notice) }
        }
    }

    fun dismissUpdateAvailable() {
        _uiState.update { it.copy(updateAvailable = null) }
    }

    // ---- Shared confirm dialog ----

    private fun requestConfirm(action: SettingsConfirmAction) {
        if (_uiState.value.confirmBusy) return
        _uiState.update { it.copy(confirmAction = action) }
    }

    fun dismissConfirm() {
        if (_uiState.value.confirmBusy) return
        _uiState.update { it.copy(confirmAction = null) }
    }

    fun confirmAction() {
        val action = _uiState.value.confirmAction ?: return
        if (_uiState.value.confirmBusy) return
        _uiState.update { it.copy(confirmBusy = true) }
        viewModelScope.launch {
            val notice = try {
                when (action) {
                    SettingsConfirmAction.CLEAR_CACHE -> when (maintenanceRepository.clearCache()) {
                        is AppResult.Success -> {
                            refreshStorageUsage()
                            SettingsNotice.CacheCleared
                        }
                        is AppResult.Failure -> SettingsNotice.MaintenanceFailed
                    }
                    SettingsConfirmAction.CLEAR_HISTORY -> when (maintenanceRepository.clearHistory()) {
                        is AppResult.Success -> SettingsNotice.HistoryCleared
                        is AppResult.Failure -> SettingsNotice.MaintenanceFailed
                    }
                    SettingsConfirmAction.CLEAN_ORPHANS -> when (val result = maintenanceRepository.cleanOrphanDownloads()) {
                        is AppResult.Success -> {
                            refreshStorageUsage()
                            SettingsNotice.OrphansCleaned(result.value)
                        }
                        is AppResult.Failure -> SettingsNotice.MaintenanceFailed
                    }
                    SettingsConfirmAction.UNBLOCK_ALL_UPLOADERS -> {
                        val uploaders = _uiState.value.blockedUploaders
                        var failed = false
                        uploaders.forEach { uploader ->
                            if (uploaderBlockRepository.unblock(uploader) is AppResult.Failure) failed = true
                        }
                        when {
                            failed -> SettingsNotice.UnblockFailed
                            uploaders.isEmpty() -> null
                            else -> SettingsNotice.UploadersUnblocked(uploaders.size)
                        }
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(confirmBusy = false, confirmAction = null) }
                throw e
            } catch (_: Exception) {
                if (action == SettingsConfirmAction.UNBLOCK_ALL_UPLOADERS) {
                    SettingsNotice.UnblockFailed
                } else {
                    SettingsNotice.MaintenanceFailed
                }
            }
            _uiState.update { it.copy(confirmBusy = false, confirmAction = null, notice = notice) }
        }
    }

    // ---- Search / navigation ----

    fun openSearch() {
        _uiState.update {
            it.copy(
                searchOpen = true,
                searchQuery = "",
                searchResults = SettingsSearchEntries.all,
                pendingScrollTarget = null,
            )
        }
    }

    fun closeSearch() {
        _uiState.update {
            it.copy(
                searchOpen = false,
                searchQuery = "",
                searchResults = SettingsSearchEntries.all,
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update {
            it.copy(searchQuery = query, searchResults = filterSettingsSearch(query))
        }
    }

    fun selectSearchResult(entry: SettingsSearchEntry) {
        val target = entry.id.takeIf { it in SCROLLABLE_TARGET_IDS }
        _uiState.update { state ->
            state.copy(
                searchOpen = false,
                searchQuery = "",
                searchResults = SettingsSearchEntries.all,
                selectedCategory = entry.category,
                openCategory = entry.category,
                pendingScrollTarget = target,
            )
        }
        if (entry.category == SettingsCategory.SITE_NETWORK) refreshDiagnostics()
    }

    fun consumeScrollTarget() {
        _uiState.update { it.copy(pendingScrollTarget = null) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun writeNetwork(
        notice: SettingsNotice,
        transform: (NetworkSettings) -> NetworkSettings,
    ) {
        persist(notice) {
            settingsRepository.updateNetwork(transform)
            diagnosticsRepository.refresh()
        }
    }

    private fun persist(notice: SettingsNotice? = null, update: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                update()
                _uiState.update { it.copy(notice = notice) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(notice = SettingsNotice.UpdateFailed) }
            }
        }
    }

    private companion object {
        val SCROLLABLE_TARGET_IDS: Set<String> = buildSet {
            add("general_theme")
            add("general_language")
            add("general_gallery_title_lines")
            add("general_gallery_columns")
            add("reading_page_mode")
            add("reading_page_animation")
            add("reading_scale")
            add("reading_direction")
            add("reading_brightness")
            add("reading_keep_screen_on")
            add("reading_status_bar")
            add("reading_volume_keys")
            add("reading_preload")
            add("reading_cache_limit")
            add("download_concurrency")
            add("download_default_label")
            add("download_storage_location")
            add("download_naming_rule")
            add("site")
            add("network_image_source")
            add("network_doh")
            add("network_doh_endpoint")
            add("network_proxy")
            add("network_hosts")
            add("network_diagnostics")
            add("advanced_export")
            add("advanced_import")
            add("advanced_backup_export")
            add("advanced_backup_import")
            add("advanced_storage_usage")
            add("advanced_clean_orphans")
            add("advanced_clear_cache")
            add("advanced_clear_history")
            add("advanced_blocked_uploaders")
            add("advanced_verbose_logging")
            add("about_version")
            add("about_check_update")
            add("about_licenses")
            add("about_privacy")
        }
    }
}
