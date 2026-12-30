package com.emaki.domain.settings

import com.emaki.core.common.result.AppResult

/** Versioned plain-JSON settings transfer format. Never contains cookies, uconfig or session data. */
object SettingsTransferFormat {
    const val ID: String = "emaki.settings"
    const val CURRENT_VERSION: Int = 1
}

enum class SettingsTransferError {
    EMPTY,
    MALFORMED,
    UNSUPPORTED_VERSION,
    NO_SETTINGS,
    INVALID_VALUES,
}

sealed interface SettingsImportOutcome {
    data object Imported : SettingsImportOutcome

    data class Rejected(val error: SettingsTransferError) : SettingsImportOutcome
}

/**
 * Exports/imports the non-secret preference groups (`Appearance`, `Reading`, `Download`,
 * `Network`, `Advanced`). Onboarding consent/security lock and every Cookie/uconfig store are
 * deliberately excluded from both directions.
 */
interface SettingsTransferRepository {
    suspend fun exportSettings(): AppResult<String>

    suspend fun importSettings(payload: String): AppResult<SettingsImportOutcome>
}
