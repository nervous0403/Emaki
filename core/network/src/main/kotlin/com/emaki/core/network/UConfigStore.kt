package com.emaki.core.network

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Reads and writes the site `uconfig` cookie field. The cookie is the single
 * home of site display/filter preferences; nothing here touches DataStore.
 */
class UConfigStore(private val cookieStore: CookieStore) {
    fun read(site: Site): UConfig {
        val profile = SiteProfile.of(site)
        val url = profile.baseUrl.toHttpUrlOrNull() ?: return UConfig.EMPTY
        return UConfig.parse(cookieStore.cookieValue(url, SiteCookieNames.UCONFIG))
    }

    /** Writes the shared `uconfig` cookie for [sites] (E and EX by default). */
    fun write(config: UConfig, sites: Collection<Site> = Site.entries) {
        val serialized = config.serialize()
        if (serialized.isEmpty()) {
            for (site in sites) {
                cookieStore.remove(SiteCookieNames.UCONFIG, SiteProfile.of(site).host)
            }
            return
        }
        val cookies = sites.map { site ->
            val profile = SiteProfile.of(site)
            Cookie.Builder()
                .name(SiteCookieNames.UCONFIG)
                .value(serialized)
                .hostOnlyDomain(profile.host)
                .path("/")
                .expiresAt(Long.MAX_VALUE)
                .secure()
                .build()
        }
        cookieStore.saveAll(cookies)
    }

    /** Applies [transform] to the current config of [site] and writes it back to both sites. */
    fun update(site: Site, transform: (UConfig) -> UConfig): UConfig {
        val updated = transform(read(site))
        write(updated)
        return updated
    }
}
