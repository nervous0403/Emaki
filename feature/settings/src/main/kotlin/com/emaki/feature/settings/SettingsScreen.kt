package com.emaki.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioSearchField
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.components.LocalDrawerMenuAction
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    appVersionName: String = "",
    compact: Boolean = true,
    expanded: Boolean = false,
    appVersionCode: Int = 0,
    isDebugBuild: Boolean = false,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("settings_screen"),
    ) {
        if (expanded) {
            ExpandedSettings(
                state = state,
                actions = actions,
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                isDebugBuild = isDebugBuild,
            )
        } else {
            SingleColumnSettings(
                state = state,
                actions = actions,
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                isDebugBuild = isDebugBuild,
                compact = compact,
            )
        }
        if (state.labelPickerOpen) {
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissLabelPicker) {
                SettingsLabelPickerContent(
                    state = state,
                    actions = actions,
                    modifier = Modifier.testTag("settings_label_picker"),
                )
            }
        }
        state.dohEditor?.let { editor ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissDohEditor) {
                DohEditorContent(state = editor, actions = actions)
            }
        }
        state.proxyEditor?.let { editor ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissProxyEditor) {
                ProxyEditorContent(state = editor, actions = actions)
            }
        }
        state.hostsEditor?.let { editor ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissHostsEditor) {
                HostsEditorContent(state = editor, actions = actions)
            }
        }
        if (state.blockedUploadersOpen) {
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissBlockedUploaders) {
                BlockedUploadersDialogContent(state = state, actions = actions)
            }
        }
        if (state.confirmAction != null) {
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissConfirm) {
                SettingsConfirmContent(state = state, actions = actions)
            }
        }
        state.exportPayload?.let { payload ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissExport) {
                SettingsExportContent(payload = payload, actions = actions)
            }
        }
        state.diagnosticsExportPayload?.let { payload ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissDiagnosticsExport) {
                SettingsDiagnosticsExportContent(payload = payload, actions = actions)
            }
        }
        state.importDialog?.let { dialog ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissImport) {
                ImportDialogContent(state = dialog, actions = actions)
            }
        }
        if (state.namingRulePickerOpen) {
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissNamingRulePicker) {
                SettingsNamingRulePickerContent(
                    state = state,
                    actions = actions,
                    modifier = Modifier.testTag("settings_naming_rule_picker"),
                )
            }
        }
        state.backupImportDialog?.let { dialog ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissBackupImport) {
                BackupImportDialogContent(state = dialog, actions = actions)
            }
        }
        state.storageMigration?.let { dialog ->
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissStorageMigration) {
                StorageMigrationDialogContent(state = dialog, actions = actions)
            }
        }
        if (state.updateAvailable != null) {
            SettingsOverlayDialog(expanded = expanded, onDismiss = actions.onDismissUpdateAvailable) {
                SettingsUpdateAvailableContent(
                    state = state,
                    actions = actions,
                    appVersionName = appVersionName,
                )
            }
        }
        val toast = state.notice?.let { settingsNoticeToastMessage(it) }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = actions.onDismissNotice,
        )
    }
}

@Composable
private fun SettingsOverlayDialog(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (expanded) {
        FolioDialog(onDismissRequest = onDismiss) { content() }
    } else {
        FolioSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) { content() }
    }
}

@Composable
private fun SingleColumnSettings(
    state: SettingsUiState,
    actions: SettingsActions,
    appVersionName: String,
    appVersionCode: Int,
    isDebugBuild: Boolean,
    compact: Boolean,
) {
    val holder = rememberSaveableStateHolder()
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .then(
                    if (compact) {
                        Modifier
                    } else {
                        Modifier.widthIn(max = FolioLayout.Tablet.ContentMaxWidth)
                    },
                )
                .fillMaxWidth(),
        ) {
            val openCategory = state.openCategory
            when {
                state.searchOpen -> holder.SaveableStateProvider("search") {
                    SettingsSearchPage(
                        state = state,
                        actions = actions,
                        pagePadding = pageMargin,
                        expanded = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                openCategory == null -> holder.SaveableStateProvider("home") {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        FolioTopBar(
                            title = stringResource(R.string.settings_title),
                            kicker = stringResource(R.string.settings_kicker),
                            titleStyle = FolioTypography.Display,
                            startPadding = pageMargin,
                            actions = {
                                FolioIconButton(
                                    icon = FolioIcons.Search,
                                    contentDescription = stringResource(R.string.settings_search),
                                    onClick = actions.onOpenSearch,
                                    modifier = Modifier.testTag("settings_search"),
                                )
                            },
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = pageMargin),
                        ) {
                            SettingsHomeGroups(
                                state = state,
                                actions = actions,
                                appVersionName = appVersionName,
                            )
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
                else -> holder.SaveableStateProvider("category_${openCategory.id}") {
                    SettingsCategoryPage(
                        category = openCategory,
                        state = state,
                        actions = actions,
                        expanded = false,
                        compact = compact,
                        pageMargin = pageMargin,
                        appVersionName = appVersionName,
                        appVersionCode = appVersionCode,
                        isDebugBuild = isDebugBuild,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedSettings(
    state: SettingsUiState,
    actions: SettingsActions,
    appVersionName: String,
    appVersionCode: Int,
    isDebugBuild: Boolean,
) {
    val colors = FolioTheme.colors
    val holder = rememberSaveableStateHolder()
    Row(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .width(FolioLayout.Tablet.SettingsListWidth)
                .fillMaxHeight(),
        ) {
            FolioTopBar(
                title = stringResource(R.string.settings_title),
                kicker = stringResource(R.string.settings_kicker),
                titleStyle = FolioTypography.DisplayTablet,
                startPadding = FolioLayout.Phone.PageMargin,
                modifier = Modifier.offset(y = (-2).dp),
                actions = {
                    FolioIconButton(
                        icon = FolioIcons.Search,
                        contentDescription = stringResource(R.string.settings_search),
                        onClick = actions.onOpenSearch,
                        modifier = Modifier.testTag("settings_search"),
                    )
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                SettingsCategory.entries.forEach { category ->
                    SettingsCategoryItem(
                        category = category,
                        selected = category == state.selectedCategory,
                        onClick = { actions.onSelectCategory(category) },
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        Box(
            modifier = Modifier
                .width(HairlineBorder.Width)
                .fillMaxHeight()
                .background(colors.border),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            if (state.searchOpen) {
                holder.SaveableStateProvider("search") {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(start = 40.dp, end = 40.dp, top = 10.dp)
                                .widthIn(max = FolioLayout.Tablet.FormContentMaxWidth)
                                .fillMaxWidth(),
                        ) {
                            SettingsSearchPage(
                                state = state,
                                actions = actions,
                                pagePadding = 0.dp,
                                expanded = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            } else {
                val category = state.selectedCategory
                holder.SaveableStateProvider("category_${category.id}") {
                    SettingsCategoryPage(
                        category = category,
                        state = state,
                        actions = actions,
                        expanded = true,
                        compact = false,
                        pageMargin = 0.dp,
                        appVersionName = appVersionName,
                        appVersionCode = appVersionCode,
                        isDebugBuild = isDebugBuild,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryPage(
    category: SettingsCategory,
    state: SettingsUiState,
    actions: SettingsActions,
    expanded: Boolean,
    compact: Boolean,
    pageMargin: Dp,
    appVersionName: String,
    appVersionCode: Int,
    isDebugBuild: Boolean,
    modifier: Modifier = Modifier,
) {
    val onReset: (() -> Unit)? = category.resetGroup?.let {
        { actions.onResetCategory(category) }
    }
    val resetTag = "settings_reset_${category.id}"
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_category_page_${category.id}"),
    ) {
        if (expanded) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(start = 40.dp, end = 40.dp, top = 10.dp)
                        .widthIn(max = FolioLayout.Tablet.FormContentMaxWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                ) {
                    SettingsCategoryHeader(
                        category = category,
                        expanded = true,
                        onReset = onReset,
                        resetTag = resetTag,
                    )
                    SettingsCategoryBody(
                        category = category,
                        state = state,
                        actions = actions,
                        expanded = true,
                        compact = false,
                        appVersionName = appVersionName,
                        appVersionCode = appVersionCode,
                        isDebugBuild = isDebugBuild,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = pageMargin)
                    .padding(bottom = 24.dp),
            ) {
                SettingsCategoryHeader(
                    category = category,
                    expanded = false,
                    onBack = actions.onBackToHome,
                    backTag = "settings_back",
                    onReset = onReset,
                    resetTag = resetTag,
                )
                SettingsCategoryBody(
                    category = category,
                    state = state,
                    actions = actions,
                    expanded = false,
                    compact = compact,
                    appVersionName = appVersionName,
                    appVersionCode = appVersionCode,
                    isDebugBuild = isDebugBuild,
                )
            }
        }
    }
}

@Composable
private fun SettingsSearchPage(
    state: SettingsUiState,
    actions: SettingsActions,
    pagePadding: Dp,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val locale = resources.configuration.locales[0]
    val results = remember(state.searchQuery, state.searchResults, locale) {
        if (state.searchQuery.isBlank()) {
            state.searchResults
        } else {
            filterSettingsSearch(state.searchQuery) { entry ->
                runCatching { resources.getString(entry.titleRes) }.getOrDefault("")
            }
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_search_page"),
    ) {
        FolioTopBar(
            title = stringResource(R.string.settings_search_title),
            kicker = stringResource(R.string.settings_kicker_search),
            titleStyle = if (expanded) FolioTypography.DisplayTablet else FolioTypography.Display,
            startPadding = pagePadding,
            modifier = Modifier.offset(y = if (expanded) (-6).dp else 0.dp),
            navigation = {
                FolioIconButton(
                    icon = FolioIcons.Back,
                    contentDescription = stringResource(R.string.settings_back),
                    onClick = actions.onCloseSearch,
                    modifier = Modifier.testTag("settings_search_back"),
                )
            },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pagePadding),
        ) {
            Spacer(Modifier.height(2.dp))
            FolioSearchField(
                value = state.searchQuery,
                onValueChange = actions.onSearchQueryChange,
                placeholder = stringResource(R.string.settings_search_placeholder),
                modifier = Modifier.testTag("settings_search_field"),
                inputModifier = Modifier.testTag("settings_search_input"),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (results.isEmpty()) {
            SettingsSearchEmptyState(modifier = Modifier.fillMaxWidth())
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = pagePadding),
            ) {
                results.forEach { entry ->
                    SettingsSearchResultRow(
                        entry = entry,
                        onClick = { actions.onSelectSearchResult(entry) },
                        modifier = Modifier.testTag("settings_search_result_${entry.id}"),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}


