package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.data.diagnostics.DiagnosticsPackageCodec
import com.emaki.domain.diagnostics.DiagnosticsPackageRepository
import com.emaki.domain.diagnostics.ParseFailureRecorder
import com.emaki.domain.diagnostics.ParseFailureSummary
import com.emaki.domain.network.NetworkDiagnosticsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** Builds the redacted `emaki.diagnostics` v1 payload for the settings diagnostics export. */
class DiagnosticsPackageRepositoryImpl(
    private val diagnosticsRepository: NetworkDiagnosticsRepository,
    private val clock: Clock,
    private val appVersionName: String,
    private val appVersionCode: Long,
    private val buildType: String,
    private val sdkInt: Int,
    private val parseFailures: () -> List<ParseFailureSummary> = { ParseFailureRecorder.snapshot() },
) : DiagnosticsPackageRepository {
    override suspend fun export(): AppResult<String> = try {
        val diagnostics = diagnosticsRepository.diagnostics.first()
        AppResult.Success(
            DiagnosticsPackageCodec.encode(
                generatedAtMillis = clock.nowEpochMillis(),
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                buildType = buildType,
                sdkInt = sdkInt,
                diagnostics = diagnostics,
                parseFailures = parseFailures(),
            ),
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
    }
}
