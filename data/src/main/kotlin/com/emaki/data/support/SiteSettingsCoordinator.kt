package com.emaki.data.support

import com.emaki.core.network.ImageSource
import com.emaki.core.network.Site
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Keeps the live [SiteNetworkRuntime] in sync with the persisted site/network/advanced preferences:
 * site switches, DNS/DoH, hosts overrides, proxy and verbose logging rebuild the clients and
 * policies used by browsing, the reader and downloads.
 */
class SiteSettingsCoordinator(
    private val runtime: SiteNetworkRuntime,
    private val settingsRepository: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            combine(
                settingsRepository.network,
                settingsRepository.advanced,
            ) { network, advanced -> network to advanced }
                .distinctUntilChanged()
                .collect { (network, advanced) -> runtime.apply(network, advanced) }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

internal fun SiteChoice.toNetworkSite(): Site = when (this) {
    SiteChoice.EHENTAI -> Site.EHENTAI
    SiteChoice.EXHENTAI -> Site.EXHENTAI
}

internal fun ImageSourceChoice.toNetworkImageSource(): ImageSource = when (this) {
    ImageSourceChoice.EHGT -> ImageSource.EHGT
    ImageSourceChoice.HATH -> ImageSource.HATH
}
