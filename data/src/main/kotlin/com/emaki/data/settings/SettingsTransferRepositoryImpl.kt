package com.emaki.data.settings

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.domain.settings.SettingsImportOutcome
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.SettingsTransferRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Exports/imports the non-secret settings groups via the versioned JSON codec. Import validates
 * the whole payload before writing anything: a rejected payload never touches the store.
 */
class SettingsTransferRepositoryImpl(
    private val settingsRepository: SettingsRepository,
    private val clock: Clock = SystemClock,
) : SettingsTransferRepository {
    override suspend fun exportSettings(): AppResult<String> = try {
        val settings = settingsRepository.settings.first()
        AppResult.Success(SettingsTransferCodec.encode(settings, clock.nowEpochMillis()))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
    }

    override suspend fun importSettings(payload: String): AppResult<SettingsImportOutcome> = try {
        when (val decoded = SettingsTransferCodec.decode(payload)) {
            is TransferDecodeResult.Rejected -> AppResult.Success(
                SettingsImportOutcome.Rejected(decoded.error),
            )
            is TransferDecodeResult.Parsed -> {
                decoded.appearance?.let { value -> settingsRepository.updateAppearance { value } }
                decoded.reading?.let { value -> settingsRepository.updateReading { value } }
                decoded.download?.let { value -> settingsRepository.updateDownload { value } }
                decoded.network?.let { value -> settingsRepository.updateNetwork { value } }
                decoded.advanced?.let { value -> settingsRepository.updateAdvanced { value } }
                AppResult.Success(SettingsImportOutcome.Imported)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
    }
}
