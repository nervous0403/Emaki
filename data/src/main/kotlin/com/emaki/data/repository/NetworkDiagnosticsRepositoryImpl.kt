package com.emaki.data.repository

import com.emaki.data.support.SiteNetworkRuntime
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkDiagnosticsRepository
import kotlinx.coroutines.flow.Flow

/** Exposes the live network stack diagnostics (metadata only; no Cookie, URL token or header). */
class NetworkDiagnosticsRepositoryImpl(
    private val runtime: SiteNetworkRuntime,
) : NetworkDiagnosticsRepository {
    override val diagnostics: Flow<NetworkDiagnostics> = runtime.diagnostics

    override suspend fun refresh() {
        runtime.refreshDiagnostics()
    }
}
