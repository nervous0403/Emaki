package com.emaki.feature.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AccountRoute(
    viewModel: AccountViewModel,
    onBack: () -> Unit,
    onOpenWebLogin: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
    showBack: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.refresh()
    }
    val actions = AccountActions(
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onWebLogin = onOpenWebLogin,
        onOpenManualImport = viewModel::openManualImport,
        onDismissNotice = viewModel::dismissNotice,
        onRequestSignOut = viewModel::requestSignOut,
        onDismissSignOutConfirm = viewModel::dismissSignOutConfirm,
        onConfirmSignOut = viewModel::confirmSignOut,
        onManualMemberIdChange = viewModel::onManualMemberIdChange,
        onManualPassHashChange = viewModel::onManualPassHashChange,
        onManualIgneousChange = viewModel::onManualIgneousChange,
        onManualUsernameChange = viewModel::onManualUsernameChange,
        onManualPaste = viewModel::onManualPaste,
        onManualSubmit = viewModel::submitManualCookies,
        onManualDismiss = viewModel::dismissManualImport,
    )
    AccountScreen(
        state = state,
        actions = actions,
        modifier = modifier,
        compact = compact,
        expanded = expanded,
        showBack = showBack,
    )
}
