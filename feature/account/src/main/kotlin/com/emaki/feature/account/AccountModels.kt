package com.emaki.feature.account

import com.emaki.core.common.result.AppError
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.settings.SiteChoice

enum class ManualFieldError {
    EMPTY,
    INVALID_MEMBER_ID,
    INVALID_PASS_HASH,
}

data class ManualCookieState(
    val memberId: String = "",
    val passHash: String = "",
    val igneous: String = "",
    val username: String = "",
    val memberIdError: ManualFieldError? = null,
    val passHashError: ManualFieldError? = null,
    val submitting: Boolean = false,
)

sealed interface AccountNotice {
    data class RefreshFailed(val error: AppError) : AccountNotice
    data object SignedOut : AccountNotice
    data class SignOutFailed(val error: AppError) : AccountNotice
    data object CookiesImported : AccountNotice
    data object SessionVerified : AccountNotice
    data class ManualImportFailed(val error: AppError) : AccountNotice
    data object ClipboardEmpty : AccountNotice

    val isError: Boolean
        get() = this is RefreshFailed ||
            this is SignOutFailed ||
            this is ManualImportFailed ||
            this is ClipboardEmpty
}

data class AccountUiState(
    val info: AccountInfo = AccountInfo(),
    val site: SiteChoice = SiteChoice.EHENTAI,
    val refreshing: Boolean = false,
    val signingOut: Boolean = false,
    val showSignOutConfirm: Boolean = false,
    val manual: ManualCookieState? = null,
    val notice: AccountNotice? = null,
) {
    val hasStoredSession: Boolean
        get() = info.hasStoredCookies ||
            info.status == AccountStatus.SIGNED_IN ||
            info.status == AccountStatus.EXPIRED ||
            info.status == AccountStatus.EXHENTAI_FORBIDDEN
}

data class AccountActions(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onWebLogin: () -> Unit = {},
    val onOpenManualImport: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onRequestSignOut: () -> Unit = {},
    val onDismissSignOutConfirm: () -> Unit = {},
    val onConfirmSignOut: () -> Unit = {},
    val onManualMemberIdChange: (String) -> Unit = {},
    val onManualPassHashChange: (String) -> Unit = {},
    val onManualIgneousChange: (String) -> Unit = {},
    val onManualUsernameChange: (String) -> Unit = {},
    val onManualPaste: (String) -> Unit = {},
    val onManualSubmit: () -> Unit = {},
    val onManualDismiss: () -> Unit = {},
)
