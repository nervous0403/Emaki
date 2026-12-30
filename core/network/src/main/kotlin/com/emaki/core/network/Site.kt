package com.emaki.core.network

enum class Site(val id: String) {
    EHENTAI("ehentai"),
    EXHENTAI("exhentai"),
    ;

    companion object {
        fun fromId(id: String?): Site? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

enum class ImageSource(val id: String) {
    EHGT("ehgt"),
    HATH("hath"),
    ;

    companion object {
        fun fromId(id: String?): ImageSource? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

data class SiteProfile(
    val site: Site,
    val id: String,
    val displayNameKey: String,
    val baseUrl: String,
    val host: String,
    val cookieDomains: List<String>,
    val defaultImageSource: ImageSource,
    val uconfigUrl: String,
) {
    companion object {
        val EHENTAI = SiteProfile(
            site = Site.EHENTAI,
            id = "ehentai",
            displayNameKey = "site_ehentai",
            baseUrl = "https://e-hentai.org/",
            host = SiteCookiePolicy.E_HOST,
            cookieDomains = listOf(SiteCookiePolicy.E_HOST, SiteCookiePolicy.FORUMS_HOST),
            defaultImageSource = ImageSource.EHGT,
            uconfigUrl = "https://e-hentai.org/uconfig.php",
        )

        val EXHENTAI = SiteProfile(
            site = Site.EXHENTAI,
            id = "exhentai",
            displayNameKey = "site_exhentai",
            baseUrl = "https://exhentai.org/",
            host = SiteCookiePolicy.EX_HOST,
            cookieDomains = listOf(SiteCookiePolicy.EX_HOST),
            defaultImageSource = ImageSource.EHGT,
            uconfigUrl = "https://exhentai.org/uconfig.php",
        )

        fun of(site: Site): SiteProfile = when (site) {
            Site.EHENTAI -> EHENTAI
            Site.EXHENTAI -> EXHENTAI
        }
    }
}
